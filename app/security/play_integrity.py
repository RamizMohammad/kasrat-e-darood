"""Google Play Integrity: does a sign-in come from the real app on a real phone?

The app adds a token to sign-in and registration (security/PlayIntegrity.java).
Only Google can read it, so we ask Google what it says and then judge that.

PLAY_INTEGRITY_MODE decides what a bad answer means:
  off      nothing is checked
  watch    it is written to the log and the sign-in goes on (the default)
  enforce  the sign-in is refused with 403 "app_not_verified"

Never refused because of a fault on our side: when Google can't be asked (no
permission, quota used up, no network), the log says so and people get in.
"""
from __future__ import annotations

import asyncio
import base64
import hashlib
import time

from fastapi import BackgroundTasks, Request
from loguru import logger

from app.config.settings import settings
from app.core.exceptions import PermissionDeniedError

_SCOPE = "https://www.googleapis.com/auth/playintegrity"
_URL = "https://playintegrity.googleapis.com/v1/{package}:decodeIntegrityToken"
_MAX_TOKEN = 16_384
# A token is made for one request and used at once. Clocks differ a little.
_FRESH_MS = 10 * 60 * 1000

_google = None


class CannotAsk(Exception):
    """Google didn't answer the question: our problem, not the caller's."""


def request_hash(salt: str, body: bytes) -> str:
    """The same as PlayIntegrity.hash() in the app."""
    digest = hashlib.sha256(salt.encode("utf-8") + b"\n" + body).digest()
    return base64.urlsafe_b64encode(digest).rstrip(b"=").decode()


def _ours(digests: list[str]) -> bool:
    """Signed with one of our own keys: a build of ours that didn't come through Play."""
    known = {f.replace(":", "").strip().lower() for f in settings.ANDROID_CERT_SHA256.split(",") if f.strip()}
    for d in digests:
        try:
            if base64.urlsafe_b64decode(d + "=" * (-len(d) % 4)).hex() in known:
                return True
        except ValueError:
            continue
    return False


def problems(payload: dict, expected_hash: str, now_ms: int) -> list[str]:
    """Why this isn't our app making this request; empty when it is."""
    asked = payload.get("requestDetails") or {}
    app = payload.get("appIntegrity") or {}
    out = []
    if asked.get("requestHash") != expected_hash:
        out.append("made for another request")
    if asked.get("requestPackageName") != settings.ANDROID_PACKAGE:
        out.append("made by another app")
    try:
        if abs(now_ms - int(asked.get("timestampMillis", 0))) > _FRESH_MS:
            out.append("too old")
    except (TypeError, ValueError):
        out.append("no time")
    verdict = app.get("appRecognitionVerdict") or "missing"
    if verdict != "PLAY_RECOGNIZED" and not (
            app.get("packageName") == settings.ANDROID_PACKAGE
            and _ours(app.get("certificateSha256Digest") or [])):
        # UNRECOGNIZED_VERSION: a changed copy. UNEVALUATED: also what a phone
        # that Google doesn't trust gets (rooted, an emulator).
        out.append(f"app {verdict}")
    return out


def _session():
    """An HTTP session signed in as the Firebase service account."""
    global _google
    if _google is None:
        from google.auth.transport.requests import AuthorizedSession
        from google.oauth2 import service_account

        cred = service_account.Credentials.from_service_account_file(
            settings.FIREBASE_CREDENTIALS_FILE, scopes=[_SCOPE])
        _google = AuthorizedSession(cred)
    return _google


def _decode(token: str) -> dict | None:
    """What the token says. None: Google says it isn't a token of this app."""
    try:
        answer = _session().post(_URL.format(package=settings.ANDROID_PACKAGE),
                                 json={"integrity_token": token}, timeout=8)
    except Exception as exc:
        raise CannotAsk(f"{type(exc).__name__}: {str(exc)[:150]}") from exc
    if answer.status_code == 400:
        return None
    if answer.status_code != 200:
        why = {403: "403: enable the Play Integrity API in the Firebase project and link that project in Play Console",
               429: "429: today's quota is used up"}.get(answer.status_code, str(answer.status_code))
        raise CannotAsk(why)
    return answer.json().get("tokenPayloadExternal") or {}


async def _judge(token: str, salt: str, error: str, body: bytes) -> tuple[list[str], str]:
    """(problems, a few words about the app and phone for the log)."""
    if not token:
        return [f"no token ({error[:20] if error.isprintable() and error else 'none sent'})"], ""
    if len(token) > _MAX_TOKEN or len(salt) > 64:
        return ["not a token"], ""
    payload = await asyncio.to_thread(_decode, token)
    if payload is None:
        return ["not a token"], ""
    app = payload.get("appIntegrity") or {}
    phone = (payload.get("deviceIntegrity") or {}).get("deviceRecognitionVerdict") or ["phone not trusted"]
    licence = (payload.get("accountDetails") or {}).get("appLicensingVerdict")
    about = f"version {app.get('versionCode')}, {'+'.join(phone)}, {licence}"
    return problems(payload, request_hash(salt, body), int(time.time() * 1000)), about


async def _watch(where: str, token: str, salt: str, error: str, body: bytes) -> list[str]:
    try:
        bad, about = await _judge(token, salt, error, body)
    except CannotAsk as exc:
        logger.error("Play Integrity could not be checked: {}", exc)
        return []
    except Exception as exc:                       # an answer in a shape we don't know
        logger.error("Play Integrity could not be checked: {}", type(exc).__name__)
        return []
    if bad:
        logger.warning("Play Integrity {}: {} · {}", where, ", ".join(bad), about or "-")
    else:
        logger.info("Play Integrity {}: ok · {}", where, about)
    return bad


async def genuine_app(request: Request, background: BackgroundTasks) -> None:
    """Dependency of the endpoints that start a session."""
    mode = settings.PLAY_INTEGRITY_MODE
    if mode == "off" or not settings.FIREBASE_CREDENTIALS_FILE:
        return
    headers = request.headers
    asked = (request.scope["path"].rsplit("/", 1)[-1], headers.get("x-integrity-token", ""),
             headers.get("x-integrity-salt", ""), headers.get("x-integrity-error", ""), await request.body())
    if mode == "watch":
        background.add_task(_watch, *asked)        # after the answer: nobody waits for it
    elif await _watch(*asked):
        raise PermissionDeniedError("This app could not be verified. Please install it from Google Play.",
                                    code="app_not_verified")

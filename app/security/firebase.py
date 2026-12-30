"""Firebase Authentication token verification.

In production a service-account file is provided and the Firebase Admin SDK
verifies the client ID token. In development (no credentials configured) a
deterministic stub identity is returned so the rest of the stack is runnable
without external dependencies.
"""
from __future__ import annotations

import json
from pathlib import Path

from loguru import logger

from app.config.settings import settings
from app.core.exceptions import UnauthorizedError

_firebase_app = None


def key_problem(path: str) -> str | None:
    """What is wrong with the key file, in words that say how to fix it."""
    p = Path(path)
    if p.is_dir():
        return (f"{path} is a folder, not a file: the key was missing on the server when Docker "
                "mounted it. Delete that folder there and put the key file in its place")
    try:
        kind = json.loads(p.read_text(encoding="utf-8"))
    except FileNotFoundError:
        return f"{path} doesn't exist"
    except PermissionError:
        return f"{path} can't be read by uid 10001 (chmod 644 it on the server)"
    except ValueError:
        return f"{path} isn't valid JSON"
    if isinstance(kind, dict) and "project_info" in kind:
        return f"{path} is google-services.json (the Android app's file), not the service account key"
    if not isinstance(kind, dict) or kind.get("type") != "service_account":
        return f"{path} isn't a service account key"
    return None


def init_firebase() -> None:
    """Initialize the Firebase Admin SDK if credentials are configured."""
    global _firebase_app
    if not settings.FIREBASE_CREDENTIALS_FILE:
        logger.warning("Firebase credentials not set — using DEV identity stub")
        return
    problem = key_problem(settings.FIREBASE_CREDENTIALS_FILE)
    if problem:
        logger.error("No push notifications will be sent: {}", problem)
        return
    try:  # pragma: no cover - requires real credentials
        import firebase_admin
        from firebase_admin import credentials

        cred = credentials.Certificate(settings.FIREBASE_CREDENTIALS_FILE)
        _firebase_app = firebase_admin.initialize_app(cred, {"httpTimeout": 10})
        logger.info("Firebase Admin initialized")
    except Exception as exc:  # pragma: no cover
        logger.error("Firebase init failed: {}", exc)


def verify_id_token(id_token: str) -> dict:
    """Verify a Firebase ID token. Returns a normalized identity dict.

    Output: {uid, name, email, phone, picture}.
    """
    if not settings.FIREBASE_CREDENTIALS_FILE:
        # Development stub: treat the token text as the uid. Never in
        # production, where it would let anyone sign in as anyone.
        if settings.is_production:
            raise UnauthorizedError("Firebase sign-in is not configured")
        if not id_token:
            raise UnauthorizedError("Missing id_token")
        return {
            "uid": f"dev-{id_token[:24]}",
            "name": "Dev User",
            "email": None,
            "phone": None,
            "picture": None,
            "email_verified": False,
        }
    try:  # pragma: no cover - requires real credentials
        from firebase_admin import auth as fb_auth

        decoded = fb_auth.verify_id_token(id_token)
        return {
            "uid": decoded["uid"],
            "name": decoded.get("name") or decoded.get("email") or "User",
            "email": decoded.get("email"),
            "phone": decoded.get("phone_number"),
            "picture": decoded.get("picture"),
            "email_verified": bool(decoded.get("email_verified")),
        }
    except Exception as exc:  # pragma: no cover
        raise UnauthorizedError("Invalid Firebase token") from exc

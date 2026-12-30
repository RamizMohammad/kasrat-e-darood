"""Public pages on the invite domain (no /api/v1 prefix):

* /j/{code}  — what a group's invite link shows when the app isn't installed.
* /k/{code}  — a shared khatm: how far it is, and a form for people without
  the app. With the app installed, Android's verified App Links open the app
  straight away and neither page is seen.
* /rules, /privacy, /delete-account — what Google Play and the app link to.
* /.well-known/assetlinks.json — proves the app owns the domain.
"""
from __future__ import annotations

import re
from urllib.parse import parse_qs

from fastapi import APIRouter, Depends, Request
from fastapi.responses import HTMLResponse, JSONResponse, RedirectResponse, Response

from app.api.links import about, pages
from app.config.settings import settings
from app.core import clock
from app.core.client_ip import client_ip
from app.core.exceptions import AppError
from app.database.postgres import use_db
from app.schemas.khatm import KhatmDetail
from app.services.group_service import invite_link
from app.services.join_service import join_service
from app.services.khatm_service import khatm_service

router = APIRouter(include_in_schema=False, dependencies=[Depends(use_db, scope="function")])

_CODE_RE = re.compile(r"^[A-Za-z0-9]{4,12}$")
_MAX_FORM = 4096
_GONE = ("khatm_not_found", "khatm_deleted", "khatm_hidden")
_FORM_ERRORS = ("bad_name", "bad_count", "bad_form", "rate_limited")


@router.get("/.well-known/assetlinks.json")
async def assetlinks() -> JSONResponse:
    fingerprints = [f.strip().upper() for f in settings.ANDROID_CERT_SHA256.split(",") if f.strip()]
    body = [{
        "relation": ["delegate_permission/common.handle_all_urls"],
        "target": {"namespace": "android_app", "package_name": settings.ANDROID_PACKAGE,
                   "sha256_cert_fingerprints": fingerprints},
    }]
    return JSONResponse(body, headers={"Cache-Control": "public, max-age=3600"})


def _lang(request: Request) -> str:
    return pages.pick_lang(request.query_params.get("lang"), request.headers.get("accept-language"))


def _agent(request: Request) -> str:
    return request.headers.get("user-agent", "")


def _html(body: str, status: int = 200) -> HTMLResponse:
    return HTMLResponse(body, status_code=status, headers=pages.HEADERS)


# ── Rules, privacy, deleting an account ─────────────────────────────────────

_ABOUT_HEADERS = {**{k: v for k, v in pages.HEADERS.items() if k != "X-Robots-Tag"},
                  "Cache-Control": "public, max-age=3600", "Vary": "Accept-Language"}


@router.get("/rules", response_class=HTMLResponse)
async def rules(request: Request) -> HTMLResponse:
    return HTMLResponse(about.rules_page(_lang(request)), headers=_ABOUT_HEADERS)


@router.get("/privacy", response_class=HTMLResponse)
async def privacy() -> HTMLResponse:
    return HTMLResponse(about.privacy_page(), headers=_ABOUT_HEADERS)


@router.get("/delete-account", response_class=HTMLResponse)
async def delete_account(request: Request) -> HTMLResponse:
    return HTMLResponse(about.delete_page(_lang(request)), headers=_ABOUT_HEADERS)


# ── Groups ──────────────────────────────────────────────────────────────────

@router.get("/j/{code}", response_class=HTMLResponse)
async def invite_page(code: str, request: Request) -> HTMLResponse:
    lang, agent, why = _lang(request), _agent(request), "invite_gone"
    if _CODE_RE.match(code):
        code = code.upper()
        try:
            p = await join_service.preview_code(code, None)
            return _html(pages.invite_page(code, invite_link(code), p.name, p.member_count,
                                           p.week_total, lang, agent))
        except AppError as e:
            if e.code == "group_deleted":
                why = "group_deleted"
    return _html(pages.message_page(why, lang, agent, "/j/-"), 404)


# ── Shared khatm ────────────────────────────────────────────────────────────

async def _khatm(code: str) -> KhatmDetail | str:
    """The khatm, or the key of the message to show instead."""
    if not _CODE_RE.match(code):
        return "khatm_not_found"
    try:
        return await khatm_service.page(code)
    except AppError as e:
        return e.code if e.code in _GONE else "khatm_not_found"


def _number(v: str | None, most: int) -> int | None:
    """Digits of any script, with or without commas."""
    v = "".join(c for c in v or "" if c not in ",٬، \u00a0")
    return int(v) if v.isdecimal() and len(v) <= 9 and 0 < int(v) <= most else None


@router.get("/k/{code}", response_class=HTMLResponse)
async def khatm_page(code: str, request: Request) -> HTMLResponse:
    lang, agent = _lang(request), _agent(request)
    k = await _khatm(code)
    if isinstance(k, str):
        return _html(pages.message_page(k, lang, agent, "/k/-"), 404)
    done = _number(request.query_params.get("done"), settings.SUBMISSION_MAX_COUNT)
    return _html(pages.khatm_page(k, lang, agent, done=done, today=clock.local_today()))


async def _form(request: Request) -> dict[str, str] | None:
    """The posted form, read by hand so a huge body is dropped early."""
    if not request.headers.get("content-type", "").startswith("application/x-www-form-urlencoded"):
        return None
    raw = b""
    async for chunk in request.stream():
        raw += chunk
        if len(raw) > _MAX_FORM:
            return None
    try:
        fields = parse_qs(raw.decode("ascii"), max_num_fields=10)
    except ValueError:
        return None
    return {key: values[0] for key, values in fields.items()}


@router.post("/k/{code}", response_class=HTMLResponse)
async def add_to_khatm(code: str, request: Request) -> Response:
    lang, agent = _lang(request), _agent(request)
    form = await _form(request)
    error, name, typed = "bad_form", "", ""
    if form is not None:
        name, typed = form.get("name", "")[:80], form.get("count", "")[:20]
        count = _number(typed, settings.SUBMISSION_MAX_COUNT) or 0
        try:
            if not _CODE_RE.match(code):
                raise AppError("", code="khatm_not_found")
            # Only a robot fills the field people can't see; it gets the same answer.
            if not form.get("website"):
                await khatm_service.add_guest(code, name, count, form.get("token", ""), client_ip(request))
            return RedirectResponse(f"/k/{code.upper()}?lang={lang}&done={count}", status_code=303,
                                    headers=pages.HEADERS)
        except AppError as e:
            error = e.code
    k = await _khatm(code)
    if isinstance(k, str):
        return _html(pages.message_page(k, lang, agent, "/k/-"), 404)
    status = 429 if error == "rate_limited" else 422
    return _html(pages.khatm_page(k, lang, agent, error=error if error in _FORM_ERRORS else None,
                                  name=name, count=typed, today=clock.local_today()), status)

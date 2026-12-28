"""Redis-backed fixed-window rate limiter, keyed on the real client IP."""
from __future__ import annotations

from starlette.middleware.base import BaseHTTPMiddleware
from starlette.requests import Request
from starlette.responses import JSONResponse, Response

from app.config.settings import settings
from app.core.client_ip import client_ip
from app.database.redis import cache
from app.security.tokens import decode_access_token

# Endpoints that take a password, an OTP or send an email get a much lower
# limit so they can't be brute-forced or used to spam inboxes.
_SENSITIVE_SUFFIXES = (
    "/auth/login",
    "/auth/register",
    "/auth/google",
    "/auth/firebase",
    "/auth/forgot-password",
    "/auth/reset-password",
    "/auth/delete-account/request",
    "/auth/delete-account/confirm",
    "/beta/signup",
)

# Only the container's own health check is exempt. /health/ready touches the
# database, so it is limited like everything else.
_EXEMPT = {"/health", "/health/live"}


def limit_for(path: str) -> tuple[str, int]:
    """Return (bucket, max requests per window) for a request path."""
    if "/invites/" in path or path.startswith("/j/"):
        return "invite", settings.RATE_LIMIT_INVITES_PER_MINUTE
    if path.rstrip("/").endswith(_SENSITIVE_SUFFIXES):
        return "auth", settings.RATE_LIMIT_AUTH_PER_MINUTE
    return "api", settings.RATE_LIMIT_PER_MINUTE


def _caller(request: Request, bucket: str) -> str:
    """Who to count against.

    Signed-in requests count per account, not per IP: Indian mobile carriers
    (Jio, Airtel) put thousands of phones behind one CGNAT address, and keying
    those on IP would lock out everyone sharing it once a few are busy. The
    token is HMAC-checked here (cheap); a bad or expired one falls back to IP.
    Auth endpoints always count per IP, since that's where brute force comes
    from and those callers have no token yet.
    """
    if bucket != "auth":
        header = request.headers.get("authorization", "")
        if header[:7].lower() == "bearer " and len(header) < 4096:
            try:
                sub = decode_access_token(header[7:].strip()).get("sub")
                if sub:
                    return f"u:{sub}"
            except Exception:
                pass
    return f"ip:{client_ip(request)}"


class RateLimitMiddleware(BaseHTTPMiddleware):
    """Limit each caller (account when signed in, else IP) per path per
    60-second window, plus an overall per-caller ceiling so rotating through
    many paths (ids in the URL) doesn't multiply the allowance.

    If Redis is unavailable the API stays up (fails open), except the auth
    endpoints in production, which answer 503 until Redis is back.
    """

    window = 60

    async def dispatch(self, request: Request, call_next) -> Response:
        path = request.scope["path"]     # what routing uses; url.path depends on the Host header
        if path in _EXEMPT:
            return await call_next(request)
        bucket, limit = limit_for(path)
        if cache.client is None:
            # Without Redis there is no per-IP limit, login lockout or OTP cap.
            # Keep the rest of the API up, but don't open password / OTP /
            # email endpoints to unlimited brute force in production.
            if bucket == "auth" and settings.is_production:
                return _unavailable()
            return await call_next(request)
        who = _caller(request, bucket)
        # Invite codes are in the path: count them together, or someone could
        # try every code at the full per-path rate. Auth paths are normalised
        # so a trailing slash isn't a second allowance.
        if bucket == "invite":
            scope = "codes"
        elif bucket == "auth":
            scope = path.rstrip("/").lower()
        else:
            scope = path
        try:
            count = await cache.hit(f"ratelimit:{bucket}:{who}:{scope}", self.window)
            overall = await cache.hit(f"ratelimit:all:{who}", self.window)
            if count > limit or overall > settings.RATE_LIMIT_OVERALL_PER_MINUTE:
                return JSONResponse(
                    status_code=429,
                    content={"error": {"code": "rate_limited",
                                       "message": "Too many requests"}},
                    headers={"Retry-After": str(self.window)},
                )
        except Exception:  # pragma: no cover - Redis dropped mid-request
            if bucket == "auth" and settings.is_production:
                return _unavailable()
            # Everything else fails open so the API stays up.
        return await call_next(request)


def _unavailable() -> JSONResponse:
    return JSONResponse(
        status_code=503,
        content={"error": {"code": "temporarily_unavailable",
                           "message": "Sign-in is briefly unavailable. Try again shortly."}},
        headers={"Retry-After": "30"},
    )

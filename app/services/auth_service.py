"""Authentication use-cases: Firebase/Google exchange, refresh, password reset."""
from __future__ import annotations

import hashlib
import hmac
import secrets
from datetime import datetime, timedelta, timezone

from app.config.settings import settings
from app.core.exceptions import (
    ConflictError,
    TooManyError,
    UnauthorizedError,
    ValidationAppError,
)
from app.database.redis import cache
from app.models.activity import PasswordResetCode, RefreshToken
from app.models.base import utcnow
from app.models.user import User
from app.database.postgres import db
from app.repositories.auth_repo import otp_repository, refresh_token_repository
from app.repositories.user_repo import user_repository
from app.schemas.auth import LoginResponse, TokenPair
from app.schemas.user import MeOut
from app.security.firebase import verify_id_token
from app.security.google import verify_google_id_token
from app.security.passwords import hash_password, verify_password
from app.security.tokens import (
    create_access_token,
    create_refresh_token,
    hash_refresh_token,
)


def _normalize_email(email: str) -> str:
    return email.strip().lower()


def _hash_code(code: str) -> str:
    return hashlib.sha256(code.encode()).hexdigest()


# Checked against when the email has no account, so a wrong email takes as
# long as a wrong password and response times don't reveal who is registered.
_DUMMY_HASH = hash_password(secrets.token_urlsafe(16))


def _login_key(email: str) -> str:
    return f"login-fail:{hashlib.sha256(email.encode()).hexdigest()}"


def _otp_key(email: str) -> str:
    return f"otp-sent:{hashlib.sha256(email.encode()).hexdigest()}"


def _as_aware(dt: datetime) -> datetime:
    """Treat a naive datetime as UTC so comparisons never mix naive and aware."""
    return dt if dt.tzinfo is not None else dt.replace(tzinfo=timezone.utc)


class AuthService:
    """Stateless service handling the auth lifecycle."""

    async def register(
        self, email: str, password: str, display_name: str, lang: str = "en"
    ) -> LoginResponse:
        """Create an email/password account and return an authenticated session."""
        email = _normalize_email(email)
        if await user_repository.get_by_email(email):
            raise ConflictError("An account with this email already exists",
                                code="email_taken")
        user = User(
            # Email/password accounts have no Firebase identity, so a synthetic
            # uid keeps the unique index satisfied and stable per email.
            firebase_uid=f"pwd:{email}",
            display_name=display_name.strip(),
            email=email,
            password_hash=hash_password(password),
            lang=lang if lang in ("en", "hi", "ur") else "en",
        )
        if await user_repository.create_unique(user) is None:
            # Lost a race with another sign-up for the same email.
            raise ConflictError("An account with this email already exists",
                                code="email_taken")
        pair = await self._issue_tokens(user)
        return LoginResponse(
            access_token=pair.access_token,
            refresh_token=pair.refresh_token,
            user=MeOut.model_validate(user),
        )

    async def login_with_password(self, email: str, password: str) -> LoginResponse:
        """Verify email/password credentials and return an authenticated session."""
        email = _normalize_email(email)
        # Per-account lockout on top of the per-IP limit: someone spreading
        # guesses over many IPs still gets only a few tries per account.
        if await cache.count(_login_key(email)) >= settings.LOGIN_MAX_FAILURES:
            raise TooManyError(
                f"Too many attempts. Try again in {settings.LOGIN_LOCKOUT_MINUTES} minutes, "
                "or reset your password.")
        user = await user_repository.get_by_email(email)
        ok = verify_password(password, user.password_hash if user and user.password_hash else _DUMMY_HASH)
        if user is None or not user.password_hash or not ok:
            await cache.hit(_login_key(email), settings.LOGIN_LOCKOUT_MINUTES * 60)
            raise UnauthorizedError("Incorrect email or password",
                                    code="invalid_credentials")
        await cache.clear(_login_key(email))
        pair = await self._issue_tokens(user)
        return LoginResponse(
            access_token=pair.access_token,
            refresh_token=pair.refresh_token,
            user=MeOut.model_validate(user),
        )

    async def login_with_google(self, id_token: str) -> LoginResponse:
        """Verify a Google ID token and return an authenticated session.

        New Google users are created as MEMBER; an existing email account with
        the same address is linked to the Google identity.
        """
        identity = verify_google_id_token(id_token)
        uid = f"google:{identity['uid']}"
        # Only trust an address Google has verified; an unverified one could
        # belong to someone else and must never unlock their account.
        verified = bool(identity.get("email_verified"))
        email = (_normalize_email(identity["email"])
                 if identity.get("email") and verified else None)

        user = await user_repository.get_by_firebase_uid(uid)
        if user is None and identity.get("email") and not verified:
            existing = await user_repository.get_by_email(
                _normalize_email(identity["email"]))
            if existing is not None:
                raise ConflictError(
                    "An account with this email already exists. "
                    "Sign in with your password instead.",
                    code="email_unverified",
                )
        if user is None and email:
            user = await user_repository.get_by_email(email)
            if user is not None:
                user.firebase_uid = uid  # link to Google
                if user.password_hash:
                    # Registration never proved the email belonged to whoever
                    # chose that password. Google has now proved it belongs to
                    # this person, so the old password (and every session made
                    # with it) is dropped: otherwise someone could register a
                    # victim's email first and keep a way in after the victim
                    # starts using the account. "Forgot password" sets a new one.
                    user.password_hash = None
                    await self._revoke_all_sessions(user)
                await user_repository.save(user)
        if user is None:
            user = User(
                firebase_uid=uid,
                display_name=(identity.get("name") or "User")[:80],
                email=email,
                photo_url=(identity.get("picture") or None) and identity["picture"][:500],
            )
            await user_repository.create(user)

        pair = await self._issue_tokens(user)
        return LoginResponse(
            access_token=pair.access_token,
            refresh_token=pair.refresh_token,
            user=MeOut.model_validate(user),
        )

    # --- One-time codes (OTP) -------------------------------------------------
    async def _create_code(self, user: User, purpose: str) -> str | None:
        """A new 6-digit code, or None when this email already got
        OTP_MAX_PER_HOUR codes this hour (stops inbox flooding and getting a
        fresh set of guesses with every new code)."""
        key = _otp_key(_normalize_email(user.email or str(user.id)))
        if await cache.hit(key, 3600) > settings.OTP_MAX_PER_HOUR:
            return None
        code = f"{secrets.randbelow(1_000_000):06d}"
        expires = utcnow() + timedelta(
            minutes=settings.PASSWORD_RESET_CODE_TTL_MINUTES
        )
        await otp_repository.create(PasswordResetCode(
            user_id=user.id, email=user.email or "", code_hash=_hash_code(code),
            purpose=purpose, expires_at=expires,
        ))
        return code

    async def _consume_code(self, email: str, code: str, purpose: str) -> User:
        """Validate the latest OTP for (email, purpose); mark used; return user."""
        email = _normalize_email(email)
        record = await otp_repository.latest_unused(email, purpose)

        if record is None or _as_aware(record.expires_at) < utcnow():
            raise ValidationAppError("Invalid or expired code", code="invalid_code")
        if record.attempts >= settings.PASSWORD_RESET_MAX_ATTEMPTS:
            record.used = True
            await otp_repository.save(record)
            await db().commit()  # keep the lock-out even though we raise
            raise ValidationAppError("Too many attempts. Request a new code.",
                                     code="too_many_attempts")
        if not hmac.compare_digest(record.code_hash, _hash_code(code)):
            record.attempts += 1
            await otp_repository.save(record)
            await db().commit()  # count the miss even though we raise
            raise ValidationAppError("Incorrect code", code="incorrect_code")

        user = await user_repository.get(record.user_id)
        if user is None:
            raise ValidationAppError("Account not found", code="not_found")
        record.used = True
        await otp_repository.save(record)
        return user

    async def create_reset_code(self, email: str) -> tuple[str, str] | None:
        """Generate + store a password-reset OTP. Returns (code, lang) or None.

        Returns None when no matching account exists (caller should still respond
        with success to avoid leaking which emails are registered).
        """
        user = await user_repository.get_by_email(_normalize_email(email))
        if user is None:
            return None
        code = await self._create_code(user, "password_reset")
        if code is None:
            return None  # silently: the response must not differ
        return code, user.lang

    async def reset_password(self, email: str, code: str, new_password: str) -> None:
        """Verify the OTP and set a new password."""
        user = await self._consume_code(email, code, "password_reset")
        user.password_hash = hash_password(new_password)
        await user_repository.save(user)
        await cache.clear(_login_key(_normalize_email(email)))
        # A reset means the old password may be known to someone else:
        # sign every existing session out.
        await self._revoke_all_sessions(user)

    # --- Account deletion (OTP) ----------------------------------------------
    async def create_deletion_code(self, user: User) -> tuple[str, str] | None:
        """Generate + store an account-deletion OTP. Returns (code, lang)."""
        if not user.email:
            return None
        code = await self._create_code(user, "account_deletion")
        if code is None:
            raise TooManyError("Too many codes requested. Try again in an hour.")
        return code, user.lang

    async def confirm_account_deletion(
        self, user: User, code: str
    ) -> tuple[str, str]:
        """Verify the OTP and soft-delete the account. Returns (email, lang)."""
        if not user.email:
            raise ValidationAppError("This account has no email on file",
                                     code="no_email")
        await self._consume_code(user.email, code, "account_deletion")
        email, lang = user.email, user.lang
        await self.forget(user)
        return email, lang

    async def forget(self, user: User) -> None:
        """Soft-delete, strip personal data, and sign out everywhere. Freeing
        the email and sign-in identity lets the person register again later
        (the unique firebase_uid index would otherwise block a new account)."""
        from app.services.account_service import erase_account_data
        await erase_account_data(user)
        user.deleted = True
        user.email = None
        user.phone = None
        user.birth_date = None
        user.gender = None
        user.needs_details = False
        user.photo_url = None
        user.avatar = None
        user.password_hash = None
        user.last_active_at = None
        user.preferences = {}
        user.display_name = "Deleted user"
        user.firebase_uid = f"deleted:{user.id}"
        await user_repository.save(user)
        await self._revoke_all_sessions(user)

    async def _revoke_all_sessions(self, user: User) -> None:
        await refresh_token_repository.revoke_all_for(user.id)

    async def login_with_firebase(self, id_token: str) -> LoginResponse:
        identity = verify_id_token(id_token)
        user = await user_repository.get_by_firebase_uid(identity["uid"])
        if user is None:
            # Keep the address only when Firebase verified it and no live
            # account uses it: an unverified one would block the real owner
            # from registering (and from resetting a password).
            email = identity.get("email") if identity.get("email_verified") else None
            if email:
                email = _normalize_email(email)
                if await user_repository.get_by_email(email) is not None:
                    email = None
            user = User(
                firebase_uid=identity["uid"],
                display_name=(identity.get("name") or "User")[:80],
                email=email,
                phone=identity.get("phone"),
                photo_url=identity.get("picture"),
            )
            await user_repository.create(user)
        pair = await self._issue_tokens(user)
        return LoginResponse(
            access_token=pair.access_token,
            refresh_token=pair.refresh_token,
            user=MeOut.model_validate(user),
        )

    async def refresh(self, raw_refresh: str) -> TokenPair:
        token_hash = hash_refresh_token(raw_refresh)
        # Rotation: revoke the old token and read its owner atomically, so a
        # stolen copy replayed at the same moment can't mint a second session.
        user_id = await refresh_token_repository.claim_live(token_hash)
        if user_id is None:
            raise UnauthorizedError("Invalid or expired refresh token")
        user = await user_repository.get(user_id)
        if user is None:
            raise UnauthorizedError("User not found")
        return await self._issue_tokens(user)

    async def logout(self, raw_refresh: str) -> None:
        token_hash = hash_refresh_token(raw_refresh)
        record = await refresh_token_repository.get_any(token_hash)
        if record is not None:
            record.revoked = True
            await refresh_token_repository.save(record)

    async def _issue_tokens(self, user: User) -> TokenPair:
        access = create_access_token(str(user.id), role=user.role.value)
        raw, token_hash, expires = create_refresh_token()
        await refresh_token_repository.create(RefreshToken(
            user_id=user.id, token_hash=token_hash, expires_at=expires
        ))
        return TokenPair(access_token=access, refresh_token=raw)


auth_service = AuthService()

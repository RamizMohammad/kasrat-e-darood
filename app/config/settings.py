"""Application configuration.

All settings are read from environment variables (12-factor). Values are
validated by Pydantic at startup so the process fails fast on misconfiguration.
"""
from __future__ import annotations

from functools import lru_cache
from typing import Literal

from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Strongly-typed application settings loaded from the environment."""

    model_config = SettingsConfigDict(
        env_file=".env", env_file_encoding="utf-8", extra="ignore"
    )

    # --- Application ---------------------------------------------------------
    APP_NAME: str = "Noor API"
    APP_ENV: str = Field(default="development")  # development | staging | production
    DEBUG: bool = Field(default=True)
    API_V1_PREFIX: str = "/api/v1"
    HOST: str = "0.0.0.0"
    PORT: int = 8000

    # --- PostgreSQL -----------------------------------------------------------
    # e.g. postgresql://user:password@central-postgres:5432/kasrat
    # (postgres:// and postgresql:// are both accepted; asyncpg is used underneath).
    DATABASE_URL: str = Field(default="")
    DB_POOL_SIZE: int = 5
    DB_MAX_OVERFLOW: int = 10
    # Run `alembic upgrade head` when the API starts (one process at a time,
    # guarded by a Postgres advisory lock). Turn off to migrate by hand.
    # Run the scheduled jobs (token cleanup, quote broadcast) inside the API.
    SCHEDULER_ENABLED: bool = True
    DB_AUTO_MIGRATE: bool = True

    # --- Redis ---------------------------------------------------------------
    REDIS_URL: str = Field(default="redis://localhost:6379/0")
    CACHE_TTL_SECONDS: int = 60

    # --- JWT -----------------------------------------------------------------
    JWT_SECRET: str = Field(default="change-me-in-production")
    JWT_ALGORITHM: str = "HS256"
    ACCESS_TOKEN_EXPIRE_MINUTES: int = 30
    REFRESH_TOKEN_EXPIRE_DAYS: int = 30

    # --- Password reset (OTP) ------------------------------------------------
    PASSWORD_RESET_CODE_TTL_MINUTES: int = 10
    PASSWORD_RESET_MAX_ATTEMPTS: int = 5

    # --- Firebase ------------------------------------------------------------
    # Path to the Firebase service-account JSON. When empty, Firebase token
    # verification is bypassed in development (a stub identity is used).
    FIREBASE_CREDENTIALS_FILE: str = Field(default="")
    FIREBASE_PROJECT_ID: str = Field(default="")

    # --- Google Play Integrity (app/security/play_integrity.py) ---------------
    # off | watch (only log) | enforce (refuse sign-ins that aren't from the real app).
    # Enforce only when nearly everyone has an app version that sends the token.
    PLAY_INTEGRITY_MODE: Literal["off", "watch", "enforce"] = "watch"

    # --- Google Sign-In ------------------------------------------------------
    # The OAuth *web* client ID (audience of the Google ID token the Android
    # app sends). Taken from google-services.json (oauth_client type 3).
    GOOGLE_CLIENT_ID: str = Field(
        default="571474681893-2tl01abvbecpp764fjil2bkjse1dssj5.apps.googleusercontent.com"
    )

    # --- SMTP / email (Gmail) ------------------------------------------------
    # Use a Gmail account with 2FA enabled and an App Password (not your normal
    # password). Leave SMTP_USER/SMTP_PASSWORD empty to disable email sending.
    SMTP_HOST: str = Field(default="smtp.gmail.com")
    SMTP_PORT: int = Field(default=587)
    SMTP_USER: str = Field(default="")          # your Gmail address
    SMTP_PASSWORD: str = Field(default="")      # Gmail App Password (16 chars)
    SMTP_USE_SSL: bool = Field(default=False)   # False => STARTTLS on 587; True => SSL on 465
    SMTP_FROM_NAME: str = Field(default="Kasrat-e-Darood")
    SMTP_FROM_EMAIL: str = Field(default="")    # defaults to SMTP_USER when empty
    SUPPORT_EMAIL: str = Field(default="")      # in the email footer; also gets a mail for every new report (optional)

    # Shown on /rules, /privacy and /delete-account; the same as in the app (Help, About).
    CONTACT_EMAIL: str = Field(default="ramizanas6@gmail.com")

    # --- Rate limiting / proxy ----------------------------------------------
    # Requests per client IP per path per minute. Auth endpoints (login,
    # register, OTP, password reset) use the much lower AUTH limit.
    RATE_LIMIT_PER_MINUTE: int = 120
    RATE_LIMIT_AUTH_PER_MINUTE: int = 10
    # Every path together, per IP per minute (many phones can share one
    # mobile-network IP, so keep this generous).
    RATE_LIMIT_OVERALL_PER_MINUTE: int = 600
    # Per account, on top of the per-IP limits (attackers rotate IPs):
    # wrong passwords before sign-in is paused, and one-time codes emailed.
    LOGIN_MAX_FAILURES: int = 10
    LOGIN_LOCKOUT_MINUTES: int = 15
    OTP_MAX_PER_HOUR: int = 5
    # Wrong invite codes one signed-in user may try per hour.
    INVITE_CODE_MAX_FAILURES_PER_HOUR: int = 30
    # At most one "X completed …" community push per user in this many seconds.
    COMMUNITY_PUSH_COOLDOWN_SECONDS: int = 600
    # Invite previews / joins / the /j/ page, all codes together, per IP.
    RATE_LIMIT_INVITES_PER_MINUTE: int = 30
    # Peers allowed to tell us the real client IP via X-Real-IP (nginx on the
    # Docker network). Comma-separated CIDRs.
    TRUSTED_PROXY_CIDRS: str = "127.0.0.0/8,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16,::1/128"

    # --- Domain rules --------------------------------------------------------
    SUBMISSION_UNDO_WINDOW_SECONDS: int = 300
    # Most one log may add, and most one person may log per local (IST) day.
    # They keep boards honest and every total far below 2,147,483,647, which
    # app versions up to 3.0.4 can't read past.
    SUBMISSION_MAX_COUNT: int = 100_000
    SUBMISSION_MAX_PER_DAY: int = 500_000
    # A count made without internet keeps the day it was recited, at most this
    # many days back (older ones, or a wrong phone clock, land on the oldest
    # day allowed), so nobody can fill in a long streak afterwards.
    SUBMISSION_BACKDATE_DAYS: int = 7
    DEFAULT_TIMEZONE: str = "Asia/Kolkata"
    WEEK_LOCK_WEEKDAY: int = 4  # 0=Mon … 4=Friday
    # The week closes on WEEK_LOCK_WEEKDAY at this local time (around Maghrib),
    # archives into Hall of Fame and the next week opens at the same instant.
    WEEK_CLOSE_LOCAL_TIME: str = Field(default="18:30", pattern=r"^([01][0-9]|2[0-3]):[0-5][0-9]$")
    # A week closed early by hand still runs until the NEXT scheduled close,
    # unless that is closer than this many hours (then it runs a full week more).
    WEEK_MIN_HOURS: int = 12

    # --- Groups ---------------------------------------------------------------
    GROUPS_MAX_OWNED: int = 10
    GROUP_MEMBER_LIMIT: int = 500
    GROUP_JOINS_PER_HOUR: int = 20
    GROUP_REQUEST_RETRY_DAYS: int = 7
    GROUP_BOARD_CACHE_SECONDS: int = 60

    # --- Shared khatm ----------------------------------------------------------
    # Open at a time, and started in one day, per person.
    KHATMS_MAX_OPEN: int = 20
    # Counts added on the web page without the app: per phone (IP) and khatm in
    # an hour, and per khatm in a day.
    KHATM_GUEST_PER_HOUR: int = 60
    KHATM_GUEST_PER_DAY: int = 1000
    # Counts recited in time still go in this many days after the last day, for
    # phones that had no internet.
    KHATM_LATE_SYNC_DAYS: int = 2

    # --- Ads (app/services/ads_service.py; the app's own rules are in its ads/ folder) ---
    # The switch for everyone. Phones ask again when the app is opened, at most every 6 hours.
    ADS_ENABLED: bool = False
    ADS_PLACES: str = "home,groups,history"
    ADS_PER_DAY: int = Field(default=8, ge=1, le=50)
    ADS_WAIT_DAYS: int = Field(default=3, ge=0, le=365)
    # More words no ad may have, comma-separated: "word" or "beginning*", any language.
    ADS_BLOCKED_WORDS: str = ""

    # --- Reports ---------------------------------------------------------------
    REPORTS_PER_DAY: int = 10
    # This many different people (accounts older than REPORT_ACCOUNT_AGE_DAYS)
    # and it is left out of public lists until a super admin decides.
    REPORTS_TO_HIDE: int = 3
    REPORT_ACCOUNT_AGE_DAYS: int = 3

    # --- Invite links / Android App Links -------------------------------------
    # Public base for invite links: {INVITE_LINK_BASE}/j/{code} (groups), /k/{code} (khatms)
    INVITE_LINK_BASE: str = "https://api.darood.mohammadramiz.in"
    ANDROID_PACKAGE: str = "in.mohammad.ramiz.islamic.kasrat_e_darrod"
    # SHA-256 fingerprints of the signing certs (upload key AND Play App
    # Signing key), comma-separated, "AA:BB:..." form. Served in assetlinks.json.
    # (Public values: assetlinks.json shows them to everyone.)
    ANDROID_CERT_SHA256: str = (
        "60:62:BA:76:0E:96:5A:96:20:48:31:EC:F6:98:1B:82:2B:45:25:3A:7C:94:93:86:C3:71:21:6B:2C:3F:28:D4,"  # Play signing key
        "63:FE:92:79:51:32:A9:00:80:C9:27:E2:97:37:09:E0:A3:5D:EC:5F:26:A8:A8:B3:62:09:38:06:93:4C:84:9E,"  # Play signing key (post-quantum)
        "68:58:9C:47:E6:A4:02:8A:4D:F3:B7:DE:08:4B:F0:3B:AD:B6:E0:BC:AD:70:9F:A6:E4:5F:D5:BA:CC:7B:3C:5C,"  # Play signing key (previous)
        "F2:F3:61:9A:0E:31:D9:1A:E3:59:5D:FF:6F:79:F3:73:01:5C:C0:1A:53:16:AE:90:44:A5:D9:42:60:40:8A:01"  # upload key
    )
    PLAY_STORE_URL: str = ("https://play.google.com/store/apps/details"
                           "?id=in.mohammad.ramiz.islamic.kasrat_e_darrod")

    @property
    def is_production(self) -> bool:
        return self.APP_ENV == "production"

    def production_problems(self) -> list[str]:
        """Misconfigurations that must stop a production server from starting."""
        if not self.is_production:
            return []
        problems = []
        if self.JWT_SECRET in ("", "change-me-in-production") or len(self.JWT_SECRET) < 32:
            problems.append("JWT_SECRET must be a random string of at least 32 characters")
        if self.DEBUG:
            problems.append("DEBUG must be false")
        if not self.FIREBASE_CREDENTIALS_FILE:
            problems.append("FIREBASE_CREDENTIALS_FILE must be set (push + Firebase sign-in)")
        if not self.DATABASE_URL:
            problems.append("DATABASE_URL must be set (PostgreSQL)")
        return problems


@lru_cache
def get_settings() -> Settings:
    """Return a cached Settings instance (one per process)."""
    return Settings()


settings = get_settings()

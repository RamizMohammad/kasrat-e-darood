"""User schemas."""
from __future__ import annotations

import re
import uuid
from datetime import date, datetime
from typing import Any, Literal

from pydantic import BaseModel, Field, field_validator

from app.schemas.common import ORMModel
from app.schemas.preferences import Preferences, PreferencesUpdate


# "av1:" + dot-separated part codes (e.g. av1:k2.h3.c1), or a preset aura id.
AVATAR_PATTERN = r"^(av1:[a-z][0-9]{1,2}(\.[a-z][0-9]{1,2}){0,23}|aura_[0-9]{2})$"


class PublicUserOut(ORMModel):
    """A user as OTHER users see them (leaderboards, search): no email."""
    id: uuid.UUID
    display_name: str
    photo_url: str | None = None
    avatar: str | None = None
    role: str
    lang: str = "en"
    lifetime_total: int = 0
    streak_days: int = 0


class UserOut(PublicUserOut):
    """A user as they see themselves, or as a super admin sees them."""
    email: str | None = None
    best_streak: int = 0
    created_at: datetime | None = None      # "Member since" on the Me tab
    preferences: Preferences = Field(default_factory=Preferences)
    rules_version: int = 0                  # the rules they agreed to; 0 = none yet

    @field_validator("preferences", mode="before")
    @classmethod
    def _stored_prefs(cls, v: Any) -> Any:
        return Preferences.from_stored(v) if isinstance(v, dict) or v is None else v


class MeOut(UserOut):
    """Your own account. What was told under "About you" is only here: never
    in UserOut, which super admins also get."""
    phone: str | None = None
    birth_date: date | None = None
    gender: str | None = None
    needs_details: bool = False             # a new account that has not answered yet


def _clean_display_name(v: str | None) -> str | None:
    if v is None:
        return v
    v = " ".join(v.split())               # trim + collapse whitespace, drops newlines
    if any(ord(c) < 32 or 0x200B <= ord(c) <= 0x200F or 0x202A <= ord(c) <= 0x202E for c in v):
        raise ValueError("Name contains characters that aren't allowed")
    if not 1 <= len(v) <= 80:
        raise ValueError("Name must be 1–80 characters")
    return v


class UserUpdate(BaseModel):
    display_name: str | None = None
    # https only: the app and any web page load it as an image.
    photo_url: str | None = Field(default=None, max_length=500, pattern=r"^https://[^\s]+$")
    avatar: str | None = Field(default=None, max_length=120, pattern=AVATAR_PATTERN)
    lang: str | None = Field(default=None, pattern="^(en|hi|ur)$")
    # Partial: only the fields you send change; unknown keys are a 422.
    preferences: PreferencesUpdate | None = None

    @field_validator("display_name")
    @classmethod
    def _name(cls, v: str | None) -> str | None:
        return _clean_display_name(v)


class MyDetails(BaseModel):
    """"About you". The age is checked in user_service, with a code the app knows."""
    display_name: str
    birth_date: date
    gender: Literal["male", "female", "unsaid"]
    phone: str | None = Field(default=None, max_length=40)

    @field_validator("display_name")
    @classmethod
    def _name(cls, v: str) -> str:
        return _clean_display_name(v)  # type: ignore[return-value]

    @field_validator("phone")
    @classmethod
    def _phone(cls, v: str | None) -> str | None:
        """Digits, with a + in front if there was one. Not checked by a code,
        so it is never used to sign in or to find someone."""
        v = re.sub(r"[\s().-]", "", v or "")
        if not v:
            return None
        if not re.fullmatch(r"\+?[0-9]{7,15}", v):
            raise ValueError("Not a phone number")
        return v


class RoleUpdate(BaseModel):
    role: str = Field(max_length=20)  # member | super_member | super_admin


class UserListResponse(BaseModel):
    items: list[UserOut]
    next_cursor: str | None = None
    total: int


class RulesAgreed(BaseModel):
    version: int = Field(ge=1, le=1000)


class DeviceIn(BaseModel):
    token: str = Field(min_length=20, max_length=300)
    platform: str = Field(default="android", pattern=r"^(android|ios|web)$")

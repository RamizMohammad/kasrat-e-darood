"""Shared khatm schemas."""
from __future__ import annotations

import uuid
from datetime import date, datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator

from app.core.text import looks_like_an_advert, one_line

TARGET_MIN, TARGET_MAX = 100, 1_000_000_000


def _title(v: str | None) -> str | None:
    if v is None:
        return v
    v = one_line(v)
    if not 2 <= len(v) <= 60:
        raise ValueError("Must be 2–60 characters")
    if looks_like_an_advert(v):
        raise ValueError("Links and phone numbers aren't allowed here")
    return v


def _note(v: str | None) -> str | None:
    if v is None:
        return v
    v = one_line(v)
    if looks_like_an_advert(v):
        raise ValueError("Links and phone numbers aren't allowed here")
    return v or None


class KhatmCreate(BaseModel):
    title: str                                   # who or what it is for
    note: str | None = Field(default=None, max_length=300)
    recitation_id: uuid.UUID
    target: int = Field(ge=TARGET_MIN, le=TARGET_MAX)
    ends_on: date                                # the last day, IST
    group_id: uuid.UUID | None = None            # started inside one of your groups
    guests: bool = True                          # people without the app may add on the web page

    _clean_title = field_validator("title")(_title)
    _clean_note = field_validator("note")(_note)


class KhatmUpdate(BaseModel):
    """Partial: only what you send changes. ``closed`` ends it early (true) or
    opens it again (false)."""
    model_config = ConfigDict(extra="forbid")

    title: str | None = None
    note: str | None = Field(default=None, max_length=300)
    target: int | None = Field(default=None, ge=TARGET_MIN, le=TARGET_MAX)
    ends_on: date | None = None
    guests: bool | None = None
    closed: bool | None = None

    _clean_title = field_validator("title")(_title)
    _clean_note = field_validator("note")(_note)


class KhatmPerson(BaseModel):
    # One of their entries: what DELETE /khatms/{code}/entries/{entry_id} takes.
    entry_id: uuid.UUID
    name: str
    total: int
    is_me: bool = False
    guest: bool = False                          # added on the web page


class KhatmOut(BaseModel):
    id: uuid.UUID
    code: str
    link: str
    title: str
    note: str | None = None
    recitation_id: uuid.UUID
    recitation_name: str
    urdu_name: str | None = None
    hindi_name: str | None = None
    target: int
    total: int
    my_total: int = 0
    people: int = 0
    ends_on: date
    # open: counts are taken. ended: the last day has passed. closed: the
    # person who started it ended it early.
    state: Literal["open", "ended", "closed"]
    guests: bool
    group_id: uuid.UUID | None = None
    owner_name: str
    is_owner: bool = False
    completed_at: datetime | None = None
    created_at: datetime


class KhatmDetail(KhatmOut):
    who: list[KhatmPerson]                       # the most first, at most 200

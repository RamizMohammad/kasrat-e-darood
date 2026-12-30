"""Reporting and hiding what other people made public."""
from __future__ import annotations

import uuid
from datetime import datetime
from typing import Literal

from pydantic import BaseModel, Field, field_validator

from app.core.text import one_line

Kind = Literal["group", "khatm", "user"]
Reason = Literal["rude", "misleading", "spam", "other"]


class HideBody(BaseModel):
    kind: Kind
    target_id: uuid.UUID


class ReportCreate(HideBody):
    reason: Reason
    note: str | None = Field(default=None, max_length=300)

    @field_validator("note")
    @classmethod
    def _note(cls, v):
        return (one_line(v) or None) if v is not None else None


class HiddenIds(BaseModel):
    ids: list[uuid.UUID]


class ShownAgain(BaseModel):
    shown: int


class ReportedItem(BaseModel):
    """Everything reported about one group, khatm or person (super admins)."""
    kind: Kind
    target_id: uuid.UUID
    name: str
    description: str | None = None
    owner_name: str | None = None
    link: str | None = None
    people: int                                  # how many people reported it
    reasons: dict[str, int]
    notes: list[str]
    first_reported_at: datetime
    hidden: bool                                 # already left out until this is decided


class Decision(BaseModel):
    # keep: nothing wrong. hide: stays out of Find groups (a khatm's web page
    # stays off). remove: the group or khatm is deleted.
    # A person: hide = "A member" on every board; remove = also a plain name
    # and no picture. The account and its counts stay.
    decision: Literal["keep", "hide", "remove"]

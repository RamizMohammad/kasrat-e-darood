"""Submission schemas."""
from __future__ import annotations

from datetime import datetime
from typing import Literal

import uuid
from pydantic import BaseModel, Field

from app.schemas.common import ORMModel


class SubmissionCreate(BaseModel):
    # Optional since v3: a log counts on every board you're on. When given, it
    # records which group screen it was logged from (must be one of yours).
    group_id: uuid.UUID | None = None
    recitation_id: uuid.UUID
    count: int = Field(gt=0, le=1_000_000)
    note: str | None = Field(default=None, max_length=500)
    client_uuid: str | None = Field(default=None, max_length=64)
    # When it was recited (ISO 8601 with an offset). Omitted = now.
    recited_at: datetime | None = None


class BulkItem(BaseModel):
    recitation_id: uuid.UUID
    count: int = Field(gt=0, le=1_000_000)
    client_uuid: str | None = Field(default=None, max_length=64)
    recited_at: datetime | None = None


class BulkSubmissionCreate(BaseModel):
    # Optional: when omitted, the shared community group is used.
    group_id: uuid.UUID | None = None
    items: list[BulkItem] = Field(min_length=1, max_length=200)


class Totals(BaseModel):
    user_week: int
    user_lifetime: int
    group_week: int
    today: int
    # Your current streak (days in a row with a log, IST) after this change.
    streak: int = 0


class SyncItem(BaseModel):
    """One count kept on the phone. ``count`` has no upper limit here: a value
    the rules refuse is answered for that item, not for the whole request."""
    client_uuid: str = Field(min_length=8, max_length=64)
    recitation_id: uuid.UUID
    count: int
    recited_at: datetime | None = None
    # Recited for this shared khatm (see /khatms). Whatever happens to the
    # khatm, the count itself is saved.
    khatm_code: str | None = Field(default=None, max_length=32)


class SyncRequest(BaseModel):
    items: list[SyncItem] = Field(min_length=1, max_length=200)


class SyncItemResult(BaseModel):
    client_uuid: str
    # saved: counted now. duplicate: was already counted. rejected: will never
    # be counted (see code / message), so the phone stops sending it.
    status: Literal["saved", "duplicate", "rejected"]
    submission_id: uuid.UUID | None = None
    code: str | None = None
    message: str | None = None
    # Only when khatm_code was sent. not_added: the khatm is over, deleted, or
    # for another recitation.
    khatm: Literal["added", "not_added"] | None = None


class SyncResult(BaseModel):
    results: list[SyncItemResult]
    totals: Totals


class SubmissionOut(ORMModel):
    id: uuid.UUID
    group_id: uuid.UUID | None = None
    week_id: uuid.UUID
    user_id: uuid.UUID
    recitation_id: uuid.UUID
    count: int
    note: str | None = None


class SubmissionResult(BaseModel):
    submission: SubmissionOut
    totals: Totals


class MySubmissionOut(BaseModel):
    """A user's own submission, enriched with the recitation's display names."""
    id: uuid.UUID
    recitation_id: uuid.UUID
    recitation_name: str
    urdu_name: str | None = None
    hindi_name: str | None = None
    count: int
    created_at: datetime          # when it was recited (see Submission.recited_at)

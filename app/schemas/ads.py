"""Ads in the app: what is allowed, and "Don't show this ad"."""
from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field, field_validator

Place = Literal["home", "groups", "history"]


class AdPolicy(BaseModel):
    on: bool
    per_day: int                 # at most this many a day on one phone
    wait_days: int               # none in the first days after installing
    places: list[str]
    words: list[str]             # an ad with one of these isn't shown (besides the app's own list)


class AdReport(BaseModel):
    place: Place
    ad_id: str | None = Field(default=None, max_length=300)          # AdMob's response id
    headline: str | None = Field(default=None, max_length=300)
    body: str | None = Field(default=None, max_length=300)
    advertiser: str | None = Field(default=None, max_length=300)

    @field_validator("ad_id", "headline", "body", "advertiser")
    @classmethod
    def _plain(cls, v: str | None) -> str | None:
        """An advertiser's words: one line and nothing that could play tricks in a log or an email."""
        if v is None:
            return None
        return " ".join("".join(c if c.isprintable() else " " for c in v).split()) or None

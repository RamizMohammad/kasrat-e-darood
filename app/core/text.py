"""Cleaning short texts people type for others to read."""
from __future__ import annotations

import re

_LINK = re.compile(r"://|www\.|\.(com|in|net|org|me|ly|link|xyz)\b", re.IGNORECASE)


def one_line(v: str) -> str:
    """Trimmed, runs of spaces and newlines collapsed. Raises ValueError for
    control characters and for the invisible marks that can turn text around."""
    v = " ".join(v.split())
    if any(ord(c) < 32 or 0x200E <= ord(c) <= 0x200F or 0x202A <= ord(c) <= 0x202E
           or 0x2066 <= ord(c) <= 0x2069 or ord(c) == 0xFEFF for c in v):
        raise ValueError("Contains characters that aren't allowed")
    return v


def looks_like_an_advert(v: str) -> bool:
    """A web address or a phone number where a name should be."""
    return bool(_LINK.search(v)) or sum(c.isdigit() for c in v) >= 7

"""Who sees ads in the app. The ads themselves come from AdMob; the app checks each one."""
from __future__ import annotations

from app.config.settings import settings
from app.core import clock
from app.models.user import User
from app.schemas.ads import AdPolicy
from app.services.user_service import age_on

ADULT = 18


def _list(raw: str) -> list[str]:
    return [w for w in (" ".join(p.split()) for p in raw.split(",")) if w]


def policy(user: User | None) -> AdPolicy:
    """Off for accounts under 18. Without an account, or without a date of
    birth, nobody's age is known: the ads are for all ages anyway."""
    young = (user is not None and user.birth_date is not None
             and age_on(user.birth_date, clock.local_today()) < ADULT)
    return AdPolicy(on=settings.ADS_ENABLED and not young, per_day=settings.ADS_PER_DAY,
                    wait_days=settings.ADS_WAIT_DAYS, places=_list(settings.ADS_PLACES),
                    words=_list(settings.ADS_BLOCKED_WORDS))

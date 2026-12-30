"""Ads: the switch, and reports of bad ones. Both work without an account."""
from __future__ import annotations

from fastapi import APIRouter, BackgroundTasks, Depends, Request
from loguru import logger

from app.config.settings import settings
from app.core.client_ip import client_ip
from app.core.exceptions import TooManyError
from app.database.redis import cache
from app.dependencies.auth import get_optional_user
from app.models.user import User
from app.schemas.ads import AdPolicy, AdReport
from app.schemas.auth import OkResponse
from app.services import ads_service
from app.services.email_service import email_service

router = APIRouter(prefix="/ads", tags=["ads"])

_REPORTS_PER_DAY = 20


@router.get("/policy", response_model=AdPolicy)
async def policy(user: User | None = Depends(get_optional_user)) -> AdPolicy:
    return ads_service.policy(user)


@router.post("/reports", response_model=OkResponse)
async def report(body: AdReport, request: Request, background: BackgroundTasks,
                 user: User | None = Depends(get_optional_user)) -> OkResponse:
    """Someone hid an ad. Block the advertiser in AdMob (Ad review center) if it was a bad one."""
    who = f"u:{user.id}" if user else f"ip:{client_ip(request)}"
    if await cache.hit(f"adreport:{who}", 86_400) > _REPORTS_PER_DAY:
        raise TooManyError("You have reported many ads today. Try again tomorrow.")
    logger.warning("Ad hidden on {}: {} | {} | {} | {}", body.place, body.advertiser or "-",
                   body.headline or "-", body.body or "-", body.ad_id or "-")
    if settings.SUPPORT_EMAIL:
        background.add_task(email_service.send_ad_notice, to_email=settings.SUPPORT_EMAIL, report=body)
    return OkResponse()

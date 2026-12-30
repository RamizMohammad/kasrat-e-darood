"""Shared khatms: start, my khatms, one khatm, who recited."""
from __future__ import annotations

import uuid

from fastapi import APIRouter, Depends, Path, status

from app.dependencies.auth import get_current_user
from app.models.user import User
from app.schemas.auth import OkResponse
from app.schemas.khatm import KhatmCreate, KhatmDetail, KhatmOut, KhatmUpdate
from app.services.khatm_service import khatm_service

router = APIRouter(prefix="/khatms", tags=["khatms"])

_CODE = Path(min_length=4, max_length=16, pattern=r"^[A-Za-z0-9]+$")


@router.post("", response_model=KhatmDetail, status_code=status.HTTP_201_CREATED)
async def start_khatm(body: KhatmCreate, user: User = Depends(get_current_user)) -> KhatmDetail:
    """Start a khatm. Send ``link`` to anyone: it opens the app, or a web page
    where people without the app can add their count."""
    return await khatm_service.start(user, body)


@router.get("/mine", response_model=list[KhatmOut])
async def my_khatms(user: User = Depends(get_current_user)) -> list[KhatmOut]:
    """Started or joined by you, or in one of your groups: open ones first,
    then those that ended in the last 30 days."""
    return await khatm_service.mine(user)


@router.get("/{code}", response_model=KhatmDetail)
async def get_khatm(code: str = _CODE, user: User = Depends(get_current_user)) -> KhatmDetail:
    """404 code=khatm_not_found, 410 code=khatm_deleted."""
    return await khatm_service.detail(user, code)


@router.patch("/{code}", response_model=KhatmDetail)
async def update_khatm(body: KhatmUpdate, code: str = _CODE,
                       user: User = Depends(get_current_user)) -> KhatmDetail:
    """The person who started it: words, target, last day, web page counts,
    or ``closed`` to end it early."""
    return await khatm_service.update(user, code, body)


@router.delete("/{code}", response_model=OkResponse)
async def delete_khatm(code: str = _CODE, user: User = Depends(get_current_user)) -> OkResponse:
    """Everyone's own logs stay; the khatm and the web page's names go."""
    await khatm_service.delete(user, code)
    return OkResponse()


@router.delete("/{code}/entries/{entry_id}", response_model=KhatmDetail)
async def remove_entry(entry_id: uuid.UUID, code: str = _CODE,
                       user: User = Depends(get_current_user)) -> KhatmDetail:
    """The person who started it can take anyone out; others only themselves."""
    return await khatm_service.remove_entry(user, code, entry_id)

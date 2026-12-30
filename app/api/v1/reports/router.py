"""Report or hide a public group, a khatm or a person; decide on reports."""
from __future__ import annotations

import uuid

from fastapi import APIRouter, BackgroundTasks, Depends, Query

from app.api.v1.users.router import _require_super_admin
from app.config.settings import settings
from app.dependencies.auth import get_current_user
from app.models.user import User
from app.schemas.auth import OkResponse
from app.schemas.report import (
    Decision, HiddenIds, HideBody, Kind, ReportCreate, ReportedItem, ShownAgain,
)
from app.services.email_service import email_service
from app.services.report_service import report_service

router = APIRouter(tags=["reports"])


@router.post("/reports", response_model=OkResponse)
async def report(body: ReportCreate, background: BackgroundTasks,
                 user: User = Depends(get_current_user)) -> OkResponse:
    """Tell us about a problem. It is also hidden from you from now on.
    Sending the same report again changes nothing."""
    name = await report_service.report(user, body)
    if name is not None and settings.SUPPORT_EMAIL:
        background.add_task(email_service.send_report_notice, to_email=settings.SUPPORT_EMAIL,
                            kind=body.kind, name=name, reason=body.reason, note=body.note)
    return OkResponse()


@router.post("/hides", response_model=OkResponse)
async def hide(body: HideBody, user: User = Depends(get_current_user)) -> OkResponse:
    """Don't show me this group (Find groups, group ranks) or khatm again."""
    await report_service.hide(user, body)
    return OkResponse()


@router.get("/hides", response_model=HiddenIds)
async def hidden(kind: Kind = Query(), user: User = Depends(get_current_user)) -> HiddenIds:
    """What you hid. The app leaves out the names and pictures of these people."""
    return HiddenIds(ids=await report_service.hidden(user, kind))


@router.delete("/hides", response_model=ShownAgain)
async def show_again(kind: Kind = Query(), user: User = Depends(get_current_user)) -> ShownAgain:
    """Bring back everything of this kind that you hid."""
    return ShownAgain(shown=await report_service.show_again(user, kind))


@router.get("/admin/reports", response_model=list[ReportedItem])
async def open_reports(user: User = Depends(get_current_user)) -> list[ReportedItem]:
    """Super admins: what is waiting for a decision, the most reported first."""
    _require_super_admin(user)
    return await report_service.open()


@router.post("/admin/reports/{kind}/{target_id}", response_model=OkResponse)
async def decide(kind: Kind, target_id: uuid.UUID, body: Decision,
                 user: User = Depends(get_current_user)) -> OkResponse:
    _require_super_admin(user)
    await report_service.decide(user, kind, target_id, body.decision)
    return OkResponse()

"""Category & recitation endpoints."""
from __future__ import annotations

import uuid
import hashlib

from fastapi import APIRouter, Depends, Query, Request, Response, status

from app.core.exceptions import PermissionDeniedError, UnauthorizedError
from app.dependencies.auth import get_current_user, get_optional_user
from app.models.user import GlobalRole, User
from app.schemas.recitation import (
    CategoryOut,
    RecitationCreate,
    RecitationOut,
    RecitationUpdate,
)

_LIBRARY_MANAGER_ROLES = {GlobalRole.SUPER_MEMBER, GlobalRole.SUPER_ADMIN}
from app.services.recitation_service import recitation_service

router = APIRouter(tags=["recitations"])


@router.get("/categories", response_model=list[CategoryOut])
async def list_categories(_: User = Depends(get_current_user)) -> list[CategoryOut]:
    cats = await recitation_service.list_categories()
    return [CategoryOut.model_validate(c) for c in cats]


@router.get("/recitations", response_model=list[RecitationOut])
async def list_recitations(
    request: Request,
    response: Response,
    group_id: uuid.UUID | None = None,
    q: str | None = Query(default=None, max_length=80),
    user: User | None = Depends(get_optional_user),
):
    """The library. Sends an ETag; a client that already has this version
    (If-None-Match) gets 304 and no body, so the app doesn't download the
    whole library on every launch.

    Open without signing in (the app can be used without an account), but only
    the plain list: a group's own recitations and searching need an account."""
    if user is None and (group_id is not None or q):
        raise UnauthorizedError("Missing bearer token")
    recs = await recitation_service.list_recitations(group_id, q)
    cats = await recitation_service.list_categories()
    etag = _library_etag(recs, cats, group_id, q)
    if etag in _if_none_match(request):
        return Response(status_code=304, headers={"ETag": etag})
    response.headers["ETag"] = etag
    return _with_category_names(recs, cats)


def _with_category_names(recs, cats) -> list[RecitationOut]:
    by_id = {c.id: c for c in cats}
    by_name = {c.name: c for c in cats}
    out = []
    for r in recs:
        item = RecitationOut.model_validate(r)
        c = by_id.get(r.category_id) or by_name.get(r.category)
        if c is not None:
            item.category_hindi, item.category_urdu = c.hindi_name, c.urdu_name
        out.append(item)
    return out


def _library_etag(recs, cats, group_id, q) -> str:
    """Changes whenever a recitation or category is added, edited, removed or
    re-sorted. Raise the number when the reply itself gets new fields."""
    h = hashlib.sha256()
    h.update(f"v2|{group_id}|{q or ''}|{len(recs)}".encode())
    for r in recs:
        h.update(f"|{r.id}:{r.updated_at.isoformat() if r.updated_at else ''}".encode())
    for c in cats:
        h.update(f"|{c.id}:{c.updated_at.isoformat() if c.updated_at else ''}".encode())
    return 'W/"' + h.hexdigest()[:32] + '"'


def _if_none_match(request: Request) -> set[str]:
    raw = request.headers.get("if-none-match", "")
    return {t.strip() for t in raw.split(",") if t.strip()}


@router.get("/recitations/{recitation_id}", response_model=RecitationOut)
async def get_recitation(
    recitation_id: uuid.UUID, _: User = Depends(get_current_user)
) -> RecitationOut:
    return RecitationOut.model_validate(await recitation_service.get(recitation_id))


@router.post("/recitations", response_model=RecitationOut,
             status_code=status.HTTP_201_CREATED)
async def create_recitation(
    body: RecitationCreate, user: User = Depends(get_current_user)
) -> RecitationOut:
    if user.role not in _LIBRARY_MANAGER_ROLES:
        raise PermissionDeniedError("Only super members or admins can add recitations")
    return RecitationOut.model_validate(await recitation_service.create(body, user))


@router.patch("/recitations/{recitation_id}", response_model=RecitationOut)
async def update_recitation(
    recitation_id: uuid.UUID, body: RecitationUpdate,
    user: User = Depends(get_current_user),
) -> RecitationOut:
    if user.role not in _LIBRARY_MANAGER_ROLES:
        raise PermissionDeniedError("Only super members or admins can edit recitations")
    return RecitationOut.model_validate(
        await recitation_service.update(recitation_id, body, user)
    )

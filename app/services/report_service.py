"""Reporting and hiding public groups, khatms and people, and deciding on reports."""
from __future__ import annotations

import uuid
from datetime import timedelta

from app.config.settings import settings
from app.core import clock
from app.core.exceptions import (
    ConflictError,
    NotFoundError,
    TooManyError,
)
from app.database.redis import cache
from app.models.group import Group, MemberStatus, Privacy
from app.models.khatm import Khatm
from app.models.report import Hide, Report
from app.models.user import User
from app.repositories.group_repo import group_repository, membership_repository
from app.repositories.khatm_repo import khatm_repository
from app.repositories.report_repo import hide_repository, report_repository
from app.repositories.user_repo import user_repository
from app.schemas.preferences import Preferences
from app.schemas.report import HideBody, ReportCreate, ReportedItem
from app.services import push_service
from app.services.board_service import is_hidden
from app.services.khatm_service import khatm_link, khatm_service


# What each kind of thing is called, and who made it.
_NAME = {"group": "name", "khatm": "title", "user": "display_name"}


def _repo(kind: str):
    return {"group": group_repository, "khatm": khatm_repository, "user": user_repository}[kind]


class ReportService:
    async def _target(self, kind: str, target_id: uuid.UUID) -> Group | Khatm | User:
        row = await _repo(kind).get(target_id)
        if row is None or (kind == "group" and row.is_global):
            raise NotFoundError("Not found", code=f"{kind}_not_found")
        return row

    async def _visible(self, user: User, kind: str, target_id: uuid.UUID) -> Group | Khatm | User:
        """Only what the person can see: a private group's existence isn't
        given away. (A khatm's id is known only to people with its link, a
        person's to those who saw them on a board.)"""
        row = await self._target(kind, target_id)
        if kind == "group" and row.privacy != Privacy.PUBLIC:
            m = await membership_repository.get(row.id, user.id)
            if m is None or m.status != MemberStatus.ACTIVE:
                raise NotFoundError("Not found", code="group_not_found")
        return row

    # ── Hide ─────────────────────────────────────────────────────────────

    async def hide(self, user: User, data: HideBody) -> None:
        await self._visible(user, data.kind, data.target_id)
        if data.kind == "user" and data.target_id == user.id:
            raise ConflictError("This is you", code="own")
        await hide_repository.create_unique(
            Hide(user_id=user.id, kind=data.kind, target_id=data.target_id, created_by=user.id))

    async def hidden(self, user: User, kind: str) -> list[uuid.UUID]:
        return await hide_repository.ids(user.id, kind)

    async def show_again(self, user: User, kind: str) -> int:
        return await hide_repository.show_again(user.id, kind)

    # ── Report ───────────────────────────────────────────────────────────

    async def report(self, user: User, data: ReportCreate) -> str | None:
        """Keep the report and hide it from this person. Returns the name to
        tell support about, or None for a repeated report."""
        row = await self._visible(user, data.kind, data.target_id)
        if (row.id if data.kind == "user" else row.owner_id) == user.id:
            raise ConflictError("This is your own", code="own")
        if (await report_repository.count_since(user.id, clock.now_utc() - timedelta(days=1))
                >= settings.REPORTS_PER_DAY):
            raise TooManyError("You have sent many reports today. Try again tomorrow.")
        new = await report_repository.create_unique(Report(
            reporter_id=user.id, kind=data.kind, target_id=row.id, reason=data.reason,
            note=data.note, created_by=user.id))
        await self.hide(user, HideBody(kind=data.kind, target_id=row.id))
        if new is None:
            return None
        # A person is never hidden from everyone by reports alone: that would be
        # a way to bully someone off the boards. An admin looks first.
        if data.kind != "user" and not row.under_review:
            settled = await report_repository.settled_accounts(
                data.kind, row.id, clock.now_utc() - timedelta(days=settings.REPORT_ACCOUNT_AGE_DAYS))
            if settled >= settings.REPORTS_TO_HIDE:
                row.under_review = True
                await _repo(data.kind).save(row)
        return getattr(row, _NAME[data.kind])

    # ── Decide (super admins) ────────────────────────────────────────────

    async def open(self) -> list[ReportedItem]:
        """Open reports, one item per group, khatm or person, the most reported first."""
        by_target: dict[tuple[str, uuid.UUID], list[Report]] = {}
        for r in await report_repository.open():
            by_target.setdefault((r.kind, r.target_id), []).append(r)
        out: list[ReportedItem] = []
        for (kind, target_id), reports in by_target.items():
            try:
                row = await self._target(kind, target_id)
            except NotFoundError:                          # deleted meanwhile
                continue
            owner = None if kind == "user" else await user_repository.get(row.owner_id)
            reasons: dict[str, int] = {}
            for r in reports:
                reasons[r.reason] = reasons.get(r.reason, 0) + 1
            out.append(ReportedItem(
                kind=kind, target_id=target_id,
                name=getattr(row, _NAME[kind]),
                description=None if kind == "user" else row.description if kind == "group" else row.note,
                owner_name=owner.display_name if owner else None,
                link=khatm_link(row.code) if kind == "khatm" else None,
                people=len(reports), reasons=reasons, notes=[r.note for r in reports if r.note],
                first_reported_at=reports[0].created_at,
                hidden=is_hidden(row) if kind == "user" else row.under_review))
        out.sort(key=lambda i: (-i.people, i.first_reported_at))
        return out

    async def decide(self, admin: User, kind: str, target_id: uuid.UUID, decision: str) -> None:
        row = await self._target(kind, target_id)
        if await report_repository.decide(kind, target_id, decision, admin.id) == 0:
            raise ConflictError("Already decided", code="already_decided")
        if kind == "user":
            if decision != "keep":
                await self._hide_person(row, admin, remove=decision == "remove")
            return
        if decision == "remove":
            if kind == "khatm":
                await khatm_service.remove(row)
            else:
                await self._remove_group(row, admin)
            return
        row.under_review = decision == "hide"
        await _repo(kind).save(row)

    @staticmethod
    async def _hide_person(user: User, admin: User, *, remove: bool) -> None:
        """"A member" on every board from now on; removed: also a plain name and
        no picture, wherever else they were shown."""
        user.preferences = Preferences.from_stored(user.preferences).model_copy(
            update={"hide_on_boards": True}).model_dump()
        if remove:
            user.display_name, user.photo_url, user.avatar = "Member", None, None
        user.updated_by = admin.id
        await user_repository.save(user)
        await cache.delete_prefix("board:")
        await cache.delete_prefix("community:top5:")

    @staticmethod
    async def _remove_group(group: Group, admin: User) -> None:
        group.deleted = True
        group.updated_by = admin.id
        await group_repository.save(group)
        await cache.delete_prefix(f"board:{group.id}")
        await cache.delete_prefix("board:groups")
        await push_service.send_to_topic(
            push_service.group_topic(group.id), "Group removed",
            f"{group.name} was removed because it broke the app's rules. "
            "Your recitations stay in your own stats.",
            {"type": "group.deleted", "group_id": str(group.id)})


report_service = ReportService()

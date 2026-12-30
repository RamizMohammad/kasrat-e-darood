"""Reports and hides."""
from __future__ import annotations

import uuid
from datetime import datetime

from sqlalchemy import delete, func, select, update

from app.database.postgres import db
from app.models.base import utcnow
from app.models.report import Hide, Report
from app.models.user import User
from app.repositories.base import BaseRepository


class ReportRepository(BaseRepository[Report]):
    def __init__(self) -> None:
        super().__init__(Report)

    async def count_since(self, user_id: uuid.UUID, since: datetime) -> int:
        stmt = select(func.count()).select_from(Report).where(
            Report.reporter_id == user_id, Report.created_at >= since)
        return int((await db().execute(stmt)).scalar_one())

    async def settled_accounts(self, kind: str, target_id: uuid.UUID, joined_before: datetime) -> int:
        """Open reports from accounts that aren't brand new: a handful of fresh
        accounts must not be able to take something down."""
        stmt = (select(func.count()).select_from(Report).join(User, User.id == Report.reporter_id)
                .where(Report.kind == kind, Report.target_id == target_id, Report.decision.is_(None),
                       Report.deleted.is_(False), User.deleted.is_(False), User.created_at < joined_before))
        return int((await db().execute(stmt)).scalar_one())

    async def open(self, limit: int = 500) -> list[Report]:
        stmt = self.live().where(Report.decision.is_(None)).order_by(Report.created_at).limit(limit)
        return list((await db().execute(stmt)).scalars().all())

    async def decide(self, kind: str, target_id: uuid.UUID, decision: str, by: uuid.UUID) -> int:
        stmt = (update(Report).where(Report.kind == kind, Report.target_id == target_id,
                                     Report.decision.is_(None), Report.deleted.is_(False))
                .values(decision=decision, decided_by=by, decided_at=utcnow(), updated_at=utcnow())
                .returning(Report.id).execution_options(synchronize_session=False))
        return len((await db().execute(stmt)).scalars().all())


class HideRepository(BaseRepository[Hide]):
    def __init__(self) -> None:
        super().__init__(Hide)

    async def ids(self, user_id: uuid.UUID, kind: str) -> list[uuid.UUID]:
        stmt = select(Hide.target_id).where(Hide.user_id == user_id, Hide.kind == kind)
        return list((await db().execute(stmt)).scalars().all())

    async def show_again(self, user_id: uuid.UUID, kind: str) -> int:
        stmt = (delete(Hide).where(Hide.user_id == user_id, Hide.kind == kind).returning(Hide.id)
                .execution_options(synchronize_session=False))
        return len((await db().execute(stmt)).scalars().all())


report_repository = ReportRepository()
hide_repository = HideRepository()

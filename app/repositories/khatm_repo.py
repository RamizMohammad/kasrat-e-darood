"""Khatms and their entries."""
from __future__ import annotations

import uuid
from datetime import date, datetime

from sqlalchemy import String, cast, distinct, func, or_, select, update

from app.database.postgres import db
from app.models.base import utcnow
from app.models.khatm import Khatm, KhatmEntry
from app.repositories.base import BaseRepository
from app.repositories.counters import _sync


class KhatmRepository(BaseRepository[Khatm]):
    def __init__(self) -> None:
        super().__init__(Khatm)

    async def by_code(self, code: str) -> Khatm | None:
        """Deleted ones too, so callers can say "ended" instead of "unknown"."""
        return (await db().execute(select(Khatm).where(Khatm.code == code).limit(1))).scalars().first()

    async def count_open_owned(self, owner_id: uuid.UUID, today: date) -> int:
        stmt = select(func.count()).select_from(Khatm).where(
            Khatm.owner_id == owner_id, Khatm.deleted.is_(False), Khatm.closed_at.is_(None),
            Khatm.ends_on >= today)
        return int((await db().execute(stmt)).scalar_one())

    async def count_started_since(self, owner_id: uuid.UUID, since: datetime) -> int:
        stmt = select(func.count()).select_from(Khatm).where(
            Khatm.owner_id == owner_id, Khatm.created_at >= since)
        return int((await db().execute(stmt)).scalar_one())

    async def for_user(self, user_id: uuid.UUID, group_ids: list[uuid.UUID], hidden: list[uuid.UUID],
                       since: date, limit: int = 100) -> list[Khatm]:
        """Started by them, taken part in, or in one of their groups."""
        took_part = select(KhatmEntry.khatm_id).where(
            KhatmEntry.user_id == user_id, KhatmEntry.deleted.is_(False))
        where = [Khatm.owner_id == user_id, Khatm.id.in_(took_part)]
        if group_ids:
            where.append(Khatm.group_id.in_(group_ids))
        stmt = self.live().where(or_(*where), Khatm.ends_on >= since)
        if hidden:
            stmt = stmt.where(Khatm.id.not_in(hidden))
        stmt = stmt.order_by(Khatm.ends_on, Khatm.created_at).limit(limit)
        return list((await db().execute(stmt)).scalars().all())

    async def for_group(self, group_id: uuid.UUID, since: date, limit: int = 50) -> list[Khatm]:
        stmt = (self.live().where(Khatm.group_id == group_id, Khatm.ends_on >= since)
                .order_by(Khatm.ends_on, Khatm.created_at).limit(limit))
        return list((await db().execute(stmt)).scalars().all())

    async def erase_owned(self, owner_id: uuid.UUID) -> list[uuid.UUID]:
        """Delete every khatm they started, words included. Returns the ids."""
        rows = (await db().execute(select(Khatm).where(Khatm.owner_id == owner_id))).scalars().all()
        for khatm in rows:
            khatm.deleted, khatm.title, khatm.note = True, "", None
        await db().flush()
        return [khatm.id for khatm in rows]

    async def add_total(self, khatm_id: uuid.UUID, delta: int) -> tuple[int, bool]:
        """total += delta in one UPDATE. Returns (new total, is the target
        reached for the first time?)."""
        stmt = (update(Khatm).where(Khatm.id == khatm_id)
                .values(total=func.greatest(Khatm.total + delta, 0), updated_at=utcnow())
                .returning(Khatm.total).execution_options(synchronize_session=False))
        total = int((await db().execute(stmt)).scalar_one())
        _sync(Khatm, khatm_id, total=total)
        if delta <= 0:
            return total, False
        now = utcnow()
        done = (update(Khatm).where(Khatm.id == khatm_id, Khatm.completed_at.is_(None),
                                    Khatm.total >= Khatm.target)
                .values(completed_at=now).returning(Khatm.id)
                .execution_options(synchronize_session=False))
        first = (await db().execute(done)).first() is not None
        if first:
            _sync(Khatm, khatm_id, completed_at=now)
        return total, first


class KhatmEntryRepository(BaseRepository[KhatmEntry]):
    def __init__(self) -> None:
        super().__init__(KhatmEntry)

    async def by_submission(self, submission_id: uuid.UUID) -> KhatmEntry | None:
        return await self.first(KhatmEntry.submission_id == submission_id)

    async def people(self, khatm_ids: list[uuid.UUID]) -> dict[uuid.UUID, int]:
        """App users once each, plus every name from the web page."""
        if not khatm_ids:
            return {}
        stmt = (select(KhatmEntry.khatm_id,
                       func.count(distinct(KhatmEntry.user_id))
                       + func.count().filter(KhatmEntry.user_id.is_(None)))
                .where(KhatmEntry.khatm_id.in_(khatm_ids), KhatmEntry.deleted.is_(False))
                .group_by(KhatmEntry.khatm_id))
        return {k: int(n) for k, n in (await db().execute(stmt)).all()}

    async def totals_of(self, user_id: uuid.UUID, khatm_ids: list[uuid.UUID]) -> dict[uuid.UUID, int]:
        if not khatm_ids:
            return {}
        stmt = (select(KhatmEntry.khatm_id, func.sum(KhatmEntry.count))
                .where(KhatmEntry.khatm_id.in_(khatm_ids), KhatmEntry.user_id == user_id,
                       KhatmEntry.deleted.is_(False)).group_by(KhatmEntry.khatm_id))
        return {k: int(n) for k, n in (await db().execute(stmt)).all()}

    async def by_user(self, khatm_id: uuid.UUID, limit: int) -> list[tuple[uuid.UUID, int, uuid.UUID]]:
        """(user, total, one of their entries), the most first."""
        total = func.sum(KhatmEntry.count)
        stmt = (select(KhatmEntry.user_id, total, func.min(cast(KhatmEntry.id, String)))
                .where(KhatmEntry.khatm_id == khatm_id, KhatmEntry.user_id.is_not(None),
                       KhatmEntry.deleted.is_(False))
                .group_by(KhatmEntry.user_id).order_by(total.desc(), KhatmEntry.user_id).limit(limit))
        return [(u, int(n), uuid.UUID(e)) for u, n, e in (await db().execute(stmt)).all()]

    async def guests(self, khatm_id: uuid.UUID, limit: int) -> list[KhatmEntry]:
        stmt = (self.live().where(KhatmEntry.khatm_id == khatm_id, KhatmEntry.user_id.is_(None))
                .order_by(KhatmEntry.count.desc(), KhatmEntry.created_at).limit(limit))
        return list((await db().execute(stmt)).scalars().all())

    async def user_ids(self, khatm_id: uuid.UUID) -> set[uuid.UUID]:
        stmt = select(distinct(KhatmEntry.user_id)).where(
            KhatmEntry.khatm_id == khatm_id, KhatmEntry.user_id.is_not(None), KhatmEntry.deleted.is_(False))
        return set((await db().execute(stmt)).scalars().all())

    async def guests_since(self, khatm_id: uuid.UUID, since: datetime) -> int:
        """Removed ones count too, or removing spam would make room for more."""
        stmt = select(func.count()).select_from(KhatmEntry).where(
            KhatmEntry.khatm_id == khatm_id, KhatmEntry.user_id.is_(None), KhatmEntry.created_at >= since)
        return int((await db().execute(stmt)).scalar_one())

    async def drop(self, *where) -> int:
        """Soft-delete the matching live entries; returns how much they counted."""
        stmt = (update(KhatmEntry).where(KhatmEntry.deleted.is_(False), *where)
                .values(deleted=True, updated_at=utcnow()).returning(KhatmEntry.count)
                .execution_options(synchronize_session=False))
        return sum(int(n) for n in (await db().execute(stmt)).scalars().all())

    async def forget_guests(self, khatm_ids: list[uuid.UUID]) -> None:
        if khatm_ids:
            await db().execute(update(KhatmEntry)
                               .where(KhatmEntry.khatm_id.in_(khatm_ids), KhatmEntry.name.is_not(None))
                               .values(name=None, updated_at=utcnow())
                               .execution_options(synchronize_session=False))


khatm_repository = KhatmRepository()
khatm_entry_repository = KhatmEntryRepository()

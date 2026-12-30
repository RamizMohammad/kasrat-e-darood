"""The core submission use-case: store a recitation and roll up all totals."""
from __future__ import annotations

from datetime import date, datetime, timedelta, timezone

import uuid

from app.core import clock
from app.core.exceptions import (
    AppError,
    ConflictError,
    NotFoundError,
    PermissionDeniedError,
    ValidationAppError,
)
from app.database.postgres import after_commit
from app.database.redis import cache
from app.models.activity import ActivityItem
from app.models.submission import Submission
from app.models.user import User
from app.models.weekly_session import WeeklySession
from app.repositories.activity_repo import activity_repository
from app.repositories.counters import claim_undo, inc_user_lifetime, inc_week, lock_user
from app.repositories.recitation_repo import recitation_repository
from app.repositories.submission_repo import submission_repository
from app.repositories.weekly_repo import weekly_repository
from app.schemas.submission import (
    BulkItem,
    BulkSubmissionCreate,
    MySubmissionOut,
    SubmissionCreate,
    SubmissionResult,
    SubmissionOut,
    SyncItem,
    SyncItemResult,
    SyncRequest,
    SyncResult,
    Totals,
)
from app.config.settings import settings
from loguru import logger
from app.services.push_service import ACTIVITY_TOPIC, send_to_community
from app.services.streak_service import streak_service


def stats_cache_key(user_id) -> str:
    """Cache key for GET /statistics/me (cleared on every log and undo)."""
    return f"stats:me:{user_id}"


def public_name(user: User) -> str:
    """The name others see in the feed and pushes: "A member" for people who
    hide themselves on boards."""
    from app.services.board_service import HIDDEN_NAME, is_hidden
    return HIDDEN_NAME if is_hidden(user) else user.display_name


async def community_push_allowed(user: User) -> bool:
    """At most one "X completed …" community push per user per cooldown, so
    nobody can spam every phone by logging count=1 over and over."""
    return await cache.claim(f"push-cooldown:{user.id}", settings.COMMUNITY_PUSH_COOLDOWN_SECONDS)


def _start_of_today() -> datetime:
    """Start of today in the app's time zone (IST), as a UTC instant."""
    return clock.start_of_today()


class SubmissionService:
    async def submit(self, user: User, data: SubmissionCreate, notify: bool = True) -> SubmissionResult:
        """Store one log. It belongs to the user: it counts this (global) week
        on the global board and on every group board the user is in."""
        _, stored = await self._save(user, data.group_id, [data], note=data.note)
        submission, name, new = stored[0]
        if new and notify:
            await self._announce(user, "New recitation logged",
                                 f"{public_name(user)} completed {name} ×{data.count}")
        return await self._result(user, submission.week_id, submission)

    async def _save(self, user: User, source_id: uuid.UUID | None,
                    items: list[SubmissionCreate] | list[BulkItem], note: str | None = None,
                    ) -> tuple[WeeklySession, list[tuple[Submission, str, bool]]]:
        """Store the logs and roll everything up once. All or nothing: any
        error rolls the whole request back. Returns (submission, recitation
        name, new?) per item; a repeated client_uuid gives the first one back
        and counts nothing."""
        from app.services.community_service import community_service
        from app.services.weekly_service import weekly_service

        global_group = await community_service.get_or_create_global_group()
        group_id = await self._source_group(user, source_id, global_group.id)
        week = await weekly_service.current()

        await lock_user(user.id)
        per_day: dict[date, int] = {}
        stored = [await self._store(user, item, group_id, global_group.id, week, per_day, note)
                  for item in items]
        added = sum(s.count for s, _, new in stored if new)
        if added:                                   # 0 = a retry: already counted
            await self._roll_up(user, week, added)
        return week, stored

    async def _roll_up(self, user: User, week: WeeklySession, added: int) -> None:
        # Roll-ups: atomic server-side increments (see repositories/counters).
        await inc_user_lifetime(user.id, added)     # also refreshes user.lifetime_total
        await streak_service.refresh(user)
        try:
            from app.services.member_service import member_service
            await member_service.check_goals(user, week)
        except Exception:  # pragma: no cover - a push must never break a log
            logger.exception("goal check failed")
        # Last: everyone's logs update this one row, so hold its lock briefly.
        await inc_week(week.id, user.id, added)
        await self._invalidate(user.id)

    async def sync(self, user: User, data: SyncRequest) -> SyncResult:
        """Counts kept on the phone, sent when it's online again.

        Unlike submit_bulk, each item stands alone: one the rules refuse never
        holds back the rest. They count in the week that is open now (a closed
        week's results never change) but on the day they were recited.
        """
        from app.services.community_service import community_service
        from app.services.khatm_service import khatm_service
        from app.services.weekly_service import weekly_service

        global_group = await community_service.get_or_create_global_group()
        week = await weekly_service.current()
        await lock_user(user.id)

        results: list[SyncItemResult] = []
        fresh: list[tuple[Submission, str]] = []
        for_khatm: list[tuple[Submission, str]] = []
        per_day: dict[date, int] = {}
        for item in data.items:
            try:
                s, name, new = await self._store(user, item, None, global_group.id, week, per_day, None)
            except ConflictError:
                results.append(SyncItemResult(client_uuid=item.client_uuid, status="duplicate"))
            except AppError as e:
                results.append(SyncItemResult(client_uuid=item.client_uuid, status="rejected",
                                              code=e.code, message=e.message))
            else:
                result = SyncItemResult(client_uuid=item.client_uuid, submission_id=s.id,
                                        status="saved" if new else "duplicate")
                results.append(result)
                if new:
                    fresh.append((s, name))
                if item.khatm_code and new:
                    for_khatm.append((s, item.khatm_code))
                elif item.khatm_code:           # sent before: say what happened then
                    result.khatm = "added" if await khatm_service.was_added(s.id) else "not_added"
        if for_khatm:
            added = await khatm_service.add_logs(user, for_khatm)
            for result in results:
                result.khatm = result.khatm or added.get(result.submission_id)
        if fresh:
            await self._roll_up(user, week, sum(s.count for s, _ in fresh))
            await self._announce_fresh(user, fresh)
        return SyncResult(results=results, totals=await self._totals(user, week.id))

    async def _announce_fresh(self, user: User, fresh: list[tuple[Submission, str]]) -> None:
        """Tell the community about what was just recited, not about old counts."""
        since = clock.now_utc() - timedelta(hours=1)
        now = [(s, name) for s, name in fresh if s.recited_at >= since]
        if len(now) == 1:
            s, name = now[0]
            await self._announce(user, "New recitation logged",
                                 f"{public_name(user)} completed {name} ×{s.count}")
        elif now:
            await self._announce(
                user, "New recitations logged",
                f"{public_name(user)} logged {len(now)} recitations (×{sum(s.count for s, _ in now)}).")

    @staticmethod
    def _recited(item: SubmissionCreate | BulkItem | SyncItem) -> datetime:
        return clock.recited_at(item.recited_at, settings.SUBMISSION_BACKDATE_DAYS)

    @classmethod
    async def _store(cls, user: User, item: SubmissionCreate | BulkItem | SyncItem,
                     group_id: uuid.UUID | None, feed_id: uuid.UUID, week: WeeklySession,
                     per_day: dict[date, int], note: str | None) -> tuple[Submission, str, bool]:
        """``per_day``: what is already counted per local day, filled in here
        as the days come up and shared by one request's items."""
        recitation = await recitation_repository.get(item.recitation_id)
        name = recitation.english_name if recitation else "Recitation"
        # Idempotency: a repeated client_uuid returns the existing log. Checked
        # before the limits, so a retry never fails on what it already added.
        if item.client_uuid:
            existing = await submission_repository.find_by_client_uuid(user.id, item.client_uuid)
            if existing is not None:
                return existing, name, False
        if recitation is None:
            raise NotFoundError("Recitation not found")
        if item.count <= 0:
            raise ValidationAppError("The count must be more than zero.", code="bad_count")
        if item.count > settings.SUBMISSION_MAX_COUNT:
            raise ValidationAppError(
                f"One log can be at most {settings.SUBMISSION_MAX_COUNT:,}.", code="log_too_large")
        recited = cls._recited(item)
        day = clock.local_today(recited)
        if day not in per_day:
            per_day[day] = await submission_repository.sum_for_user_between(
                user.id, clock.start_of_local_day(day), clock.start_of_local_day(day + timedelta(days=1)))
        left = max(0, settings.SUBMISSION_MAX_PER_DAY - per_day[day])
        if item.count > left:
            raise ValidationAppError(
                f"You can log up to {settings.SUBMISSION_MAX_PER_DAY:,} a day. "
                f"You have {left:,} left for that day.", code="daily_limit")

        submission = Submission(
            group_id=group_id, week_id=week.id, user_id=user.id,
            recitation_id=item.recitation_id, count=item.count, note=note,
            client_uuid=item.client_uuid, created_by=user.id, recited_at=recited,
        )
        if await submission_repository.create_unique(submission) is None:
            raise ConflictError("Duplicate submission")
        per_day[day] += item.count
        await activity_repository.create(ActivityItem(
            group_id=feed_id, actor_id=user.id, type="submission.created",
            text=f"{public_name(user)} completed {name} ×{item.count}",
            payload={"recitation_id": str(item.recitation_id), "count": item.count},
            created_by=user.id,
        ))
        return submission, name, True

    @staticmethod
    async def _announce(user: User, title: str, text: str) -> None:
        """Tell the community (sent after the log is saved)."""
        try:
            if await community_push_allowed(user):
                await send_to_community(title, text, kind=ACTIVITY_TOPIC)
        except Exception:  # pragma: no cover - a push must never break a log
            logger.exception("community push failed")

    @staticmethod
    async def _source_group(user: User, group_id, global_id):
        """Where a log was made from (optional). A group you're not in is refused."""
        if group_id is None or group_id == global_id:
            return None
        from app.repositories.group_repo import membership_repository
        from app.models.group import MemberStatus
        m = await membership_repository.get(group_id, user.id)
        if m is None or m.status != MemberStatus.ACTIVE:
            raise PermissionDeniedError("You are not a member of this group", code="not_member")
        return group_id

    @staticmethod
    async def _invalidate(user_id) -> None:
        """Clear the cached boards and stats once the change is saved (sooner,
        someone could cache the old numbers again)."""
        from app.services.board_service import board_prefixes_for
        prefixes = ["dashboard:", stats_cache_key(user_id),
                    *await board_prefixes_for(user_id)]

        async def clear() -> None:
            await cache.delete_prefixes(prefixes)

        await after_commit(clear)

    async def submit_bulk(self, user: User, data: BulkSubmissionCreate) -> Totals:
        _, stored = await self._save(user, data.group_id, data.items)
        added = [s.count for s, _, new in stored if new]
        if added:
            # One summary push for the whole batch.
            n = len(added)
            await self._announce(
                user, "New recitations logged",
                f"{public_name(user)} logged {n} "
                f"{'recitation' if n == 1 else 'recitations'} (×{sum(added)}).")
        return await self._totals(user, stored[-1][0].week_id)

    async def recent_for_user(
        self, user: User, limit: int = 20
    ) -> list[MySubmissionOut]:
        """The user's most recent submissions, enriched with recitation names."""
        return await self.page_for_user(user, limit, None)

    async def page_for_user(self, user: User, limit: int, before) -> list[MySubmissionOut]:
        """A page of the user's submissions, newest first (see the /me route)."""
        subs = await submission_repository.page_for_user(user.id, limit, before)
        recs = await recitation_repository.get_many({s.recitation_id for s in subs})
        out: list[MySubmissionOut] = []
        for s in subs:
            rec = recs.get(s.recitation_id)
            out.append(MySubmissionOut(
                id=s.id, recitation_id=s.recitation_id,
                recitation_name=rec.english_name if rec else "Recitation",
                urdu_name=rec.urdu_name if rec else None,
                hindi_name=rec.hindi_name if rec else None,
                count=s.count, created_at=s.recited_at,
            ))
        return out

    async def undo(self, user: User, submission_id: uuid.UUID) -> Totals:
        submission = await submission_repository.get(submission_id)
        if submission is None:
            raise NotFoundError("Submission not found")
        if submission.user_id != user.id:
            raise PermissionDeniedError("Cannot undo another user's submission")
        window = timedelta(seconds=settings.SUBMISSION_UNDO_WINDOW_SECONDS)
        created = submission.created_at
        if created.tzinfo is None:  # stored as naive UTC by some drivers
            created = created.replace(tzinfo=timezone.utc)
        if datetime.now(timezone.utc) - created > window:
            raise ConflictError("Undo window has passed")

        # Claim the undo atomically so a double tap can't subtract twice.
        if not await claim_undo(submission.id):
            raise NotFoundError("Submission not found")
        await inc_user_lifetime(user.id, -submission.count)
        from app.services.khatm_service import khatm_service
        await khatm_service.undo_log(submission.id)
        await inc_week(submission.week_id, user.id, -submission.count)
        await streak_service.refresh(user)       # undoing today's only log breaks it
        await self._invalidate(user.id)
        return await self._totals(user, submission.week_id)

    async def _result(self, user, week_id, submission) -> SubmissionResult:
        return SubmissionResult(
            submission=SubmissionOut.model_validate(submission),
            totals=await self._totals(user, week_id),
        )

    async def _totals(self, user: User, week_id) -> Totals:
        user_week = await submission_repository.sum_for_user_week(week_id, user.id)
        today = await submission_repository.sum_for_user_since_all_groups(
            user.id, _start_of_today()
        )
        week = await weekly_repository.get(week_id)
        return Totals(
            user_week=user_week,
            user_lifetime=user.lifetime_total,
            group_week=week.group_total if week else 0,
            today=today,
            streak=user.streak_days,
        )


submission_service = SubmissionService()

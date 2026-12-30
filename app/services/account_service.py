"""What account deletion removes besides the user row itself.

Counts stay in the community's and groups' past totals, but nothing left
behind names the person: groups they own pass to someone else, and their
memberships, khatms, reports, phones, inbox, feed rows, notes and codes go.
"""
from __future__ import annotations

import uuid

from sqlalchemy import case, delete, select, update

from app.database.postgres import after_commit, db
from app.database.redis import cache
from app.models.activity import ActivityItem, DeviceToken, Notification, PasswordResetCode
from app.models.base import utcnow
from app.models.group import (
    Group,
    JoinRequest,
    MemberRole,
    Membership,
    MemberStatus,
    RequestStatus,
)
from app.models.report import Hide, Report
from app.models.submission import Submission
from app.models.user import User
from app.models.weekly_session import WeeklySession
from app.repositories.group_repo import group_repository, membership_repository
from app.services import push_service
from app.services.board_service import HIDDEN_NAME, winners_text
from app.services.device_service import device_service
from app.services.member_service import audit
from app.services.submission_service import stats_cache_key

# Feed rows that are only about what this person did.
_OWN_ROWS = ("submission.created", "group.join")


async def erase_account_data(user: User) -> None:
    """Safe to run again on an account that was already deleted."""
    touched = await _hand_over_groups(user)
    touched |= await _leave_everywhere(user)
    await _forget_khatms(user)
    await _forget_devices(user)
    await _scrub_history(user)

    prefixes = ["dashboard:", "community:top5:", stats_cache_key(user.id),
                "board:global", "board:groups", *(f"board:{gid}" for gid in touched)]

    async def clear() -> None:
        await cache.delete_prefixes(prefixes)

    await after_commit(clear)


async def _next_owner(group_id: uuid.UUID, leaving: uuid.UUID) -> Membership | None:
    """The highest role, then whoever joined first."""
    order = case({"admin": 0, "moderator": 1, "member": 2}, value=Membership.role, else_=3)
    stmt = (select(Membership)
            .join(User, User.id == Membership.user_id)
            .where(Membership.group_id == group_id, Membership.user_id != leaving,
                   Membership.deleted.is_(False), Membership.status == MemberStatus.ACTIVE,
                   User.deleted.is_(False))
            .order_by(order, Membership.created_at, Membership.id).limit(1))
    return (await db().execute(stmt)).scalars().first()


async def _hand_over_groups(user: User) -> set[uuid.UUID]:
    stmt = (select(Group).where(Group.owner_id == user.id, Group.deleted.is_(False),
                                Group.is_global.is_(False))
            .order_by(Group.id).with_for_update())
    groups = list((await db().execute(stmt)).scalars().all())
    for group in groups:
        heir = await _next_owner(group.id, user.id)
        if heir is None:                       # nobody left to run it
            group.deleted = True
            await group_repository.save(group)
            continue
        heir.role = MemberRole.OWNER
        await membership_repository.save(heir)
        group.owner_id = heir.user_id
        await group_repository.save(group)
        await audit(group, user, "owner.transfer", heir.user_id, {"reason": "account_deleted"})
        await device_service.notify([heir.user_id], "group.role", group.name,
                                    f"You're now the owner of {group.name}.",
                                    {"group_id": str(group.id), "role": "owner"})
    return {g.id for g in groups}


async def _leave_everywhere(user: User) -> set[uuid.UUID]:
    """End every membership (bans included) and free the seats."""
    tokens = await device_service.tokens(user.id)
    stmt = (select(Membership, Group.is_global).join(Group, Group.id == Membership.group_id)
            .where(Membership.user_id == user.id, Membership.deleted.is_(False))
            .order_by(Membership.group_id))
    left: set[uuid.UUID] = set()
    for m, is_global in (await db().execute(stmt)).all():
        had_seat = m.status != MemberStatus.BANNED
        await membership_repository.soft_delete(m)
        left.add(m.group_id)
        if is_global:                          # it doesn't count seats
            continue
        if had_seat:
            await group_repository.free_seat(m.group_id)
        await push_service.unsubscribe(tokens, push_service.group_topic(m.group_id))
    await db().execute(update(JoinRequest)
                       .where(JoinRequest.user_id == user.id, JoinRequest.deleted.is_(False),
                              JoinRequest.status == RequestStatus.PENDING)
                       .values(deleted=True, updated_at=utcnow())
                       .execution_options(synchronize_session=False))
    return left


async def _forget_khatms(user: User) -> None:
    from app.services.khatm_service import khatm_service
    await khatm_service.forget_user(user)
    about_them = lambda t: (t.kind == "user") & (t.target_id == user.id)      # noqa: E731
    for stmt in (delete(Hide).where((Hide.user_id == user.id) | about_them(Hide)),
                 delete(Report).where((Report.reporter_id == user.id) | about_them(Report))):
        await db().execute(stmt.execution_options(synchronize_session=False))


async def _forget_devices(user: User) -> None:
    for stmt in (
        delete(DeviceToken).where(DeviceToken.user_id == user.id),
        delete(PasswordResetCode).where(PasswordResetCode.user_id == user.id),     # holds the email
        delete(Notification).where(Notification.user_id == user.id),
        # "<name> asked to join" in the admins' inboxes.
        delete(Notification).where(Notification.type == "group.request",
                                   Notification.data["user_id"].astext == str(user.id)),
    ):
        await db().execute(stmt.execution_options(synchronize_session=False))


async def _scrub_history(user: User) -> None:
    uid = str(user.id)
    await db().execute(delete(ActivityItem)
                       .where(ActivityItem.actor_id == user.id, ActivityItem.type.in_(_OWN_ROWS))
                       .execution_options(synchronize_session=False))
    await db().execute(update(Submission)
                       .where(Submission.user_id == user.id, Submission.note.is_not(None))
                       .values(note=None).execution_options(synchronize_session=False))
    # Stored "Top: Ali, Sara" lines: readers rebuild the names, so keep none.
    rows = (await db().execute(select(ActivityItem).where(
        ActivityItem.type == "week.winners",
        ActivityItem.payload.contains({"top": [{"user_id": uid}]})))).scalars().all()
    for row in rows:
        row.text = winners_text(int(row.payload.get("week_number") or 0),
                                int(row.payload.get("total") or 0), [])
    weeks = (await db().execute(select(WeeklySession).where(
        WeeklySession.hall_of_fame.contains([{"user_id": uid}])))).scalars().all()
    for week in weeks:
        week.hall_of_fame = [{**h, "display_name": HIDDEN_NAME} if h.get("user_id") == uid else h
                             for h in week.hall_of_fame]
    await db().flush()

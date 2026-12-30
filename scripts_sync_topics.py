"""Put every phone in the notification topics of its groups, and take it out of
the groups its owner left. For after "FCM topic … failed" was in the log.

    docker exec kasrat-api python -m scripts_sync_topics

Safe to run again. Phones also repair the first half themselves: the app
registers again once a week.
"""
from __future__ import annotations

import asyncio
import sys
from collections import defaultdict

from sqlalchemy import select

from app.config.settings import settings
from app.database.postgres import close_postgres, db, session_scope
from app.models.activity import DeviceToken
from app.models.group import Group, Membership, MemberStatus
from app.models.user import User
from app.security.firebase import init_firebase
from app.services import push_service
from app.services.device_service import wants_group_pushes


async def plan() -> tuple[dict[str, set[str]], dict[str, set[str]]]:
    """(topic → tokens to put in, topic → tokens to take out)"""
    stmt = (select(DeviceToken.fcm_token, User, Membership.group_id, Membership.status,
                   Membership.deleted, Group.deleted)
            .join(User, User.id == DeviceToken.user_id)
            .join(Membership, Membership.user_id == User.id)
            .join(Group, Group.id == Membership.group_id)
            .where(DeviceToken.deleted.is_(False), User.deleted.is_(False),
                   Group.is_global.is_(False)))       # everyone's group has no topic of its own
    into: dict[str, set[str]] = defaultdict(set)
    out: dict[str, set[str]] = defaultdict(set)
    for token, user, group_id, status, left, closed in (await db().execute(stmt)).all():
        member = status == MemberStatus.ACTIVE and not left and not closed
        (into if member and wants_group_pushes(user) else out)[push_service.group_topic(group_id)].add(token)
    for topic, tokens in into.items():         # left once and joined again: two rows
        out[topic] -= tokens
    return into, {topic: tokens for topic, tokens in out.items() if tokens}


async def main() -> int:
    if not settings.FIREBASE_CREDENTIALS_FILE:
        print("FIREBASE_CREDENTIALS_FILE is not set")
        return 1
    init_firebase()
    async with session_scope():
        into, out = await plan()
    await close_postgres()
    failed = 0
    for subscribe, topics in ((True, into), (False, out)):
        for topic, tokens in topics.items():
            ok = await asyncio.to_thread(push_service.topic_sync, subscribe, sorted(tokens), topic)
            failed += not ok
    print(f"{len(into)} topics joined, {len(out)} left, {failed} failed" + (" (see the log above)" if failed else ""))
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(asyncio.run(main()))

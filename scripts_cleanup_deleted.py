"""Finish the clean-up for accounts deleted before erase_account_data existed.

Hands over the circles they still own and removes their memberships, devices
and old names. Run once after deploying (running it again is harmless):

    docker exec kasrat-api python -m scripts_cleanup_deleted
"""
from __future__ import annotations

import asyncio

from sqlalchemy import select

from app.database.postgres import close_postgres, db, session_scope
from app.database.redis import cache
from app.models.user import User
from app.security.firebase import init_firebase
from app.services.account_service import erase_account_data


async def main() -> None:
    init_firebase()
    await cache.connect()
    async with session_scope():
        ids = list((await db().execute(select(User.id).where(User.deleted.is_(True)))).scalars().all())
    for uid in ids:                            # one transaction per account
        async with session_scope():
            user = await db().get(User, uid)
            if user is not None:
                await erase_account_data(user)
    print(f"cleaned {len(ids)} deleted accounts")
    await cache.close()
    await close_postgres()


if __name__ == "__main__":
    asyncio.run(main())

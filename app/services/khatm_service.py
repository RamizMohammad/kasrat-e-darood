"""Shared khatms: start one, send its link, fill it together.

A count from the app is an ordinary log (it counts on the boards like any
other) that also has an entry in the khatm. People without the app add a name
and a number on the web page; those count only in the khatm.
"""
from __future__ import annotations

import re
import secrets
import uuid
from datetime import date, timedelta

from app.config.settings import settings
from app.core import clock
from app.core.exceptions import (
    AppError,
    ConflictError,
    GoneError,
    NotFoundError,
    PermissionDeniedError,
    TooManyError,
    ValidationAppError,
)
from app.core.text import looks_like_an_advert, one_line
from app.database.redis import cache
from app.models.category import Recitation
from app.models.khatm import Khatm, KhatmEntry
from app.models.submission import Submission
from app.models.user import User
from app.repositories.group_repo import membership_repository
from app.repositories.khatm_repo import khatm_entry_repository, khatm_repository
from app.repositories.recitation_repo import recitation_repository
from app.repositories.report_repo import hide_repository
from app.repositories.user_repo import user_repository
from app.schemas.khatm import KhatmCreate, KhatmDetail, KhatmOut, KhatmPerson, KhatmUpdate
from app.services import push_service
from app.services.board_service import HIDDEN_NAME, board_user
from app.services.device_service import device_service
from app.services.group_service import CODE_ALPHABET, load_group, require_member
from app.services.submission_service import public_name

CODE_LENGTH = 8                     # 31^8 ≈ 850 billion: a link can't be guessed
SHOW_AFTER_END_DAYS = 30            # an ended khatm stays in the lists this long
MAX_DAYS = 366
TELL_AT_MOST = 500                  # people who hear that it is complete

_TOKEN = re.compile(r"^[A-Za-z0-9_-]{16,64}$")


def khatm_link(code: str) -> str:
    return f"{settings.INVITE_LINK_BASE.rstrip('/')}/k/{code}"


def state_of(khatm: Khatm, today: date | None = None) -> str:
    if khatm.closed_at is not None:
        return "closed"
    return "ended" if (today or clock.local_today()) > khatm.ends_on else "open"


def _new_code() -> str:
    return "".join(secrets.choice(CODE_ALPHABET) for _ in range(CODE_LENGTH))


def _check_end(ends_on: date) -> None:
    today = clock.local_today()
    if ends_on < today:
        raise ValidationAppError("Choose a day that hasn't passed.", code="bad_end")
    if ends_on > today + timedelta(days=MAX_DAYS):
        raise ValidationAppError("A khatm can run for a year at most.", code="bad_end")


class KhatmService:
    # ── Loading ──────────────────────────────────────────────────────────

    async def load(self, code: str) -> Khatm:
        khatm = await khatm_repository.by_code("".join(code.split()).upper())
        if khatm is None:
            raise NotFoundError("Khatm not found", code="khatm_not_found")
        if khatm.deleted:
            raise GoneError("This khatm was deleted", code="khatm_deleted")
        return khatm

    async def _own(self, user: User, code: str) -> Khatm:
        khatm = await self.load(code)
        if khatm.owner_id != user.id:
            raise PermissionDeniedError("Only the person who started it can do this", code="not_owner")
        return khatm

    # ── Start / read ─────────────────────────────────────────────────────

    async def start(self, user: User, data: KhatmCreate) -> KhatmDetail:
        _check_end(data.ends_on)
        if await recitation_repository.get(data.recitation_id) is None:
            raise NotFoundError("Recitation not found")
        today = clock.local_today()
        if (await khatm_repository.count_open_owned(user.id, today) >= settings.KHATMS_MAX_OPEN
                or await khatm_repository.count_started_since(user.id, clock.start_of_today())
                >= settings.KHATMS_MAX_OPEN):
            raise ConflictError(f"You can have {settings.KHATMS_MAX_OPEN} khatms open at a time",
                                code="too_many_khatms")
        group = None
        if data.group_id is not None:
            group = await load_group(data.group_id)
            if group.is_global:
                raise ValidationAppError("Choose one of your own groups", code="global_group")
            await require_member(group, user)
        khatm = None
        for _ in range(8):
            khatm = await khatm_repository.create_unique(Khatm(
                code=_new_code(), owner_id=user.id, group_id=data.group_id,
                recitation_id=data.recitation_id, title=data.title, note=data.note,
                target=data.target, ends_on=data.ends_on, guests=data.guests, created_by=user.id))
            if khatm is not None:
                break
        if khatm is None:  # pragma: no cover
            raise AppError("Could not make a link, try again", code="code_exhausted")
        if group is not None and await cache.claim(f"khatm-push:{group.id}", 3600):
            await push_service.send_to_topic(
                push_service.group_topic(group.id), group.name,
                f"{public_name(user)} started a khatm: {khatm.title}",
                {"type": "khatm.started", "khatm_code": khatm.code, "group_id": str(group.id)})
        return await self._detail(khatm, user)

    async def mine(self, user: User) -> list[KhatmOut]:
        """Started by you, joined by you, or in one of your groups. Open ones
        first, then the ones that ended in the last month."""
        rows = await khatm_repository.for_user(
            user.id, await membership_repository.active_group_ids(user.id),
            await hide_repository.ids(user.id, "khatm"),
            clock.local_today() - timedelta(days=SHOW_AFTER_END_DAYS))
        return await self._cards(rows, user)

    async def in_group(self, user: User, group_id: uuid.UUID) -> list[KhatmOut]:
        group = await load_group(group_id)
        await require_member(group, user)
        rows = await khatm_repository.for_group(
            group.id, clock.local_today() - timedelta(days=SHOW_AFTER_END_DAYS))
        return await self._cards(rows, user)

    async def detail(self, user: User, code: str) -> KhatmDetail:
        return await self._detail(await self.load(code), user)

    async def _cards(self, rows: list[Khatm], viewer: User | None) -> list[KhatmOut]:
        ids = [k.id for k in rows]
        recs = await recitation_repository.get_many({k.recitation_id for k in rows})
        owners = await user_repository.get_many({k.owner_id for k in rows})
        people = await khatm_entry_repository.people(ids)
        mine = await khatm_entry_repository.totals_of(viewer.id, ids) if viewer else {}
        out = [self._card(k, recs.get(k.recitation_id), owners.get(k.owner_id), viewer,
                          people.get(k.id, 0), mine.get(k.id, 0)) for k in rows]
        out.sort(key=lambda k: k.state != "open")          # stable: soonest to end stays first
        return out

    @staticmethod
    def _card(k: Khatm, rec: Recitation | None, owner: User | None, viewer: User | None,
              people: int, mine: int) -> KhatmOut:
        is_owner = viewer is not None and k.owner_id == viewer.id
        return KhatmOut(
            id=k.id, code=k.code, link=khatm_link(k.code), title=k.title, note=k.note,
            recitation_id=k.recitation_id,
            recitation_name=rec.english_name if rec else "Recitation",
            urdu_name=rec.urdu_name if rec else None,
            hindi_name=rec.hindi_name if rec else None,
            target=k.target, total=k.total, my_total=mine, people=people,
            ends_on=k.ends_on, state=state_of(k), guests=k.guests, group_id=k.group_id,
            owner_name=(owner.display_name if is_owner and owner else
                        public_name(owner) if owner else HIDDEN_NAME),
            is_owner=is_owner, completed_at=k.completed_at, created_at=k.created_at)

    async def _detail(self, khatm: Khatm, viewer: User | None, limit: int = 200) -> KhatmDetail:
        card = (await self._cards([khatm], viewer))[0]
        return KhatmDetail(**card.model_dump(), who=await self._who(khatm, viewer, limit))

    @staticmethod
    async def _who(khatm: Khatm, viewer: User | None, limit: int) -> list[KhatmPerson]:
        users = await khatm_entry_repository.by_user(khatm.id, limit)
        guests = await khatm_entry_repository.guests(khatm.id, limit)
        people = await user_repository.get_many({u for u, _, _ in users})
        vid = viewer.id if viewer else None
        rows = [KhatmPerson(entry_id=eid, name=board_user(people.get(u), vid).display_name, total=n,
                            is_me=u == vid) for u, n, eid in users]
        rows += [KhatmPerson(entry_id=g.id, name=g.name or HIDDEN_NAME, total=g.count, guest=True)
                 for g in guests]
        rows.sort(key=lambda r: -r.total)
        return rows[:limit]

    # ── Change ───────────────────────────────────────────────────────────

    async def update(self, user: User, code: str, data: KhatmUpdate) -> KhatmDetail:
        khatm = await self._own(user, code)
        patch = data.model_dump(exclude_unset=True)
        for key in ("title", "target", "ends_on", "guests", "closed"):
            if key in patch and patch[key] is None:
                raise ValidationAppError(f"{key} can't be empty")
        if "ends_on" in patch and patch["ends_on"] != khatm.ends_on:
            _check_end(patch["ends_on"])
        closed = patch.pop("closed", None)
        for key, value in patch.items():
            setattr(khatm, key, value)
        if closed is not None:
            khatm.closed_at = (khatm.closed_at or clock.now_utc()) if closed else None
        if "target" in patch:
            if khatm.total < khatm.target:
                khatm.completed_at = None
            elif khatm.completed_at is None:
                khatm.completed_at = clock.now_utc()
        khatm.updated_by = user.id
        await khatm_repository.save(khatm)
        return await self._detail(khatm, user)

    async def delete(self, user: User, code: str) -> None:
        await self.remove(await self._own(user, code))

    async def remove(self, khatm: Khatm) -> None:
        """Gone for everyone. App users keep their own logs; the names typed on
        the web page are erased."""
        khatm.deleted = True
        khatm.note = None
        await khatm_repository.save(khatm)
        await khatm_entry_repository.forget_guests([khatm.id])

    async def remove_entry(self, user: User, code: str, entry_id: uuid.UUID) -> KhatmDetail:
        """The owner may take anyone out, everyone else only themselves. An app
        user's entries go together; their own logs stay."""
        khatm = await self.load(code)
        entry = await khatm_entry_repository.get(entry_id)
        if entry is None or entry.khatm_id != khatm.id:
            raise NotFoundError("Entry not found", code="entry_not_found")
        if khatm.owner_id != user.id and entry.user_id != user.id:
            raise PermissionDeniedError("You can't remove this", code="not_owner")
        if entry.user_id is not None:
            gone = await khatm_entry_repository.drop(
                KhatmEntry.khatm_id == khatm.id, KhatmEntry.user_id == entry.user_id)
        else:
            gone = await khatm_entry_repository.drop(KhatmEntry.id == entry.id)
        if gone:
            await khatm_repository.add_total(khatm.id, -gone)
        return await self._detail(khatm, user)

    # ── Counting: from the app ───────────────────────────────────────────

    async def add_logs(self, user: User, logs: list[tuple[Submission, str]]) -> dict[uuid.UUID, str]:
        """Put just-saved logs into the khatms they were made for. Returns
        {submission id: "added" | "not_added"}: a khatm that is over, or for
        another recitation, never loses the person their own count."""
        by_code: dict[str, list[Submission]] = {}
        for log, code in logs:
            by_code.setdefault("".join(code.split()).upper(), []).append(log)
        out = {log.id: "not_added" for log, _ in logs}
        khatms = [k for k in [await khatm_repository.by_code(c) for c in by_code]
                  if k is not None and not k.deleted and k.closed_at is None]
        # Always in the same order, so two phones syncing can't wait for each other.
        for khatm in sorted(khatms, key=lambda k: k.id):
            fits = [log for log in by_code[khatm.code]
                    if log.recitation_id == khatm.recitation_id and self._in_time(khatm, log)]
            for log in fits:
                await khatm_entry_repository.create(KhatmEntry(
                    khatm_id=khatm.id, user_id=user.id, submission_id=log.id, count=log.count,
                    created_by=user.id))
                out[log.id] = "added"
            if fits:
                await self._add(khatm, sum(log.count for log in fits))
        return out

    @staticmethod
    def _in_time(khatm: Khatm, log: Submission) -> bool:
        """Recited by the last day. A phone that was offline gets a few days
        more to send it."""
        return (clock.local_today(log.recited_at) <= khatm.ends_on
                and clock.local_today() <= khatm.ends_on + timedelta(days=settings.KHATM_LATE_SYNC_DAYS))

    async def was_added(self, submission_id: uuid.UUID) -> bool:
        return await khatm_entry_repository.by_submission(submission_id) is not None

    async def undo_log(self, submission_id: uuid.UUID) -> None:
        entry = await khatm_entry_repository.by_submission(submission_id)
        if entry is None:
            return
        gone = await khatm_entry_repository.drop(KhatmEntry.id == entry.id)
        if gone:
            await khatm_repository.add_total(entry.khatm_id, -gone)

    async def _add(self, khatm: Khatm, count: int) -> None:
        total, complete = await khatm_repository.add_total(khatm.id, count)
        if not complete:
            return
        people = list(await khatm_entry_repository.user_ids(khatm.id))[:TELL_AT_MOST]
        await device_service.notify(
            {khatm.owner_id, *people}, "khatm.completed", khatm.title,
            f"The khatm is complete: {total:,} recited together. May Allah accept it.",
            {"khatm_code": khatm.code})

    # ── Counting: on the web page ────────────────────────────────────────

    async def page(self, code: str) -> KhatmDetail:
        """What the web page shows: names as strangers see them."""
        khatm = await self.load(code)
        if khatm.under_review:
            raise GoneError("This page is not available", code="khatm_hidden")
        return await self._detail(khatm, None, limit=30)

    async def add_guest(self, code: str, name: str, count: int, token: str, ip: str) -> int:
        """A name and a number from the web page. ``token`` comes with the form,
        so sending the same form twice counts once."""
        khatm = await self.load(code)
        if khatm.under_review:
            raise GoneError("This page is not available", code="khatm_hidden")
        if state_of(khatm) != "open":
            raise ConflictError("This khatm has ended", code="khatm_ended")
        if not khatm.guests:
            raise PermissionDeniedError("Counts are added in the app", code="app_only")
        try:
            name = one_line(name)
        except ValueError:
            name = ""
        if not 2 <= len(name) <= 40 or not any(c.isalpha() for c in name) or looks_like_an_advert(name):
            raise ValidationAppError("Write your name", code="bad_name")
        if not 1 <= count <= settings.SUBMISSION_MAX_COUNT:
            raise ValidationAppError("Write how many you recited", code="bad_count")
        if not _TOKEN.match(token):
            raise ValidationAppError("Open the page again", code="bad_form")
        first = await khatm_entry_repository.first(
            KhatmEntry.khatm_id == khatm.id, KhatmEntry.client_uuid == token)
        if first is not None and (first.name, first.count) == (name, count):
            return count                                   # the same form again
        if (await cache.hit(f"khatm-guest:{khatm.id}:{ip}", 3600) > settings.KHATM_GUEST_PER_HOUR
                or await khatm_entry_repository.guests_since(khatm.id, clock.start_of_today())
                >= settings.KHATM_GUEST_PER_DAY):
            raise TooManyError("Too many counts were added. Try again in an hour.")
        entry = KhatmEntry(khatm_id=khatm.id, name=name, count=count,
                           client_uuid=token if first is None else None)   # "Back", then another count
        if await khatm_entry_repository.create_unique(entry) is None:
            return count                                   # both taps arrived at once
        await self._add(khatm, count)
        return count

    # ── Account deletion ─────────────────────────────────────────────────

    async def forget_user(self, user: User) -> None:
        """Their khatms go, with every name in them. What they recited in other
        people's khatms stays in the total, without a name."""
        ids = await khatm_repository.erase_owned(user.id)
        await khatm_entry_repository.forget_guests(ids)


khatm_service = KhatmService()

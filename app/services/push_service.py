"""Firebase Cloud Messaging.

* ``community`` topic: apps up to 3.0.4 subscribe to it and get everything.
* ``community_activity`` / ``community_system``: from 3.0.5 the app follows
  these instead, each by its own switch in Settings. So every community push
  goes to ``community`` and to one of these; no phone follows both.
* ``group_{id}`` topics: the server subscribes a user's registered device
  tokens when they join a group and unsubscribes them when they leave, are
  removed or banned (POST /users/me/devices registers a token).
* Direct pushes to one user's tokens (join requests, decisions).

``notification`` messages, so the system tray shows them with the app closed.
Without Firebase credentials (local / tests) nothing is sent; each call is
recorded in ``outbox`` instead so tests can see what would have gone out.

Calls made inside a database transaction are sent after it commits, on
threads of their own: the request never waits for Google, and nothing is sent
for a change that was rolled back.
"""
from __future__ import annotations

from collections import deque
from collections.abc import Callable
from concurrent.futures import ThreadPoolExecutor

from loguru import logger

from app.config.settings import settings
from app.database.postgres import after_commit, session_or_none

COMMUNITY_TOPIC = "community"
ACTIVITY_TOPIC = "community_activity"      # "Ali completed Darood x100"
SYSTEM_TOPIC = "community_system"          # quotes, closed weeks

# What would have been sent when Firebase isn't configured: dicts with
# kind = "topic" | "tokens" | "subscribe" | "unsubscribe".
outbox: deque[dict] = deque(maxlen=500)


def group_topic(group_id) -> str:
    return f"group_{group_id}"


def _enabled() -> bool:
    return bool(settings.FIREBASE_CREDENTIALS_FILE)


def _message(title: str, body: str, data: dict | None, **target):  # pragma: no cover - needs Firebase
    from firebase_admin import messaging
    return messaging.Message(
        notification=messaging.Notification(title=title, body=body),
        data={k: str(v) for k, v in (data or {}).items()},
        android=messaging.AndroidConfig(
            priority="high",
            notification=messaging.AndroidNotification(channel_id="noor_default", default_sound=True),
        ),
        **target,
    )


def _send_topic_sync(topic: str, title: str, body: str, data: dict | None) -> None:
    if not _enabled():
        outbox.append({"kind": "topic", "topic": topic, "title": title, "body": body, "data": data or {}})
        logger.debug("FCM skipped (no credentials): {} → {}", topic, title)
        return
    try:  # pragma: no cover
        from firebase_admin import messaging
        messaging.send(_message(title, body, data, topic=topic))
        logger.info("FCM sent to topic '{}': {}", topic, title)
    except Exception as exc:  # pragma: no cover
        logger.error("FCM send to {} failed: {}", topic, exc)


def _send_tokens_sync(tokens: list[str], title: str, body: str, data: dict | None) -> None:
    if not tokens:
        return
    if not _enabled():
        outbox.append({"kind": "tokens", "tokens": list(tokens), "title": title, "body": body,
                       "data": data or {}})
        return
    try:  # pragma: no cover
        from firebase_admin import messaging
        # FCM takes at most 500 tokens per message.
        for i in range(0, len(tokens), 500):
            messaging.send_each_for_multicast(messaging.MulticastMessage(
                tokens=list(tokens[i:i + 500]),
                notification=messaging.Notification(title=title, body=body),
                data={k: str(v) for k, v in (data or {}).items()},
                android=messaging.AndroidConfig(priority="high", notification=messaging.AndroidNotification(
                    channel_id="noor_default", default_sound=True)),
            ))
    except Exception as exc:  # pragma: no cover
        logger.error("FCM direct send failed: {}", exc)


# A phone that uninstalled the app, or signed out and threw its token away.
_GONE = {"UNREGISTERED", "NOT_FOUND"}
_NO_ROLE = {"PERMISSION_DENIED", "UNAUTHENTICATED"}


def topic_problem(reasons: list[str]) -> str | None:
    """What went wrong for some phones, in words that say how to fix it; None
    when only phones that no longer exist failed."""
    left = [r for r in reasons if r not in _GONE]
    if not left:
        return None
    words = f"{', '.join(sorted(set(left)))} for {len(left)} phone(s)"
    if _NO_ROLE & set(left):
        words += (". In Google Cloud > IAM give the service account of firebase.json the role "
                  "'Firebase Cloud Messaging API Admin'")
    return words


def _short(exc: Exception) -> str:
    """One line: Google sometimes answers with a whole web page."""
    return " ".join(str(exc).split("<", 1)[0].split())[:300]


def topic_sync(subscribe: bool, tokens: list[str], topic: str) -> bool:
    """Blocking. False when it didn't work (the log says why)."""
    if not tokens:
        return True
    what = "subscribe" if subscribe else "unsubscribe"
    if not _enabled():
        outbox.append({"kind": what, "topic": topic, "tokens": list(tokens)})
        return True
    try:  # pragma: no cover
        from firebase_admin import messaging
        fn = messaging.subscribe_to_topic if subscribe else messaging.unsubscribe_from_topic
        reasons: list[str] = []
        # At most 1000 tokens per call. It doesn't raise when a phone is
        # refused (or all of them): that is only in the answer.
        for i in range(0, len(tokens), 1000):
            reasons += [str(e.reason) for e in fn(tokens[i:i + 1000], topic).errors]
        problem = topic_problem(reasons)
        if problem:
            logger.error("FCM topic {} {} failed: {}", what, topic, problem)
        return problem is None
    except Exception as exc:  # pragma: no cover
        logger.error("FCM topic {} {} failed: {}", what, topic, _short(exc))
        return False


# ── async API ───────────────────────────────────────────────────────────────

_pool = ThreadPoolExecutor(max_workers=4, thread_name_prefix="fcm")
_QUEUED = "fcm_calls"


def _run_all(calls: list[tuple[Callable[..., object], tuple]]) -> None:
    for fn, args in calls:
        try:
            fn(*args)
        except Exception:  # noqa: BLE001 - one bad call mustn't lose the rest
            logger.exception("FCM call failed")


async def _dispatch(fn: Callable[..., object], *args) -> None:
    """Queue one blocking FCM call; one request's calls keep their order."""
    if not _enabled():
        fn(*args)                       # only records it in ``outbox``
        return
    session = session_or_none()
    if session is None:
        _pool.submit(_run_all, [(fn, args)])
        return
    calls = session.info.get(_QUEUED)
    if calls is None:
        calls = session.info[_QUEUED] = []

        async def start() -> None:
            session.info.pop(_QUEUED, None)
            _pool.submit(_run_all, calls)

        await after_commit(start)
    calls.append((fn, args))


async def send_to_community(title: str, body: str, data: dict | None = None, *,
                            kind: str = SYSTEM_TOPIC) -> None:
    """Broadcast to everyone who wants this ``kind`` (ACTIVITY_TOPIC or SYSTEM_TOPIC)."""
    for topic in (COMMUNITY_TOPIC, kind):
        await _dispatch(_send_topic_sync, topic, title, body, data)


async def send_to_topic(topic: str, title: str, body: str, data: dict | None = None) -> None:
    await _dispatch(_send_topic_sync, topic, title, body, data)


async def send_to_tokens(tokens: list[str], title: str, body: str, data: dict | None = None) -> None:
    await _dispatch(_send_tokens_sync, tokens, title, body, data)


async def subscribe(tokens: list[str], topic: str) -> None:
    await _dispatch(topic_sync, True, tokens, topic)


async def unsubscribe(tokens: list[str], topic: str) -> None:
    await _dispatch(topic_sync, False, tokens, topic)

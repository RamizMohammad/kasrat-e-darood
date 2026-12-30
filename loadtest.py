"""How many people can one server carry? Run it against a LOCAL or STAGING copy.

1. Start a copy with its own empty database and the limits lifted, e.g.
     DATABASE_URL=postgresql://…/kasrat_load APP_ENV=development DEBUG=false \\
     FIREBASE_CREDENTIALS_FILE= SMTP_USER= SCHEDULER_ENABLED=false \\
     RATE_LIMIT_PER_MINUTE=1000000 RATE_LIMIT_AUTH_PER_MINUTE=1000000 \\
     RATE_LIMIT_OVERALL_PER_MINUTE=1000000 \\
     uvicorn app.main:app --port 8010 --no-access-log
   and give it recitations:  python -m scripts_seed   (same DATABASE_URL)
2. python loadtest.py --url http://localhost:8010 --users 50 --seconds 60

Each user opens Home, logs a few times (now and then a day of counts at once,
like a phone that was offline), looks at the ranks and at a shared khatm, with
a short pause between, like a person. It makes accounts and logs, so it refuses the
production host.
"""
from __future__ import annotations

import argparse
import asyncio
import random
import sys
import time
import uuid
from collections import Counter, defaultdict
from datetime import date, datetime, timedelta, timezone
from urllib.parse import urlsplit

import httpx

PRODUCTION = "mohammadramiz.in"
API = "/api/v1"


class Stats:
    def __init__(self) -> None:
        self.ms: dict[str, list[float]] = defaultdict(list)
        self.bad: Counter = Counter()

    async def call(self, c: httpx.AsyncClient, name: str, method: str, path: str, *, api: bool = True, **kw):
        start = time.perf_counter()
        try:
            r = await c.request(method, (API if api else "") + path, **kw)
        except httpx.HTTPError as e:
            self.bad[f"{name}: {type(e).__name__}"] += 1
            return None
        self.ms[name].append((time.perf_counter() - start) * 1000)
        if r.status_code >= 400:
            self.bad[f"{name}: HTTP {r.status_code}"] += 1
            return None
        return r


async def person(c: httpx.AsyncClient, stats: Stats, until: float, logged: list[int]) -> None:
    r = await stats.call(c, "register", "POST", "/auth/register", json={
        "email": f"load-{uuid.uuid4().hex}@example.com", "password": uuid.uuid4().hex,
        "display_name": "Load Test"})
    if r is None:
        return
    h = {"Authorization": f"Bearer {r.json()['access_token']}"}
    r = await stats.call(c, "library", "GET", "/recitations", headers=h)
    recs = [x["id"] for x in r.json()] if r is not None else []
    if not recs:
        stats.bad["no recitations: run scripts_seed first"] += 1
        return
    r = await stats.call(c, "khatm", "POST", "/khatms", headers=h, json={
        "title": "Load test", "recitation_id": recs[0], "target": 1_000_000,
        "ends_on": (date.today() + timedelta(days=1)).isoformat()})
    code = r.json()["code"] if r is not None else None
    while time.monotonic() < until:
        await stats.call(c, "home", "GET", "/dashboard", headers=h)
        for _ in range(3):
            n = random.choice((1, 33, 100))
            r = await stats.call(c, "log", "POST", "/submissions/bulk", headers=h, json={
                "items": [{"recitation_id": random.choice(recs), "count": n, "client_uuid": str(uuid.uuid4())}]})
            if r is not None:
                logged.append(n)
            await asyncio.sleep(random.uniform(0.2, 1.0))
        if random.random() < 0.2:
            items = [{"recitation_id": random.choice(recs), "count": random.choice((1, 33, 100)),
                      "client_uuid": str(uuid.uuid4()), "recited_at": datetime.now(timezone.utc).isoformat()}
                     for _ in range(20)]
            if await stats.call(c, "offline", "POST", "/submissions/bulk", headers=h, json={"items": items}) is not None:
                logged.extend(i["count"] for i in items)
        if code:
            await stats.call(c, "web page", "GET", f"/k/{code}", api=False)
        await stats.call(c, "ranks", "GET", "/leaderboards/global?scope=week&limit=100", headers=h)
        await stats.call(c, "me", "GET", "/statistics/me", headers=h)
        await asyncio.sleep(random.uniform(0.5, 2.0))


async def total(c: httpx.AsyncClient) -> int:
    r = await c.post(f"{API}/auth/register", json={
        "email": f"load-{uuid.uuid4().hex}@example.com", "password": uuid.uuid4().hex, "display_name": "Counter"})
    r.raise_for_status()
    h = {"Authorization": f"Bearer {r.json()['access_token']}"}
    r = await c.get(f"{API}/dashboard", headers=h)
    r.raise_for_status()
    return r.json()["group_total"]


async def main() -> int:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--url", default="http://localhost:8010")
    p.add_argument("--users", type=int, default=50)
    p.add_argument("--seconds", type=int, default=60)
    a = p.parse_args()
    host = (urlsplit(a.url).hostname or "").rstrip(".").lower()
    if not host or host == PRODUCTION or host.endswith("." + PRODUCTION):
        print(f"refusing to load-test {host or a.url}: use a local or staging copy", file=sys.stderr)
        return 2

    stats, logged = Stats(), []
    limits = httpx.Limits(max_connections=a.users, max_keepalive_connections=a.users)
    async with httpx.AsyncClient(base_url=a.url, timeout=30, limits=limits) as c:
        before = await total(c)
        start = time.monotonic()
        await asyncio.gather(*(person(c, stats, start + a.seconds, logged) for _ in range(a.users)))
        took = time.monotonic() - start
        await asyncio.sleep(1)
        after = await total(c)

    calls = sum(len(v) for v in stats.ms.values())
    print(f"\n{a.users} users, {took:.0f} s, {calls} requests, {calls / took:.0f}/s\n")
    print(f"{'':10}{'calls':>7}{'median':>9}{'p95':>9}{'slowest':>9}   (ms)")
    for name, v in stats.ms.items():
        v.sort()
        print(f"{name:10}{len(v):>7}{v[len(v) // 2]:>9.0f}{v[min(len(v) - 1, int(len(v) * .95))]:>9.0f}{v[-1]:>9.0f}")
    for what, n in stats.bad.most_common():
        print(f"FAILED {n:>5}  {what}")
    lost = sum(logged) - (after - before)
    print("every log was counted" if lost == 0 else f"COUNTS DIFFER by {lost} (timeouts can explain a few)")
    return 1 if stats.bad or lost else 0


if __name__ == "__main__":
    sys.exit(asyncio.run(main()))

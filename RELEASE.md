# Releasing Kasrat-e-Darood

Server first, app second: old apps work with the new server, but the new app
needs the new server.

## Server

**Before**
- [ ] `TEST_DATABASE_URL=postgresql://…/kasrat_test pytest` passes (that database is wiped).
- [ ] `./ops/backup.sh` just ran, and `./ops/restore_test.sh` restored it.
- [ ] `.env` on the server: `APP_ENV=production`, `DEBUG=false`,
      `FIREBASE_CREDENTIALS_FILE=conf/firebase.json`, no `ANDROID_CERT_SHA256` line.
- [ ] `conf/firebase.json` (or the path in `FIREBASE_KEY_PATH`) is on the server, is a **file** and
      not a folder, says `"type": "service_account"`, and is readable by the container (uid 10001).
      In Google Cloud > IAM its `client_email` has the role **Firebase Cloud Messaging API Admin**.

**Deploy**
```bash
docker tag kasrat-backend:latest kasrat-backend:previous    # the way back
git pull
docker compose up -d --build
docker compose logs -f --tail=50 api                        # "Firebase Admin initialized", "Noor API is up"
```
nginx, when `conf/kasrat-darood.conf` changed: copy it, `nginx -t`, reload.

**After**
- [ ] `/health` → ok. `/metrics` and `/health/ready` → 404.
- [ ] `/.well-known/assetlinks.json` lists four fingerprints.
- [ ] On a phone: sign in, log once, undo it. A push arrives.
- [ ] Start a khatm in the app, open its `/k/…` link in a browser on another phone, add a
      count there, see it in the app, take it out again.
- [ ] `/rules`, `/privacy` and `/delete-account` open in a browser, and what they say is true.
- [ ] If the log ever said "FCM topic … failed", once it is fixed:
      `docker exec kasrat-api python -m scripts_sync_topics` (says "0 failed").
- [ ] First release with `erase_account_data` only:
      `docker exec kasrat-api python -m scripts_cleanup_deleted`

**Go back** (3.0.5 has no database migration, so the old image fits the data)
```bash
docker tag kasrat-backend:previous kasrat-backend:latest
docker compose up -d --no-build
```
A release that has a migration needs its own way back, written before deploying.

App 3.2's server (migrations 0005 to 0009) only adds columns and tables, so the old
image still fits the data. But the old image doesn't know those migrations and stops
at start-up: put `DB_AUTO_MIGRATE=false` in `.env` before going back, and take it out
again with the next deploy forward.
Restoring a backup loses everything logged since: last resort only.

## App

- [ ] `versionCode` is higher than anything ever uploaded.
- [ ] `./gradlew testDebugUnitTest bundleRelease`; keep `mapping.txt` with the bundle.
- [ ] Internal testing, installed **from Play** (its signing key differs from yours):
      signed-out start, Google Sign-In, invite link, khatm link, group push, daily reminder,
      update over the previous version with items in the cart.
- [ ] Data safety form: it lists what the app really sends (email, name, counts, device token, location),
      and that a name and count in a shared khatm can be seen by everyone with its link.
- [ ] Play Console → App content: privacy policy `https://api.darood.mohammadramiz.in/privacy`, account
      deletion `https://api.darood.mohammadramiz.in/delete-account`. The content rating questionnaire
      says that people can write things others see (names, groups, khatms, notes).
- [ ] New screenshots: `playstore/screenshots` still shows the app before 3.2.
- [ ] Signed in on 3.1.1, then updated: the rules are asked once, and the numbers, favourites,
      reminders and unsent counts are all still there.
- [ ] Settings → Largest, with the phone's own font size at its largest too: go through every tab.
- [ ] Production at 20 %, then 50 %, then 100 %, a day or two apart.

**Stop the rollout** (Play Console → Production → Halt) if, in Android vitals,
user-perceived crashes pass 1.09 % or ANRs 0.47 % (Play's bad-behaviour
thresholds), or sign-in or logging fails for anyone. Play can't move people back
to an old version: fix it and ship a higher `versionCode`.

## Load and security, before a big release

- `python loadtest.py --url http://localhost:8010 --users 50 --seconds 60` on a local copy (see the
  top of the file): nothing FAILED, p95 of `home` and `log` under 500 ms, "every log was counted".
- `pytest tests/test_old_app.py`: phones still on 3.1.1 keep working with this server.
- `pip-audit -r requirements.txt`, and `git log -p -- .env*` shows no real secret.

## Always on

- Backup every night (`ops/backup.sh`), a copy off this server (`RCLONE_REMOTE`),
  and a restore test once a month.
- Uptime alert on `https://api.darood.mohammadramiz.in/health`, every minute.
- Alert when the backup's `PING_URL` goes quiet.
- Redis password: set `requirepass` on central-redis, then put
  `redis://:PASSWORD@central-redis:6379/0` in the `.env` of **every** service
  that uses it, and restart them together. While Redis is unreachable, sign-in
  answers 503 on purpose.
- Every month: `pip install pip-audit && pip-audit -r requirements.txt`.

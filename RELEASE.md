# Releasing Kasrat-e-Darood

Server first, app second: old apps work with the new server, but the new app
needs the new server.

## Server

**Before**
- [ ] `TEST_DATABASE_URL=postgresql://…/kasrat_test pytest` passes (that database is wiped).
- [ ] `./ops/backup.sh` just ran, and `./ops/restore_test.sh` restored it.
- [ ] `.env` on the server: `APP_ENV=production`, `DEBUG=false`,
      `FIREBASE_CREDENTIALS_FILE=conf/firebase.json`, no `ANDROID_CERT_SHA256` line.
- [ ] `conf/firebase.json` is on the server and readable by the container (uid 10001).

**Deploy**
```bash
docker tag kasrat-backend:latest kasrat-backend:previous    # the way back
git pull
docker compose up -d --build
docker compose logs -f --tail=50 api                        # "Noor API is up"
```
nginx, when `conf/kasrat-darood.conf` changed: copy it, `nginx -t`, reload.

**After**
- [ ] `/health` → ok. `/metrics` and `/health/ready` → 404.
- [ ] `/.well-known/assetlinks.json` lists four fingerprints.
- [ ] On a phone: sign in, log once, undo it. A push arrives.
- [ ] First release with `erase_account_data` only:
      `docker exec kasrat-api python -m scripts_cleanup_deleted`

**Go back** (3.0.5 has no database migration, so the old image fits the data)
```bash
docker tag kasrat-backend:previous kasrat-backend:latest
docker compose up -d --no-build
```
A release that has a migration needs its own way back, written before deploying.
Restoring a backup loses everything logged since: last resort only.

## App

- [ ] `versionCode` is higher than anything ever uploaded.
- [ ] `./gradlew testDebugUnitTest bundleRelease`; keep `mapping.txt` with the bundle.
- [ ] Internal testing, installed **from Play** (its signing key differs from yours):
      signed-out start, Google Sign-In, invite link, circle push, daily reminder,
      update over the previous version with items in the cart.
- [ ] Data safety form: it lists what the app really sends (email, name, counts, device token, location).
- [ ] Production at 20 %, then 50 %, then 100 %, a day or two apart.

**Stop the rollout** (Play Console → Production → Halt) if, in Android vitals,
user-perceived crashes pass 1.09 % or ANRs 0.47 % (Play's bad-behaviour
thresholds), or sign-in or logging fails for anyone. Play can't move people back
to an old version: fix it and ship a higher `versionCode`.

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

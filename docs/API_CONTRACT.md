# Noor — REST API Contract (v1)

Base URL: `/api/v1`  ·  Auth: `Authorization: Bearer <access_token>` (app JWT).
All list endpoints use cursor pagination: `?cursor=<id>&limit=20` →
`{ "items": [...], "next_cursor": "<id|null>" }`.
All responses are JSON. Errors: `{ "error": { "code": "...", "message": "..." } }`.

## Auth
| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/auth/firebase` | `{ id_token }` (Firebase ID token) | `{ access_token, refresh_token, user }` |
| POST | `/auth/refresh` | `{ refresh_token }` | `{ access_token, refresh_token }` |
| POST | `/auth/logout` | `{ refresh_token }` | `204` |
| GET  | `/auth/me` | — | `User` |

## Users
| GET | `/users/me` | — | `User` |
| PATCH | `/users/me` | `{ display_name?, photo_url?, preferences? }` | `User` |
| GET | `/users/{id}` | — | `User (public)` |
| GET | `/users/search?q=` | — | `[User]` |

`preferences` also carries `ramadan { target, sehri, sehri_before, iftar }`, `hijri_offset` (−2…2) and
`prayer_reminders` (0 Fajr … 4 Isha). They are `null` until a phone sets them; the phone works out all dates,
times and alarms itself (`data/PrefsSync`, `data/PrayerTimes`, `reminders/`).

## Groups
| POST | `/groups` | `{ name, description?, privacy }` | `Group` |
| GET | `/groups` | — (mine) | `[Group]` |
| GET | `/groups/{id}` | — | `Group` |
| PATCH | `/groups/{id}` | partial | `Group` |
| POST | `/groups/{id}/archive` | — | `Group` |
| POST | `/groups/join` | `{ invite_code }` | `Membership` |
| POST | `/groups/{id}/leave` | — | `204` |
| POST | `/groups/{id}/invite-code` | — | `{ invite_code }` |

## Members
| GET | `/groups/{id}/members` | — | `[Membership]` |
| POST | `/groups/{id}/members/{uid}/role` | `{ role }` | `Membership` |
| POST | `/groups/{id}/members/{uid}/ban` | — | `Membership` |
| POST | `/groups/{id}/members/{uid}/approve` | — | `Membership` |

## Categories & Recitations
| GET | `/categories` | — | `[Category]` |
| GET | `/recitations?group_id=&q=&category=` | — (the plain list also without signing in) | `[Recitation]` |
| GET | `/recitations/{id}` | — | `Recitation` |
| POST | `/recitations` | admin: full body | `Recitation` |
| PATCH | `/recitations/{id}` | admin | `Recitation` |

`Recitation` has its name as `english_name`, `hindi_name`, `urdu_name` (the last two can be null: show the English
one), and in the list its group as `category` (English; what the app filters by), `category_hindi`, `category_urdu`.
`hindi_name` is also next to every `urdu_name` in khatms, own submissions and statistics.

## Submissions  (core)
| POST | `/submissions` | `{ group_id, recitation_id, count, note?, client_uuid }` | `{ submission, totals }` |
| POST | `/submissions/bulk` | `{ group_id, items:[{recitation_id,count,client_uuid}] }` | `{ totals }` |
| POST | `/submissions/sync` | `{ items:[{client_uuid,recitation_id,count,recited_at}] }` (≤ 200, made offline or not) | `{ results:[{client_uuid,status:saved\|duplicate\|rejected,submission_id,code,message}], totals }` |
| GET | `/submissions?group_id=&week_id=&user_id=` | — | paginated `[Submission]` |
| DELETE | `/submissions/{id}` | (within undo window) | `{ totals }` |

`totals` = `{ user_week, user_lifetime, group_week, today }`.

## Weekly session
| GET | `/groups/{id}/week/current` | — | `WeeklySession` |
| GET | `/groups/{id}/week/history` | — | paginated `[WeeklySession]` |
| POST | `/groups/{id}/week/present` | admin → **Friday lock** | `{ locked_week, hall_of_fame, new_week }` |

## Dashboard (one optimized call)
| GET | `/dashboard?group_id=` | — | `DashboardResponse` |

```
DashboardResponse {
  current_week, user_total, today_total, weekly_total, monthly_total,
  lifetime_total, group_total, remaining_days, streak,
  goal { target, progress, percent },
  top_contributors: [ { user, total, rank } ],
  recent_activity: [ ActivityItem ],
  weekly_chart: [ { day, value } ]
}
```

## Leaderboard
| GET | `/leaderboards?group_id=&scope=weekly&around_me=false&limit=100` | — | `{ entries:[{user,total,rank,streak}], me:{rank,total} }` |

## Statistics
| GET | `/statistics/user?group_id=&range=weekly` | — | `UserStats` |
| GET | `/statistics/group/{id}?range=weekly` | — | `GroupStats` (most_read_surah, most_active_day/hour, heatmap, completion_rate, growth) |

## Activity feed
| GET | `/groups/{id}/feed` | — | paginated `[ActivityItem]` |
| POST | `/feed/{id}/react` | `{ emoji }` | `ActivityItem` |

## Notifications / Achievements / Goals / Reports / Announcements
| GET | `/notifications` · POST `/notifications/{id}/read` |
| GET | `/achievements?group_id=` · GET `/goals` · POST `/goals` |
| POST | `/reports` `{ type, range, format }` → `{ report_id }` · GET `/reports/{id}` |
| GET/POST | `/groups/{id}/announcements` |
| POST | `/devices/token` `{ fcm_token, platform }` |

## Health / Ops
`GET /health` · `GET /health/ready` · `GET /health/live` · `GET /metrics`.

## WebSocket
`WS /ws?group_id=` emits events:
`submission.created`, `leaderboard.updated`, `group.total.updated`,
`announcement.created`, `member.joined`, `week.locked`,
`notification`, `achievement.unlocked`.

## Shared khatm, Find groups, reports (app 3.2)

- `GET /groups/discover?q=&sort=active&cursor=&limit=`: public groups; headers `X-Next-Cursor`, `X-Hidden-Count`.
- `POST /khatms` {title, recitation_id, target, ends_on, guests, group_id?} → khatm with `who`.
  `GET /khatms/mine`, `GET /groups/{id}/khatms`, `GET|PATCH|DELETE /khatms/{code}`,
  `DELETE /khatms/{code}/entries/{entry_id}`. 404 `khatm_not_found`, 410 `khatm_deleted`.
- `POST /submissions/sync`: an item may carry `khatm_code`; its result then has `khatm`: `added` or
  `not_added` (the khatm is over). The count itself is saved either way.
- `https://(host)/k/{code}`: opens KhatmActivity (App Link), or the web page without the app.
- `POST /reports` {kind: group|khatm|user, target_id, reason: rude|misleading|spam|other, note?}, also hides it.
  `POST /hides` {kind, target_id}, `GET /hides?kind=user` → {ids}, `DELETE /hides?kind=group`.
  Reports alone never hide a person from others; a super admin decides.
- `PUT /users/me/details` {display_name, birth_date: YYYY-MM-DD, gender: male|female|unsaid, phone?}: "About you". 422 with code
  `too_young` (under 13) or `bad_birth_date`. These three are only on your own profile (`/users/me`, `/auth/me`, sign-in), with
  `needs_details`: true for a new account that has not answered.
- `POST /users/me/too-young`: under 13 and confirmed; deletes the account at once. Only while `needs_details` is true (else 403).
- `POST /users/me/rules` {version}: agreed to the rules. `rules_version` on the profile (0 = not yet).
  Raise `Rules.VERSION` in the app when `/rules` changes, and everyone is asked again.
- Pages outside the API: `/rules`, `/privacy`, `/delete-account` (`?lang=en|hi|ur`; privacy is English only).
- Super admins: `GET /admin/reports`, `POST /admin/reports/{kind}/{id}` {decision: keep|hide|remove}.
- Pushes: `khatm.started` (group topic), `khatm.completed` (personal), both with `khatm_code`.
- A group's colour is `h0`–`h4` in its avatar code (`grp1:h3`).

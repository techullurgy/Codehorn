# Contest Service

A contest has a start time, a duration and a set of problems (usually 4). All times are UTC.

**UI note (future UI work):** when a problem is opened from a contest it must be flagged as *contest* in the UI.
Every problem returned by the contest APIs carries `fromContest: true` and the `contestId` to flag it with.
Problems are hidden (`problems: []`, only `problemCount`) until the contest is live.

## Behaviour
1. **Queue a contest (admin)** – `POST /admin/contests`. Must start more than 15 min from now.
2. **Register** – `POST /contests/{id}/register` (optional body `{"displayName": "..."}`), `DELETE` to unregister.
3. **Registration closes 15 minutes before the start** (`contest.registration-cutoff-minutes`) – later calls get `409 REGISTRATION_CLOSED`.
4. **Contest page** – `GET /contests/{id}` and `/stats` return `registeredCount` and `attendingCount`
   (registered users with an open leaderboard stream = attending live).
5. **Live leaderboard** – `GET /contests/{id}/leaderboard` (snapshot) and
   `GET /contests/{id}/leaderboard/stream` (Server-Sent Events: `leaderboard` `{leaderboard, me}` and `stats`).
   The user comes from `X-User-Id` (set by the gateway from the token; for `EventSource`, which cannot send headers, the gateway accepts `?access_token=`). A user id in the URL is not trusted.

Status lifecycle: `REGISTRATION_OPEN → REGISTRATION_CLOSED → LIVE → ENDED` (or `CANCELLED` via `DELETE /admin/contests/{id}` before the start).
Admins can read a contest including its problems before it is live with `GET /admin/contests/{id}`.

## Scoring
Score = sum of points of solved problems. Ties: lower penalty first, where penalty = time of the last accepted
submission (seconds from start) + 300 s per wrong attempt on each solved problem. Equal score and penalty share a rank.

## Feeding the leaderboard
`POST /internal/contests/{id}/submissions` `{userId, problemSlug, accepted, submittedAt?}`, called by
`problem-submission-service` for every judged submission of kind CONTEST. Users who are not registered get `409`.

## Auth
There is none in this service: authentication and authorization live in **auth-service** (enforced at the gateway).
The service only reads the user id the gateway forwards in `X-User-Id`. Auth must therefore:
- let only admins reach the `/admin` prefix (e.g. `/contest/admin/contests`),
- never route the `/internal` prefix publicly (it is for other services only).

## Known limits
State is in memory (repository interface + in-memory implementation, like the other services) and
live streams are per instance, so run a single replica until a shared store/broker is added.
Problem slugs are not validated against problems-service yet.

# Contest Service

A contest has a start time, a duration and a set of problems (usually 4). All times are UTC.

**UI note (future UI work):** when a problem is opened from a contest it must be flagged as *contest* in the UI.
Every problem returned by the contest APIs carries `fromContest: true` and the `contestId` to flag it with.
Problems are hidden (`problems: []`, only `problemCount`) until the contest is live.

## Behaviour
1. **Queue a contest (admin)** – `POST /contests`. Must start more than 15 min from now.
2. **Register** – `POST /contests/{id}/register` (optional body `{"displayName": "..."}`), `DELETE` to unregister.
3. **Registration closes 15 minutes before the start** (`contest.registration-cutoff-minutes`) – later calls get `409 REGISTRATION_CLOSED`.
4. **Contest page** – `GET /contests/{id}` and `/stats` return `registeredCount` and `attendingCount`
   (registered users with an open leaderboard stream = attending live).
5. **Live leaderboard** – `GET /contests/{id}/leaderboard` (snapshot) and
   `GET /contests/{id}/leaderboard/stream` (Server-Sent Events: `leaderboard` `{leaderboard, me}` and `stats`).
   Browsers' `EventSource` cannot set headers, so pass `?userId=`.

Status lifecycle: `REGISTRATION_OPEN → REGISTRATION_CLOSED → LIVE → ENDED` (or `CANCELLED` via `DELETE /contests/{id}` before the start).

## Scoring
Score = sum of points of solved problems. Ties: lower penalty first, where penalty = time of the last accepted
submission (seconds from start) + 300 s per wrong attempt on each solved problem. Equal score and penalty share a rank.

## Feeding the leaderboard
`POST /contests/{id}/submissions` `{userId, problemSlug, accepted, submittedAt?}` with role `SERVICE` or `ADMIN`.
`problem-submission-service` should call this for every judged submission made from a contest (not wired yet).

## Identity (assumption until auth-service exists)
`X-User-Id` and `X-User-Role` (`USER` | `ADMIN` | `SERVICE`) headers, to be set by the gateway/auth.

## Known limits
State is in memory (repository interface + in-memory implementation, like the other services) and
live streams are per instance, so run a single replica until a shared store/broker is added.
Problem slugs are not validated against problems-service yet.

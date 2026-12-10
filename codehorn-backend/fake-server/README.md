# fake-server

A single Spring Boot process that answers the same API as the Codehorn gateway (`/api/...`), keeps everything in memory
and never runs any code. Point a client at it (`GATEWAY_API_URL=http://localhost:8080`) to develop or test without the
stack of services, a database or Docker.

    gradle :fake-server:bootRun          # port 8080, or FAKE_SERVER_PORT
    curl -XPOST localhost:8080/__fake/reset

Seeded: the 5 problems of the real problems-service, `admin@codehorn.dev / admin12345` (ADMIN) and
`demo@codehorn.dev / demo12345` (USER). Anyone can register more.

## What it copies from the real system

| Area | Routes |
|---|---|
| Auth | `POST /api/auth/register` (201), `/login`, `GET /api/auth/me` |
| Problems | `GET /api/problems?difficulty&category&search`, `/{slug}`; admin: `POST`, `PUT /{slug}`, `DELETE /{slug}`, `/{slug}/testcases|templates|solutions` |
| Run | `POST /api/run` (sample testcases, or custom ones: one JSON value per line, blocks split by `---`) |
| Submit | `POST /api/submit` (waits for the verdict), `POST /api/submissions` (202, async), `GET /api/submissions[/{id}]` |
| Users | `GET /api/users/{id}`, `/dashboard`, `/submissions`, `/solved`, `PUT /{id}/profile` |
| Daily challenge | `GET /api/daily-challenge/today`, `/calendar?month=`, `/me/stats`, `/{date}`; admin `PUT/GET/DELETE /api/admin/daily-challenge/{date}` |
| Contests | `GET /api/contests[?status]`, `/{id}`, `/{id}/stats`, `POST/DELETE /{id}/register`, `/{id}/leaderboard`, `/{id}/leaderboard/stream` (SSE); admin `POST/GET/DELETE /api/admin/contests[/{id}]` |

Like the gateway: client `X-User-Id` is ignored; paths with an `internal` segment are 404; a bad token is 401
`INVALID_TOKEN`; admin routes answer 401 `UNAUTHENTICATED` (anonymous) or 403 `FORBIDDEN` (not an admin). Errors are
`{code,message}` at the edge and `{code,message,error,details,id?}` from the services.

## Choosing the outcome of a run or submission

The judge reads the code. Put a directive in a comment:

| Directive | Effect |
|---|---|
| `fake:verdict=WRONG_ANSWER` / `COMPILE_ERROR` / `RUNTIME_ERROR` / `TIME_LIMIT_EXCEEDED` / `MEMORY_LIMIT_EXCEEDED` / `INTERNAL_ERROR` / `ACCEPTED` | that verdict (INTERNAL_ERROR: `/api/submit` answers 502 `JUDGING_FAILED`) |
| `fake:fail-at=N` | the Nth testcase is the one that fails |
| `fake:delay=ms` | longer QUEUED time for the submission |
| `fake:report=FAILED` / `REJECTED` | report state of a contest or daily submission |

Without a directive: the untouched starter code (or tiny code) is Wrong Answer, `while(true)` / `while True` /
`for(;;)` is Time Limit Exceeded, unbalanced brackets are a Compilation Error, anything else is Accepted. C has no
driver (run: 422 `LANGUAGE_NOT_SUPPORTED`, submit: 502 `JUDGING_FAILED`).

Submission kind (decided in one place): `contestId` live and registered → `CONTEST`, ended → `PAST_CONTEST`, not
started 409 `CONTEST_NOT_LIVE`, cancelled 409 `CONTEST_CANCELLED`, unregistered 403 `NOT_REGISTERED`; today's daily
problem while logged in → `DAILY_CHALLENGE`; otherwise `NORMAL`. Points: 10/20/30 for a first solve (Easy/Medium/Hard),
10 for a daily challenge.

## Control API (`/__fake`, not part of the real contract)

| Call | Does |
|---|---|
| `POST /reset` | back to the seed (also clock, settings, faults) |
| `GET /state` | clock, settings, faults, accounts, contests |
| `PUT /settings` | `judgeLatencyMillis`, `syncWaitMillis` (above it `/api/submit` is 504 `STILL_JUDGING`), `queuedMillis`, `judgingMillis`, `supportedLanguages`, `maxCodeLength`, `forceVerdict` |
| `POST /clock` | `{"now": "...", "freeze": true}` or `{"advanceSeconds": 3600}`: moves daily challenges, contests, token expiry, async judging |
| `POST /faults`, `GET /faults`, `DELETE /faults[/{id}]` | `{"path":"/api/problems/**","method":"GET","status":503,"body":"...","delayMillis":0,"remaining":1}` |
| `POST /tokens` | `{"userId":"demo-1","ttlSeconds":-1}`: a token for any user (negative lifetime: already expired) |
| `POST /scenarios/{empty\|seeded}` | reset, then no problems at all, or the seed |

## Seed contests

`weekly-1` (registration open, starts in two days) and `warmup-1` (ended yesterday, leaderboard: ada, grace, linus), so a client has
something to show before anything is created. Contest rules are the real contest-service's: registration closes 15 minutes
before the start (`REGISTRATION_CLOSED`), a contest must start more than 15 minutes ahead (`START_TOO_SOON`), a started one cannot
be cancelled (`CONTEST_STARTED`), the leaderboard ranks by score then penalty (last solve time plus 5 minutes per wrong attempt), and
`/leaderboard/stream` sends `leaderboard` (`{leaderboard, me}`) and `stats` events.

## Browser tests that need it

`codehorn-frontend/e2e/fake/*.spec.ts` run only when `FAKE_SERVER_URL` is set (CI job `frontend-on-fake-server`):

    FAKE_SERVER_URL=http://localhost:8080 GATEWAY_API_URL=http://localhost:8080 pnpm exec playwright test

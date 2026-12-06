# Problem Submission Service

Receives a code submission, **decides what it is for**, has it judged, and tells the one service that cares.
Scoring, streaks and leaderboards stay in contest-service and daily-challenge-service; this service only routes.

## The four kinds
| Kind | When | Result goes to |
|---|---|---|
| `CONTEST` | the UI sent a `contestId` and that contest is **live**; user is registered and the problem is in it | contest-service (`POST /internal/contests/{id}/submissions`) |
| `PAST_CONTEST` | the UI sent a `contestId` and that contest has **ended** (practice) | nobody, judged only |
| `DAILY_CHALLENGE` | no `contestId`, and the problem is **today's** daily challenge | daily-challenge-service (`POST /internal/submissions`), accepted solves only |
| `NORMAL` | everything else | nobody, judged only |

The facts come from the owning services (`GET /contests/{id}` and `GET /today`); this service only asks and decides.
A submission that is not allowed is refused up front with nothing judged: contest unknown `404`, contest not running
`409 CONTEST_NOT_LIVE`, not registered `409 NOT_REGISTERED`, problem not in the contest `400`.

What is reported for `CONTEST`: accepted, or a definite failure (wrong answer, runtime error, TLE, MLE) as a wrong attempt.
Compile errors and our own errors (`INTERNAL_ERROR`) are **not** held against the user. `submittedAt` (when the user
submitted, not when judging finished) is what gets reported, so slow judging never moves a solve past the contest end
or the midnight reset.

## API
- `POST /submissions` `{problemSlug, language, code, contestId?}` → `202` with the submission (`status: QUEUED`, `kind`).
- `GET /submissions/{id}` → poll until `status: JUDGED`; has `verdict`, `testcases`, and `report` (what the target service did).
- `GET /submissions?problemSlug=` → my submissions, newest first.

Reachable at `/`, `/submissions` and `/api/submissions` (the gateway strips the leading `/problem-submission`).
UI note: send `contestId` only when the problem was opened from a contest (the UI flags those problems as *contest*).

## Auth
There is none in this service: authentication and authorization live in **auth-service**. It only reads the user id the
gateway forwards in `X-User-Id`. Other people's submissions answer `404`.

## Judging
Judging goes through the `CodeJudge` port. `HttpCodeJudge` calls `POST /internal/executions/full` on code-execution-service:

    request : { executionId, problemId, language, userCode }
    response: { compilationError: string|null, testcases: [{ testcaseId, verdict, expected, actual, ... }] }

code-execution-service fetches the testcases, reference solution and driver from problems-service, builds one source file
around the user's code and runs it in the language's execution service. A problem/language without execution data
(e.g. C, or a problem without a driver) answers `422`, which ends the submission as `INTERNAL_ERROR`.
The unit tests use a scripted judge.

## Known limits
In-memory submission storage, like the other services. If contest-service/daily-challenge-service cannot be reached
when reporting, the report is `FAILED` after 3 attempts (verdict unaffected) and is not retried later.
If daily-challenge-service is down when classifying, the submission is treated as `NORMAL` rather than blocking everyone.

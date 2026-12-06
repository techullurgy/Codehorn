# Daily Challenge Service

LeetCode-style "problem of the day". A day is a **UTC calendar day**; it rolls over at 00:00 UTC.

**UI note (future UI work):** a problem opened from the daily challenge should be flagged as *daily challenge*.
`DailyChallengeDto.fromDailyChallenge` is always `true`; `date` is the day to show on the badge.

## Behaviour
- `GET /daily-challenge/today` – today's problem, `completed`, `secondsUntilReset`. If nobody scheduled one, a fallback
  problem is auto-assigned (and kept) so the day is never empty.
- `GET /daily-challenge/{yyyy-MM-dd}` – past days are viewable; **future days are hidden** (404) except for admins.
- `GET /daily-challenge/calendar?month=yyyy-MM` – the month with the caller's completion per day and
  `monthlyBadgeEarned` (every daily of a *finished* month completed).
- `GET /daily-challenge/me/stats` – `currentStreak`, `longestStreak`, `totalCompleted`, `totalPoints`, `completedToday`.
- Admin: `GET|PUT|DELETE /admin/{date}` (`PUT` takes `{problemSlug}`) curate upcoming days; `GET` also shows days that are not released yet.
  Past days and an already-released today are locked; a problem can be the daily challenge only once.

## Rules
- Only solving the challenge **on its own UTC day** counts (points + streak). Solving an older daily later does not.
  The day is decided by when the submission was *made* (`submittedAt`), so a solve at 23:59 judged at 00:00 still counts.
- Streak = consecutive UTC days completed on the day. It stays alive while today is unsolved and breaks when a day ends unsolved.
- Points per daily: `daily-challenge.points-per-challenge` (default 10, tunable — not an official LeetCode value).

## Feeding it
`POST /internal/submissions` `{userId, problemSlug, accepted, submittedAt?}`, called by `problem-submission-service`
for every accepted submission of kind DAILY_CHALLENGE.

## Auth
There is none in this service: authentication and authorization live in **auth-service** (enforced at the gateway).
The service only reads the user id the gateway forwards in `X-User-Id`. Auth must therefore:
- let only admins reach the `/admin` prefix (e.g. `/daily-challenge/admin/2030-01-01`),
- never route the `/internal` prefix publicly (it is for other services only).

## Known limits
In-memory storage (repository interface + in-memory implementation). The fallback pool
(`daily-challenge.fallback-pool`) defaults to the problems seeded in problems-service; slugs are not validated against it.

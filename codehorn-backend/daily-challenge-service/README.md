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
- Admin: `PUT /daily-challenge/{date}` `{problemSlug}` and `DELETE /daily-challenge/{date}` curate upcoming days.
  Past days and an already-released today are locked; a problem can be the daily challenge only once.

## Rules
- Only solving the challenge **on its own UTC day** counts (points + streak). Solving an older daily later does not.
  The day is decided by when the submission was *made* (`submittedAt`), so a solve at 23:59 judged at 00:00 still counts.
- Streak = consecutive UTC days completed on the day. It stays alive while today is unsolved and breaks when a day ends unsolved.
- Points per daily: `daily-challenge.points-per-challenge` (default 10, tunable — not an official LeetCode value).

## Feeding it
`POST /daily-challenge/submissions` `{userId, problemSlug, accepted, submittedAt?}` with role `SERVICE` or `ADMIN`.
`problem-submission-service` should call this for every judged submission (not wired yet).

## Identity (assumption until auth-service exists)
`X-User-Id` and `X-User-Role` (`USER` | `ADMIN` | `SERVICE`) headers, to be set by the gateway/auth.

## Known limits
In-memory storage (repository interface + in-memory implementation). The fallback pool
(`daily-challenge.fallback-pool`) defaults to the problems seeded in problems-service; slugs are not validated against it.

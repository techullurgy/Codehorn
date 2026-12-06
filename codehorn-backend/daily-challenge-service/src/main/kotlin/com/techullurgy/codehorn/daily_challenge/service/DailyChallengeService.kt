package com.techullurgy.codehorn.daily_challenge.service

import com.techullurgy.codehorn.daily_challenge.config.DailyChallengeProperties
import com.techullurgy.codehorn.daily_challenge.domain.model.AssignmentSource
import com.techullurgy.codehorn.daily_challenge.domain.model.Completion
import com.techullurgy.codehorn.daily_challenge.domain.model.DailyChallenge
import com.techullurgy.codehorn.daily_challenge.domain.repository.DailyChallengeRepository
import com.techullurgy.codehorn.daily_challenge.dto.*
import com.techullurgy.codehorn.daily_challenge.web.*
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * LeetCode-style "problem of the day":
 *  - one problem per UTC day, the day rolls over at 00:00 UTC
 *  - only solving it ON its day counts (streak + points); solving an old daily later does not
 *  - streak = consecutive UTC days completed on the day; it stays alive until today ends
 *  - a monthly badge for completing every daily of a finished month
 *  - future days are hidden from users; admins curate them ahead of time
 */
@Service
class DailyChallengeService(
    private val repository: DailyChallengeRepository,
    private val props: DailyChallengeProperties,
    private val clock: Clock
) {
    private fun today(): LocalDate = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)

    // ---- reads ------------------------------------------------------------------------------

    /** Today's challenge. If nobody scheduled one, a fallback problem is assigned (and kept). */
    fun today(caller: Caller): DailyChallengeDto = toDto(ensureAssigned(today()), caller)

    fun forDate(date: LocalDate, caller: Caller): DailyChallengeDto {
        val today = today()
        if (date.isAfter(today)) {
            // Future challenges are secret until their day.
            val scheduled = repository.findByDate(date)
            if (!caller.isAdmin || scheduled == null) throw notFound(date)
            return toDto(scheduled, caller)
        }
        val challenge = if (date == today) ensureAssigned(date) else repository.findByDate(date)
        return toDto(challenge ?: throw notFound(date), caller)
    }

    fun calendar(month: YearMonth, caller: Caller): CalendarDto {
        val today = today()
        val last = if (caller.isAdmin) month.atEndOfMonth() else minOf(month.atEndOfMonth(), today)
        val first = month.atDay(1)
        if (month.atDay(1).isAfter(today) && !caller.isAdmin) throw notFound(first)

        val challenges = if (last.isBefore(first)) emptyList() else repository.findBetween(first, last)
        val completed = caller.userId?.let { completedDates(it) }
        val days = challenges.map { CalendarDayDto(it.date, it.problemSlug, completed?.contains(it.date)) }
        val daysInMonth = month.lengthOfMonth()
        val monthCompleted = completed?.count { YearMonth.from(it) == month }
        val monthFinished = month.atEndOfMonth().isBefore(today)
        return CalendarDto(
            month = month.toString(),
            daysInMonth = daysInMonth,
            days = days,
            completedDays = monthCompleted,
            monthlyBadgeEarned = monthCompleted?.let { monthFinished && it == daysInMonth }
        )
    }

    fun stats(caller: Caller): DailyChallengeStatsDto = statsFor(caller.requireUser())

    // ---- admin ------------------------------------------------------------------------------

    /** Schedules (or replaces) the challenge of a day that has not been released yet. */
    fun schedule(caller: Caller, date: LocalDate, request: ScheduleRequest): DailyChallengeDto {
        caller.requireAdmin()
        val slug = request.problemSlug.trim()
        if (slug.isEmpty()) throw BadRequestException("INVALID_PROBLEM", "problemSlug must not be blank")
        ensureNotReleased(date)

        repository.dateOfProblem(slug)?.let { usedOn ->
            if (usedOn != date) {
                throw ConflictException("PROBLEM_ALREADY_USED", "$slug is already the daily challenge of $usedOn")
            }
        }
        return toDto(repository.save(DailyChallenge(date, slug, AssignmentSource.ADMIN, clock.instant())), caller)
    }

    fun unschedule(caller: Caller, date: LocalDate) {
        caller.requireAdmin()
        ensureNotReleased(date)
        if (!repository.delete(date)) throw notFound(date)
    }

    // ---- submissions ------------------------------------------------------------------------

    /** Entry point for the submission services: report a judged submission. */
    fun recordSubmission(caller: Caller, request: DailySubmissionRequest): DailySubmissionResponse {
        caller.requireServiceOrAdmin()
        val now = clock.instant()
        val at = request.submittedAt ?: now
        if (at.isAfter(now)) throw BadRequestException("INVALID_SUBMISSION_TIME", "submittedAt is in the future")
        if (request.userId.isBlank()) throw BadRequestException("INVALID_USER", "userId must not be blank")

        val day = LocalDate.ofInstant(at, ZoneOffset.UTC)
        // The day a submission was MADE decides what it counts for, even if it is judged after midnight.
        val challenge = if (day == today()) ensureAssigned(day) else repository.findByDate(day)
        if (challenge == null || challenge.problemSlug != request.problemSlug) {
            return DailySubmissionResponse(false, "NOT_DAILY_CHALLENGE", 0, null)
        }
        if (!request.accepted) return DailySubmissionResponse(false, "NOT_ACCEPTED", 0, null)

        val added = repository.addCompletion(
            Completion(request.userId, day, challenge.problemSlug, at, props.pointsPerChallenge)
        )
        val stats = statsFor(request.userId)
        return if (added) DailySubmissionResponse(true, "COMPLETED", props.pointsPerChallenge, stats)
        else DailySubmissionResponse(false, "ALREADY_COMPLETED", 0, stats)
    }

    // ---- internals --------------------------------------------------------------------------

    /** Picks a fallback problem for [date] when nobody scheduled one. Race-safe. */
    private fun ensureAssigned(date: LocalDate): DailyChallenge {
        repository.findByDate(date)?.let { return it }
        val pool = props.fallbackPool
        if (pool.isEmpty()) throw notFound(date)
        val start = Math.floorMod(date.toEpochDay(), pool.size.toLong()).toInt()
        // Prefer a problem that was never a daily challenge; reuse only once the pool is exhausted.
        val slug = (pool.indices).map { pool[(start + it) % pool.size] }
            .firstOrNull { repository.dateOfProblem(it) == null } ?: pool[start]
        return repository.saveIfAbsent(DailyChallenge(date, slug, AssignmentSource.AUTO, clock.instant()))
    }

    private fun ensureNotReleased(date: LocalDate) {
        val today = today()
        val released = date.isBefore(today) || (date == today && repository.findByDate(date) != null)
        if (released) {
            throw ConflictException("ALREADY_RELEASED", "The challenge of $date is already released and cannot be changed")
        }
    }

    private fun toDto(challenge: DailyChallenge, caller: Caller): DailyChallengeDto {
        val now = clock.instant()
        val completion = caller.userId?.let { repository.findCompletion(it, challenge.date) }
        val active = challenge.date == today()
        val reset = if (active) challenge.date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC) else null
        return DailyChallengeDto(
            date = challenge.date,
            problemSlug = challenge.problemSlug,
            completed = caller.userId?.let { completion != null },
            pointsAwarded = completion?.pointsAwarded,
            active = active,
            resetsAt = reset,
            secondsUntilReset = reset?.let { Duration.between(now, it).seconds },
            source = challenge.source.name
        )
    }

    private fun completedDates(userId: String): Set<LocalDate> = repository.completionsOf(userId).map { it.date }.toSet()

    private fun statsFor(userId: String): DailyChallengeStatsDto {
        val completions = repository.completionsOf(userId)
        val dates = completions.map { it.date }.toSet()
        val today = today()

        var longest = 0
        var run = 0
        var previous: LocalDate? = null
        for (d in dates.sorted()) {
            run = if (previous != null && previous.plusDays(1) == d) run + 1 else 1
            longest = maxOf(longest, run)
            previous = d
        }
        // Today not solved yet doesn't break the streak: it only breaks when the day ends unsolved.
        var cursor = if (today in dates) today else today.minusDays(1)
        var current = 0
        while (cursor in dates) { current++; cursor = cursor.minusDays(1) }

        return DailyChallengeStatsDto(
            currentStreak = current,
            longestStreak = longest,
            totalCompleted = completions.size,
            totalPoints = completions.sumOf { it.pointsAwarded },
            completedToday = today in dates
        )
    }

    private fun notFound(date: LocalDate) =
        NotFoundException("DAILY_CHALLENGE_NOT_FOUND", "No daily challenge for $date")
}

package com.techullurgy.codehorn.daily_challenge.dto

import java.time.Instant
import java.time.LocalDate

data class ScheduleRequest(val problemSlug: String)

/**
 * UI note: a problem opened from the daily challenge should be flagged as "daily challenge" in the UI.
 * `fromDailyChallenge` is always true here and `date` is the day to show on the badge.
 */
data class DailyChallengeDto(
    val date: LocalDate,
    val problemSlug: String,
    val fromDailyChallenge: Boolean = true,
    /** Null when the caller is anonymous. */
    val completed: Boolean?,
    val pointsAwarded: Int?,
    /** True only while the day is still running, i.e. solving it now keeps / extends the streak. */
    val active: Boolean,
    val resetsAt: Instant?,
    val secondsUntilReset: Long?,
    /** ADMIN (curated) or AUTO (fallback pick). */
    val source: String
)

data class CalendarDayDto(
    val date: LocalDate,
    val problemSlug: String,
    val completed: Boolean?
)

data class CalendarDto(
    val month: String,
    val daysInMonth: Int,
    val days: List<CalendarDayDto>,
    /** Days of this month the caller completed on the day itself. */
    val completedDays: Int?,
    /** Earned by completing every daily challenge of a finished month. */
    val monthlyBadgeEarned: Boolean?
)

data class DailyChallengeStatsDto(
    val currentStreak: Int,
    val longestStreak: Int,
    val totalCompleted: Int,
    val totalPoints: Int,
    val completedToday: Boolean
)

data class DailySubmissionRequest(
    val userId: String,
    val problemSlug: String,
    val accepted: Boolean,
    /** When the submission was made (not judged). Defaults to now. The UTC day of this instant decides the day it counts for. */
    val submittedAt: Instant? = null
)

data class DailySubmissionResponse(
    val counted: Boolean,
    /** COMPLETED | NOT_ACCEPTED | ALREADY_COMPLETED | NOT_DAILY_CHALLENGE */
    val result: String,
    val pointsAwarded: Int,
    val stats: DailyChallengeStatsDto?
)

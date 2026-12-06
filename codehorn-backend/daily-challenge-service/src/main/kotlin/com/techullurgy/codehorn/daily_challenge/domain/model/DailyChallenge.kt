package com.techullurgy.codehorn.daily_challenge.domain.model

import java.time.Instant
import java.time.LocalDate

enum class AssignmentSource { ADMIN, AUTO }

/** The problem of the day. A "day" is a UTC calendar day, like LeetCode's daily reset at 00:00 UTC. */
data class DailyChallenge(
    val date: LocalDate,
    val problemSlug: String,
    val source: AssignmentSource,
    val createdAt: Instant
)

/** A user solved the challenge of [date] on that same UTC day. */
data class Completion(
    val userId: String,
    val date: LocalDate,
    val problemSlug: String,
    val completedAt: Instant,
    val pointsAwarded: Int
)

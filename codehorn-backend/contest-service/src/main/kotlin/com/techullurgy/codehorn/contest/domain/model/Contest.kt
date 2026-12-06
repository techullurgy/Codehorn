package com.techullurgy.codehorn.contest.domain.model

import java.time.Duration
import java.time.Instant

enum class ContestStatus {
    /** Queued by an admin; users can still register. */
    REGISTRATION_OPEN,

    /** Registration cut-off has passed, contest has not started yet. */
    REGISTRATION_CLOSED,
    LIVE,
    ENDED,
    CANCELLED
}

/** A problem inside a contest. [problemSlug] refers to a problem in problems-service. */
data class ContestProblem(
    val problemSlug: String,
    val points: Int,
    val order: Int
)

data class Contest(
    val id: String,
    val title: String,
    val description: String,
    val startTime: Instant,
    val durationMinutes: Long,
    val registrationClosesAt: Instant,
    val problems: List<ContestProblem>,
    val createdBy: String,
    val createdAt: Instant,
    val cancelled: Boolean = false
) {
    val endTime: Instant get() = startTime.plus(Duration.ofMinutes(durationMinutes))

    fun statusAt(now: Instant): ContestStatus = when {
        cancelled -> ContestStatus.CANCELLED
        now.isBefore(registrationClosesAt) -> ContestStatus.REGISTRATION_OPEN
        now.isBefore(startTime) -> ContestStatus.REGISTRATION_CLOSED
        now.isBefore(endTime) -> ContestStatus.LIVE
        else -> ContestStatus.ENDED
    }
}

data class Registration(
    val contestId: String,
    val userId: String,
    val displayName: String,
    val registeredAt: Instant
)

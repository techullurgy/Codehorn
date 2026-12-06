package com.techullurgy.codehorn.contest.dto

import com.techullurgy.codehorn.contest.domain.model.ContestStatus
import java.time.Instant

data class ContestProblemInput(
    val problemSlug: String,
    val points: Int = 1,
    val order: Int? = null
)

data class CreateContestRequest(
    val title: String,
    val description: String = "",
    val startTime: Instant,
    val durationMinutes: Long,
    val problems: List<ContestProblemInput>
)

data class RegisterRequest(val displayName: String? = null)

/**
 * UI note: a problem opened from a contest must be flagged as "contest" in the UI.
 * Every problem returned here carries `fromContest = true` and the `contestId` to flag it with.
 */
data class ContestProblemDto(
    val problemSlug: String,
    val points: Int,
    val order: Int,
    val fromContest: Boolean = true,
    val contestId: String
)

data class ContestSummaryDto(
    val id: String,
    val title: String,
    val status: ContestStatus,
    val startTime: Instant,
    val endTime: Instant,
    val registrationClosesAt: Instant,
    val problemCount: Int,
    val registeredCount: Int,
    val attendingCount: Int
)

data class ContestDetailDto(
    val id: String,
    val title: String,
    val description: String,
    val status: ContestStatus,
    val startTime: Instant,
    val endTime: Instant,
    val durationMinutes: Long,
    val registrationClosesAt: Instant,
    val registrationOpen: Boolean,
    /** Null when the caller is anonymous. */
    val registered: Boolean?,
    val problemCount: Int,
    /** Hidden (empty) until the contest is live, except for admins. */
    val problems: List<ContestProblemDto>,
    val registeredCount: Int,
    val attendingCount: Int
)

data class ContestStatsDto(
    val contestId: String,
    val status: ContestStatus,
    val registeredCount: Int,
    /** Registered users currently connected to the live contest stream. */
    val attendingCount: Int,
    val startTime: Instant,
    val endTime: Instant,
    val serverTime: Instant
)

data class ProblemProgressDto(
    val solved: Boolean,
    val wrongAttempts: Int,
    val solvedAfterSeconds: Long?
)

data class LeaderboardEntryDto(
    val rank: Int,
    val userId: String,
    val displayName: String,
    val score: Int,
    val solvedCount: Int,
    val penaltySeconds: Long,
    val problems: Map<String, ProblemProgressDto>
)

data class LeaderboardDto(
    val contestId: String,
    val totalParticipants: Int,
    val updatedAt: Instant,
    val entries: List<LeaderboardEntryDto>
)

/** Payload of the `leaderboard` SSE event. `me` is the subscriber's own row, if they have one. */
data class LeaderboardEventDto(
    val leaderboard: LeaderboardDto,
    val me: LeaderboardEntryDto?
)

data class ContestSubmissionRequest(
    val userId: String,
    val problemSlug: String,
    val accepted: Boolean,
    /** When the submission was made (not judged). Defaults to now; must be inside the contest window. */
    val submittedAt: Instant? = null
)

data class ContestSubmissionResponse(
    val counted: Boolean,
    /** RECORDED | ALREADY_SOLVED */
    val result: String,
    val entry: LeaderboardEntryDto?
)

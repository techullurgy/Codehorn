package com.techullurgy.codehorn.contest.service

import com.techullurgy.codehorn.contest.config.ContestProperties
import com.techullurgy.codehorn.contest.domain.model.Contest
import com.techullurgy.codehorn.contest.domain.model.ContestStatus
import com.techullurgy.codehorn.contest.domain.repository.ContestRepository
import com.techullurgy.codehorn.contest.dto.*
import com.techullurgy.codehorn.contest.web.*
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Live contest leaderboard.
 *
 * Scoring (LeetCode style): score = sum of points of solved problems. Ties are broken by penalty:
 * time of the user's last accepted submission (seconds since start) plus
 * [ContestProperties.wrongAttemptPenaltySeconds] per wrong attempt on each solved problem.
 * Users with equal score and penalty share a rank (1, 2, 2, 4 ...).
 *
 * The board is updated incrementally on every submission and pushed to all stream subscribers.
 * State is held in memory (per instance).
 */
@Service
class LeaderboardService(
    private val repository: ContestRepository,
    private val hub: ContestStreamHub,
    private val contests: ContestService,
    private val props: ContestProperties,
    private val clock: Clock
) {
    private class Progress(var wrong: Int = 0, var solvedAt: Instant? = null)

    private class Board {
        val users = HashMap<String, MutableMap<String, Progress>>()
        @Volatile var ranked: List<LeaderboardEntryDto> = emptyList()
        @Volatile var updatedAt: Instant = Instant.EPOCH
    }

    private val boards = ConcurrentHashMap<String, Board>()

    /** Entry point for the submission services: report a judged submission for a contest problem. */
    fun recordSubmission(caller: Caller, contestId: String, request: ContestSubmissionRequest): ContestSubmissionResponse {
        caller.requireServiceOrAdmin()
        val contest = contests.require(contestId)
        val now = clock.instant()
        val at = request.submittedAt ?: now

        if (at.isAfter(now)) throw BadRequestException("INVALID_SUBMISSION_TIME", "submittedAt is in the future")
        if (contest.cancelled) throw ConflictException("CONTEST_CANCELLED", "This contest was cancelled")
        if (at.isBefore(contest.startTime) || !at.isBefore(contest.endTime)) {
            throw ConflictException("OUTSIDE_CONTEST_WINDOW", "Submission was not made while the contest was live")
        }
        if (contest.problems.none { it.problemSlug == request.problemSlug }) {
            throw BadRequestException("PROBLEM_NOT_IN_CONTEST", "${request.problemSlug} is not part of this contest")
        }
        val registration = repository.findRegistration(contestId, request.userId)
            ?: throw ForbiddenException("NOT_REGISTERED", "${request.userId} is not registered for this contest")

        val board = boards.computeIfAbsent(contestId) { Board() }
        synchronized(board) {
            val perProblem = board.users.getOrPut(request.userId) { LinkedHashMap() }
            val progress = perProblem.getOrPut(request.problemSlug) { Progress() }

            if (progress.solvedAt != null) {
                return ContestSubmissionResponse(false, "ALREADY_SOLVED", board.ranked.find { it.userId == request.userId })
            }
            if (request.accepted) progress.solvedAt = at else progress.wrong++

            board.ranked = rank(contest, board) { registration.takeIf { r -> r.userId == it }?.displayName }
            board.updatedAt = now
            // Enqueued while holding the lock so clients see updates in the order they happened.
            publishLeaderboard(contest, board)
            return ContestSubmissionResponse(true, "RECORDED", board.ranked.find { it.userId == request.userId })
        }
    }

    fun snapshot(contestId: String, limit: Int? = null, offset: Int = 0): LeaderboardDto {
        val contest = contests.require(contestId)
        return snapshot(contest, limit ?: props.leaderboardTopN, offset)
    }

    fun entryFor(contestId: String, userId: String): LeaderboardEntryDto? =
        boards[contestId]?.ranked?.find { it.userId == userId }

    /** Opens the live stream: leaderboard + stats now, then pushes on every change. */
    fun stream(contestId: String, userId: String?) =
        contests.require(contestId).let { contest ->
            hub.subscribe(contest.id, userId) { who ->
                listOf(leaderboardEvent(contest, who), StreamEvent("stats", contests.stats(contest)))
            }
        }

    /** Pushed periodically so clients see attending counts and status changes without polling. */
    fun pushStats(contestId: String) {
        val contest = repository.findById(contestId) ?: return
        hub.publish(contestId) { listOf(StreamEvent("stats", contests.stats(contest))) }
    }

    // ---- internals --------------------------------------------------------------------------

    private fun snapshot(contest: Contest, limit: Int, offset: Int): LeaderboardDto {
        val board = boards[contest.id]
        val all = board?.ranked ?: emptyList()
        return LeaderboardDto(
            contestId = contest.id,
            totalParticipants = all.size,
            updatedAt = board?.updatedAt ?: clock.instant(),
            entries = all.drop(offset.coerceAtLeast(0)).take(limit.coerceIn(1, 1000))
        )
    }

    private fun leaderboardEvent(contest: Contest, userId: String?) = StreamEvent(
        "leaderboard",
        LeaderboardEventDto(
            leaderboard = snapshot(contest, props.leaderboardTopN, 0),
            me = userId?.let { entryFor(contest.id, it) }
        )
    )

    private fun publishLeaderboard(contest: Contest, board: Board) {
        // Capture the board state now; the dispatcher runs later.
        val top = LeaderboardDto(
            contestId = contest.id,
            totalParticipants = board.ranked.size,
            updatedAt = board.updatedAt,
            entries = board.ranked.take(props.leaderboardTopN)
        )
        val ranked = board.ranked
        hub.publish(contest.id) { who ->
            listOf(
                StreamEvent("leaderboard", LeaderboardEventDto(top, who?.let { u -> ranked.find { it.userId == u } })),
                StreamEvent("stats", contests.stats(contest))
            )
        }
    }

    private fun rank(contest: Contest, board: Board, nameOf: (String) -> String?): List<LeaderboardEntryDto> {
        val points = contest.problems.associate { it.problemSlug to it.points }

        data class Row(val userId: String, val score: Int, val solved: Int, val penalty: Long, val dto: (Int) -> LeaderboardEntryDto)

        val rows = board.users.map { (userId, perProblem) ->
            val solvedEntries = perProblem.filterValues { it.solvedAt != null }
            val score = solvedEntries.keys.sumOf { points[it] ?: 0 }
            val lastSolve = solvedEntries.values.maxOfOrNull { Duration.between(contest.startTime, it.solvedAt!!).seconds } ?: 0L
            val penalty = if (solvedEntries.isEmpty()) 0L
            else lastSolve + solvedEntries.values.sumOf { it.wrong } * props.wrongAttemptPenaltySeconds
            val displayName = repository.findRegistration(contest.id, userId)?.displayName ?: nameOf(userId) ?: userId

            Row(userId, score, solvedEntries.size, penalty) { rank ->
                LeaderboardEntryDto(
                    rank = rank,
                    userId = userId,
                    displayName = displayName,
                    score = score,
                    solvedCount = solvedEntries.size,
                    penaltySeconds = penalty,
                    problems = contest.problems.associate { p ->
                        val pr = perProblem[p.problemSlug]
                        p.problemSlug to ProblemProgressDto(
                            solved = pr?.solvedAt != null,
                            wrongAttempts = pr?.wrong ?: 0,
                            solvedAfterSeconds = pr?.solvedAt?.let { Duration.between(contest.startTime, it).seconds }
                        )
                    }
                )
            }
        }

        // Users who solved something come first; among those: higher score, then lower penalty.
        val sorted = rows.sortedWith(
            compareByDescending<Row> { it.score }.thenBy { if (it.solved == 0) Long.MAX_VALUE else it.penalty }.thenBy { it.userId }
        )
        var lastKey: Pair<Int, Long>? = null
        var lastRank = 0
        return sorted.mapIndexed { index, row ->
            val key = row.score to row.penalty
            if (key != lastKey) { lastRank = index + 1; lastKey = key }
            row.dto(lastRank)
        }
    }
}

package com.techullurgy.codehorn.contest.service

import com.techullurgy.codehorn.contest.config.ContestProperties
import com.techullurgy.codehorn.contest.domain.model.Contest
import com.techullurgy.codehorn.contest.domain.model.ContestProblem
import com.techullurgy.codehorn.contest.domain.model.ContestStatus
import com.techullurgy.codehorn.contest.domain.model.Registration
import com.techullurgy.codehorn.contest.domain.repository.ContestRepository
import com.techullurgy.codehorn.contest.dto.*
import com.techullurgy.codehorn.contest.web.*
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

@Service
class ContestService(
    private val repository: ContestRepository,
    private val hub: ContestStreamHub,
    private val props: ContestProperties,
    private val clock: Clock
) {
    // ---- admin (reached through /admin/** only; authorization is auth-service's job) ---------

    /** Admin queues up a new contest. */
    fun create(caller: Caller, request: CreateContestRequest): ContestDetailDto {
        val adminId = caller.userId ?: "unknown"
        val now = clock.instant()

        if (request.title.isBlank()) bad("INVALID_TITLE", "Title must not be blank")
        if (request.durationMinutes <= 0) bad("INVALID_DURATION", "Duration must be positive")
        if (request.problems.size < props.minProblems || request.problems.size > props.maxProblems) {
            bad("INVALID_PROBLEM_COUNT", "A contest needs ${props.minProblems}-${props.maxProblems} problems (usually 4)")
        }
        if (request.problems.any { it.problemSlug.isBlank() }) bad("INVALID_PROBLEM", "Problem slug must not be blank")
        if (request.problems.any { it.points <= 0 }) bad("INVALID_POINTS", "Problem points must be positive")
        if (request.problems.map { it.problemSlug }.toSet().size != request.problems.size) {
            bad("DUPLICATE_PROBLEM", "A problem can only appear once in a contest")
        }

        val cutoff = Duration.ofMinutes(props.registrationCutoffMinutes)
        val registrationClosesAt = request.startTime.minus(cutoff)
        if (!registrationClosesAt.isAfter(now)) {
            bad(
                "START_TOO_SOON",
                "Contest must start more than ${props.registrationCutoffMinutes} minutes from now so users can register"
            )
        }

        val problems = request.problems.mapIndexed { index, p ->
            ContestProblem(p.problemSlug.trim(), p.points, p.order ?: (index + 1))
        }.sortedBy { it.order }

        val contest = repository.save(
            Contest(
                id = UUID.randomUUID().toString(),
                title = request.title.trim(),
                description = request.description,
                startTime = request.startTime,
                durationMinutes = request.durationMinutes,
                registrationClosesAt = registrationClosesAt,
                problems = problems,
                createdBy = adminId,
                createdAt = now
            )
        )
        return detail(contest, caller, forAdmin = true)
    }

    /** Cancels a contest that has not started yet. */
    fun cancel(caller: Caller, id: String): ContestDetailDto {
        val contest = require(id)
        val status = contest.statusAt(clock.instant())
        if (status == ContestStatus.CANCELLED) return detail(contest, caller, forAdmin = true)
        if (status == ContestStatus.LIVE || status == ContestStatus.ENDED) {
            throw ConflictException("CONTEST_STARTED", "A contest that has started cannot be cancelled")
        }
        return detail(repository.save(contest.copy(cancelled = true)), caller, forAdmin = true)
    }

    // ---- reads ------------------------------------------------------------------------------

    fun list(status: ContestStatus?): List<ContestSummaryDto> {
        val now = clock.instant()
        return repository.findAll()
            .filter { status == null || it.statusAt(now) == status }
            .sortedByDescending { it.startTime }
            .map { summary(it, now) }
    }

    fun get(id: String, caller: Caller): ContestDetailDto = detail(require(id), caller)

    /** Admin view: includes the problems before the contest is live. */
    fun getForAdmin(id: String, caller: Caller): ContestDetailDto = detail(require(id), caller, forAdmin = true)

    fun stats(id: String): ContestStatsDto = stats(require(id))

    fun stats(contest: Contest): ContestStatsDto {
        val now = clock.instant()
        return ContestStatsDto(
            contestId = contest.id,
            status = contest.statusAt(now),
            registeredCount = repository.registrationCount(contest.id),
            attendingCount = attendingCount(contest.id),
            startTime = contest.startTime,
            endTime = contest.endTime,
            serverTime = now
        )
    }

    // ---- registration -----------------------------------------------------------------------

    /** Registration closes [ContestProperties.registrationCutoffMinutes] before the start time. */
    fun register(caller: Caller, id: String, displayName: String?): ContestDetailDto {
        val userId = caller.requireUser()
        val contest = require(id)
        val now = clock.instant()
        ensureRegistrationOpen(contest, now)

        val added = repository.addRegistration(
            Registration(contest.id, userId, displayName?.trim()?.takeIf { it.isNotEmpty() } ?: userId, now)
        )
        if (!added) throw ConflictException("ALREADY_REGISTERED", "You are already registered for this contest")
        return detail(contest, caller)
    }

    fun unregister(caller: Caller, id: String): ContestDetailDto {
        val userId = caller.requireUser()
        val contest = require(id)
        ensureRegistrationOpen(contest, clock.instant())
        if (!repository.removeRegistration(contest.id, userId)) {
            throw NotFoundException("NOT_REGISTERED", "You are not registered for this contest")
        }
        return detail(contest, caller)
    }

    // ---- helpers ----------------------------------------------------------------------------

    fun require(id: String): Contest =
        repository.findById(id) ?: throw NotFoundException("CONTEST_NOT_FOUND", "Contest $id not found")

    fun attendingCount(contestId: String): Int {
        val connected = hub.connectedUserIds(contestId)
        if (connected.isEmpty()) return 0
        return connected.count { repository.findRegistration(contestId, it) != null }
    }

    private fun ensureRegistrationOpen(contest: Contest, now: Instant) {
        when (contest.statusAt(now)) {
            ContestStatus.REGISTRATION_OPEN -> Unit
            ContestStatus.CANCELLED -> throw ConflictException("CONTEST_CANCELLED", "This contest was cancelled")
            else -> throw ConflictException(
                "REGISTRATION_CLOSED",
                "Registration closed ${props.registrationCutoffMinutes} minutes before the contest start"
            )
        }
    }

    private fun summary(contest: Contest, now: Instant) = ContestSummaryDto(
        id = contest.id,
        title = contest.title,
        status = contest.statusAt(now),
        startTime = contest.startTime,
        endTime = contest.endTime,
        registrationClosesAt = contest.registrationClosesAt,
        problemCount = contest.problems.size,
        registeredCount = repository.registrationCount(contest.id),
        attendingCount = attendingCount(contest.id)
    )

    private fun detail(contest: Contest, caller: Caller, forAdmin: Boolean = false): ContestDetailDto {
        val now = clock.instant()
        val status = contest.statusAt(now)
        val problemsVisible = forAdmin || status == ContestStatus.LIVE || status == ContestStatus.ENDED
        return ContestDetailDto(
            id = contest.id,
            title = contest.title,
            description = contest.description,
            status = status,
            startTime = contest.startTime,
            endTime = contest.endTime,
            durationMinutes = contest.durationMinutes,
            registrationClosesAt = contest.registrationClosesAt,
            registrationOpen = status == ContestStatus.REGISTRATION_OPEN,
            registered = caller.userId?.let { repository.findRegistration(contest.id, it) != null },
            problemCount = contest.problems.size,
            problems = if (problemsVisible) {
                contest.problems.map { ContestProblemDto(it.problemSlug, it.points, it.order, contestId = contest.id) }
            } else emptyList(),
            registeredCount = repository.registrationCount(contest.id),
            attendingCount = attendingCount(contest.id)
        )
    }

    private fun bad(code: String, message: String): Nothing = throw BadRequestException(code, message)
}

package com.techullurgy.codehorn.fake

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.*
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

data class ContestProblemInput(val problemSlug: String = "", val points: Int = 0, val order: Int? = null)
data class CreateContestRequest(val title: String = "", val description: String = "", val startTime: Instant? = null, val durationMinutes: Int = 0, val problems: List<ContestProblemInput> = emptyList())
data class ContestRegisterRequest(val displayName: String? = null)
data class ContestProblemDto(val problemSlug: String, val points: Int, val order: Int)
data class ContestSummaryDto(val id: String, val title: String, val description: String, val startTime: Instant, val endTime: Instant, val durationMinutes: Int, val status: ContestStatus, val registeredCount: Int, val problemCount: Int, val registered: Boolean?)
data class ContestDetailDto(val id: String, val title: String, val description: String, val startTime: Instant, val endTime: Instant, val durationMinutes: Int, val status: ContestStatus, val registeredCount: Int, val registered: Boolean?, val problems: List<ContestProblemDto>)
data class ContestStatsDto(val registeredCount: Int, val participantCount: Int, val submissionCount: Int, val acceptedCount: Int)
data class ProblemProgressDto(val problemSlug: String, val solved: Boolean, val attempts: Int, val points: Int, val solvedAt: Instant?)
data class LeaderboardEntryDto(val rank: Int, val userId: String, val displayName: String, val score: Int, val penaltyMinutes: Long, val problems: List<ProblemProgressDto>)
data class LeaderboardDto(val contestId: String, val total: Int, val entries: List<LeaderboardEntryDto>)
data class LeaderboardEventDto(val contestId: String, val type: String, val leaderboard: LeaderboardDto)

class Contest(
    val id: String, val title: String, val description: String, val start: Instant, val duration: Int, val problems: List<ContestProblemDto>,
    var cancelled: Boolean = false
) {
    val end: Instant get() = start.plus(Duration.ofMinutes(duration.toLong()))
    val registered = ConcurrentHashMap<String, String>()
    class Attempt { var attempts = 0; var solvedAt: Instant? = null }
    val attempts = ConcurrentHashMap<String, ConcurrentHashMap<String, Attempt>>()
    var submissions = 0; var accepted = 0
}

@Component
class Contests(private val clock: FakeClock, private val problems: Problems) : Resettable {
    private val store = ConcurrentHashMap<String, Contest>()
    private val listeners = CopyOnWriteArrayList<Pair<String, SseEmitter>>()
    private val registrationCloses = Duration.ofMinutes(5)

    override fun reset() { store.clear(); listeners.clear() }

    private fun statusOf(c: Contest): ContestStatus {
        val now = clock.now()
        return when {
            c.cancelled -> ContestStatus.CANCELLED
            now >= c.end -> ContestStatus.ENDED
            now >= c.start -> ContestStatus.LIVE
            now >= c.start.minus(registrationCloses) -> ContestStatus.REGISTRATION_CLOSED
            else -> ContestStatus.REGISTRATION_OPEN
        }
    }

    private fun get(id: String) = store[id] ?: throw notFound("CONTEST_NOT_FOUND", "Contest $id not found")

    fun create(r: CreateContestRequest): ContestDetailDto {
        if (r.title.isBlank()) throw badRequest("INVALID_TITLE", "Title must not be blank")
        if (r.durationMinutes < 1 || r.durationMinutes > 24 * 60) throw badRequest("INVALID_DURATION", "Duration must be between 1 and 1440 minutes")
        if (r.startTime == null) throw badRequest("INVALID_REQUEST", "startTime is required")
        if (r.problems.isEmpty() || r.problems.size > 10) throw badRequest("INVALID_PROBLEM_COUNT", "A contest needs 1 to 10 problems")
        if (r.problems.any { it.points < 1 }) throw badRequest("INVALID_POINTS", "Points must be positive")
        if (r.problems.map { it.problemSlug }.toSet().size != r.problems.size) throw badRequest("DUPLICATE_PROBLEM", "A problem can appear once")
        val list = r.problems.mapIndexed { i, p ->
            val found = problems.find(p.problemSlug) ?: throw badRequest("INVALID_PROBLEM", "Problem '${p.problemSlug}' does not exist")
            ContestProblemDto(found.slug, p.points, p.order ?: (i + 1))
        }.sortedBy { it.order }
        val c = Contest(UUID.randomUUID().toString(), r.title, r.description, r.startTime, r.durationMinutes, list)
        store[c.id] = c
        return detail(c.id, null, admin = true)
    }

    fun cancel(id: String) { get(id).cancelled = true }

    fun summary(c: Contest, userId: String?) = ContestSummaryDto(c.id, c.title, c.description, c.start, c.end, c.duration, statusOf(c), c.registered.size, c.problems.size, userId?.let { c.registered.containsKey(it) })

    fun list(status: ContestStatus?, userId: String?) = store.values.filter { status == null || statusOf(it) == status }.sortedBy { it.start }.map { summary(it, userId) }

    fun detail(id: String, userId: String?, admin: Boolean = false): ContestDetailDto {
        val c = get(id); val st = statusOf(c)
        val visible = admin || st == ContestStatus.LIVE || st == ContestStatus.ENDED
        return ContestDetailDto(c.id, c.title, c.description, c.start, c.end, c.duration, st, c.registered.size, userId?.let { c.registered.containsKey(it) }, if (visible) c.problems else emptyList())
    }

    fun register(id: String, p: Principal, displayName: String?): ContestDetailDto {
        val c = get(id)
        when (statusOf(c)) {
            ContestStatus.CANCELLED -> throw conflict("CONTEST_CANCELLED", "Contest was cancelled")
            ContestStatus.LIVE, ContestStatus.ENDED, ContestStatus.REGISTRATION_CLOSED -> throw conflict("CONTEST_STARTED", "Registration is closed")
            else -> {}
        }
        if (c.registered.putIfAbsent(p.userId, displayName?.takeIf { it.isNotBlank() } ?: p.username) != null) throw conflict("ALREADY_REGISTERED", "Already registered")
        return detail(id, p.userId)
    }

    fun unregister(id: String, p: Principal) {
        val c = get(id)
        if (statusOf(c) !in setOf(ContestStatus.REGISTRATION_OPEN)) throw conflict("CONTEST_STARTED", "Registration is closed")
        if (c.registered.remove(p.userId) == null) throw conflict("NOT_REGISTERED", "Not registered")
    }

    fun stats(id: String): ContestStatsDto { val c = get(id); return ContestStatsDto(c.registered.size, c.attempts.size, c.submissions, c.accepted) }

    /** What a submission to [contestId] is for; the submissions part only asks. */
    fun kindFor(userId: String, contestId: String, slug: String): SubmissionKind {
        val c = store[contestId] ?: throw notFound("CONTEST_NOT_FOUND", "Contest $contestId not found")
        if (c.problems.none { it.problemSlug == slug }) throw badRequest("PROBLEM_NOT_IN_CONTEST", "Problem '$slug' is not part of this contest")
        return when (statusOf(c)) {
            ContestStatus.CANCELLED -> throw conflict("CONTEST_CANCELLED", "Contest was cancelled")
            ContestStatus.ENDED -> SubmissionKind.PAST_CONTEST
            ContestStatus.LIVE -> if (c.registered.containsKey(userId)) SubmissionKind.CONTEST else throw forbidden("NOT_REGISTERED", "You are not registered for this contest")
            else -> throw conflict("CONTEST_NOT_LIVE", "The contest has not started")
        }
    }

    fun record(contestId: String, userId: String, slug: String, accepted: Boolean, at: Instant) {
        val c = store[contestId] ?: return
        c.submissions++
        val a = c.attempts.computeIfAbsent(userId) { ConcurrentHashMap() }.computeIfAbsent(slug) { Contest.Attempt() }
        if (a.solvedAt == null) { a.attempts++; if (accepted) { a.solvedAt = at; c.accepted++ } }
        val board = leaderboard(contestId, 100, 0)
        listeners.filter { it.first == contestId }.forEach { (_, e) -> try { e.send(SseEmitter.event().name("leaderboard").data(LeaderboardEventDto(contestId, "UPDATE", board))) } catch (ex: Exception) { listeners.removeIf { it.second === e } } }
    }

    fun leaderboard(id: String, limit: Int, offset: Int): LeaderboardDto {
        val c = get(id)
        val rows = c.registered.map { (uid, name) ->
            val mine = c.attempts[uid]
            val progress = c.problems.map { p -> val a = mine?.get(p.problemSlug); ProblemProgressDto(p.problemSlug, a?.solvedAt != null, a?.attempts ?: 0, if (a?.solvedAt != null) p.points else 0, a?.solvedAt) }
            val penalty = progress.sumOf { pr -> if (pr.solved) Duration.between(c.start, pr.solvedAt).toMinutes() + (pr.attempts - 1) * 5L else 0L }
            Triple(uid, name, progress) to penalty
        }.sortedWith(compareByDescending<Pair<Triple<String, String, List<ProblemProgressDto>>, Long>> { it.first.third.sumOf { p -> p.points } }.thenBy { it.second })
        val entries = rows.mapIndexed { i, (t, pen) -> LeaderboardEntryDto(i + 1, t.first, t.second, t.third.sumOf { it.points }, pen, t.third) }
        return LeaderboardDto(id, entries.size, entries.drop(offset.coerceAtLeast(0)).take(limit.coerceIn(1, 500)))
    }

    fun subscribe(id: String): SseEmitter {
        get(id)
        val e = SseEmitter(0L)
        listeners.add(id to e)
        e.onCompletion { listeners.removeIf { it.second === e } }
        e.send(SseEmitter.event().name("leaderboard").data(LeaderboardEventDto(id, "SNAPSHOT", leaderboard(id, 100, 0))))
        return e
    }
}

@RestController
@RequestMapping("/api/contests")
class ContestsController(private val contests: Contests) {
    @GetMapping fun list(@RequestParam(required = false) status: ContestStatus?, req: HttpServletRequest) = contests.list(status, req.principal()?.userId)
    @GetMapping("/{id}") fun get(@PathVariable id: String, req: HttpServletRequest) = contests.detail(id, req.principal()?.userId)
    @GetMapping("/{id}/stats") fun stats(@PathVariable id: String) = contests.stats(id)
    @PostMapping("/{id}/register")
    fun register(@PathVariable id: String, @RequestBody(required = false) body: ContestRegisterRequest?, req: HttpServletRequest): ResponseEntity<ContestDetailDto> =
        ResponseEntity.status(HttpStatus.CREATED).body(contests.register(id, req.requireUser(), body?.displayName))
    @DeleteMapping("/{id}/register")
    fun unregister(@PathVariable id: String, req: HttpServletRequest): ResponseEntity<Void> { contests.unregister(id, req.requireUser()); return ResponseEntity.noContent().build() }
    @GetMapping("/{id}/leaderboard")
    fun leaderboard(@PathVariable id: String, @RequestParam(defaultValue = "50") limit: Int, @RequestParam(defaultValue = "0") offset: Int) = contests.leaderboard(id, limit, offset)
    @GetMapping("/{id}/leaderboard/stream", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun stream(@PathVariable id: String): SseEmitter = contests.subscribe(id)
}

@RestController
@RequestMapping("/api/admin/contests")
class AdminContestsController(private val contests: Contests) {
    @PostMapping fun create(@RequestBody r: CreateContestRequest): ResponseEntity<ContestDetailDto> = ResponseEntity.status(HttpStatus.CREATED).body(contests.create(r))
    @GetMapping("/{id}") fun get(@PathVariable id: String) = contests.detail(id, null, admin = true)
    @DeleteMapping("/{id}") fun cancel(@PathVariable id: String): ResponseEntity<Void> { contests.cancel(id); return ResponseEntity.noContent().build() }
}

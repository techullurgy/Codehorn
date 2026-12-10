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

data class ContestProblemInput(val problemSlug: String = "", val points: Int = 1, val order: Int? = null)
data class CreateContestRequest(val title: String = "", val description: String = "", val startTime: Instant? = null, val durationMinutes: Long = 0, val problems: List<ContestProblemInput> = emptyList())
data class ContestRegisterRequest(val displayName: String? = null)
data class ContestProblemDto(val problemSlug: String, val points: Int, val order: Int, val fromContest: Boolean = true, val contestId: String)
data class ContestSummaryDto(
    val id: String, val title: String, val status: ContestStatus, val startTime: Instant, val endTime: Instant, val registrationClosesAt: Instant,
    val problemCount: Int, val registeredCount: Int, val attendingCount: Int
)
data class ContestDetailDto(
    val id: String, val title: String, val description: String, val status: ContestStatus, val startTime: Instant, val endTime: Instant,
    val durationMinutes: Long, val registrationClosesAt: Instant, val registrationOpen: Boolean, val registered: Boolean?, val problemCount: Int,
    val problems: List<ContestProblemDto>, val registeredCount: Int, val attendingCount: Int
)
data class ContestStatsDto(val contestId: String, val status: ContestStatus, val registeredCount: Int, val attendingCount: Int, val startTime: Instant, val endTime: Instant, val serverTime: Instant)
data class ProblemProgressDto(val solved: Boolean, val wrongAttempts: Int, val solvedAfterSeconds: Long?)
data class LeaderboardEntryDto(
    val rank: Int, val userId: String, val displayName: String, val score: Int, val solvedCount: Int, val penaltySeconds: Long,
    val problems: Map<String, ProblemProgressDto>
)
data class LeaderboardDto(val contestId: String, val totalParticipants: Int, val updatedAt: Instant, val entries: List<LeaderboardEntryDto>)
data class LeaderboardEventDto(val leaderboard: LeaderboardDto, val me: LeaderboardEntryDto?)

class Contest(
    val id: String, val title: String, val description: String, val start: Instant, val duration: Long, val registrationClosesAt: Instant,
    val problems: List<ContestProblemDto>, var cancelled: Boolean = false
) {
    val end: Instant get() = start.plus(Duration.ofMinutes(duration))
    val registered = java.util.Collections.synchronizedMap(LinkedHashMap<String, String>())
    class Progress { var wrong = 0; var solvedAt: Instant? = null }
    val board = HashMap<String, MutableMap<String, Progress>>()
    var updatedAt: Instant = Instant.EPOCH
}

private class Listener(val contestId: String, val userId: String?, val emitter: SseEmitter)

@Component
class Contests(private val clock: FakeClock, private val problems: Problems) : Resettable {
    private val store = ConcurrentHashMap<String, Contest>()
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val registrationCutoff = Duration.ofMinutes(15)
    private val wrongAttemptPenaltySeconds = 300L

    init { reset() }

    override fun reset() {
        listeners.forEach { try { it.emitter.complete() } catch (_: Exception) {} }
        listeners.clear(); store.clear()
        seed()
    }

    /** One contest to register for, one that already ended with a leaderboard: a client has something to show out of the box. */
    private fun seed() {
        val now = clock.now()
        val slugs = problems.all().map { it.slug }
        if (slugs.size < 2) return
        fun problemsOf(id: String, vararg pts: Pair<String, Int>) = pts.mapIndexed { i, (s, p) -> ContestProblemDto(s, p, i + 1, contestId = id) }
        val upcoming = Contest("weekly-1", "Weekly Contest 1", "Four problems, ninety minutes. Registration closes 15 minutes before the start.",
            now.plus(Duration.ofDays(2)), 90, now.plus(Duration.ofDays(2)).minus(registrationCutoff), problemsOf("weekly-1", slugs[0] to 3, slugs[1] to 4))
        store[upcoming.id] = upcoming
        val startedAt = now.minus(Duration.ofDays(1))
        val past = Contest("warmup-1", "Warm-up Contest", "A short one that is already over; its leaderboard stays.", startedAt, 60,
            startedAt.minus(registrationCutoff), problemsOf("warmup-1", slugs[0] to 3, slugs[1] to 4))
        listOf("ada" to 10L, "grace" to 25L, "linus" to 40L).forEach { (name, min) ->
            past.registered[name] = name
            val first = past.board.getOrPut(name) { LinkedHashMap() }.getOrPut(slugs[0]) { Contest.Progress() }
            first.solvedAt = startedAt.plus(Duration.ofMinutes(min))
            if (name != "linus") past.board[name]!!.getOrPut(slugs[1]) { Contest.Progress() }.apply { wrong = 1; solvedAt = startedAt.plus(Duration.ofMinutes(min + 20)) }
        }
        past.updatedAt = startedAt.plus(Duration.ofMinutes(60))
        store[past.id] = past
    }

    private fun statusOf(c: Contest): ContestStatus {
        val now = clock.now()
        return when {
            c.cancelled -> ContestStatus.CANCELLED
            now.isBefore(c.registrationClosesAt) -> ContestStatus.REGISTRATION_OPEN
            now.isBefore(c.start) -> ContestStatus.REGISTRATION_CLOSED
            now.isBefore(c.end) -> ContestStatus.LIVE
            else -> ContestStatus.ENDED
        }
    }

    private fun get(id: String) = store[id] ?: throw notFound("CONTEST_NOT_FOUND", "Contest $id not found")

    fun create(r: CreateContestRequest, adminId: String?): ContestDetailDto {
        if (r.title.isBlank()) throw badRequest("INVALID_TITLE", "Title must not be blank")
        if (r.durationMinutes <= 0) throw badRequest("INVALID_DURATION", "Duration must be positive")
        if (r.problems.isEmpty() || r.problems.size > 10) throw badRequest("INVALID_PROBLEM_COUNT", "A contest needs 1-10 problems (usually 4)")
        if (r.problems.any { it.problemSlug.isBlank() }) throw badRequest("INVALID_PROBLEM", "Problem slug must not be blank")
        if (r.problems.any { it.points <= 0 }) throw badRequest("INVALID_POINTS", "Problem points must be positive")
        if (r.problems.map { it.problemSlug }.toSet().size != r.problems.size) throw badRequest("DUPLICATE_PROBLEM", "A problem can only appear once in a contest")
        val start = r.startTime ?: throw badRequest("INVALID_REQUEST", "startTime is required")
        val closes = start.minus(registrationCutoff)
        if (!closes.isAfter(clock.now())) throw badRequest("START_TOO_SOON", "Contest must start more than 15 minutes from now so users can register")
        val id = UUID.randomUUID().toString()
        val list = r.problems.mapIndexed { i, p -> ContestProblemDto(p.problemSlug.trim(), p.points, p.order ?: (i + 1), contestId = id) }.sortedBy { it.order }
        store[id] = Contest(id, r.title.trim(), r.description, start, r.durationMinutes, closes, list)
        return detail(id, adminId, forAdmin = true)
    }

    fun cancel(id: String, adminId: String?): ContestDetailDto {
        val c = get(id)
        when (statusOf(c)) {
            ContestStatus.CANCELLED -> {}
            ContestStatus.LIVE, ContestStatus.ENDED -> throw conflict("CONTEST_STARTED", "A contest that has started cannot be cancelled")
            else -> c.cancelled = true
        }
        return detail(id, adminId, forAdmin = true)
    }

    private fun attending(c: Contest) = listeners.filter { it.contestId == c.id && it.userId != null && c.registered.containsKey(it.userId) }.map { it.userId }.toSet().size

    fun list(status: ContestStatus?) = store.values.filter { status == null || statusOf(it) == status }.sortedByDescending { it.start }.map {
        ContestSummaryDto(it.id, it.title, statusOf(it), it.start, it.end, it.registrationClosesAt, it.problems.size, it.registered.size, attending(it))
    }

    fun detail(id: String, userId: String?, forAdmin: Boolean = false): ContestDetailDto {
        val c = get(id); val st = statusOf(c)
        val visible = forAdmin || st == ContestStatus.LIVE || st == ContestStatus.ENDED
        return ContestDetailDto(c.id, c.title, c.description, st, c.start, c.end, c.duration, c.registrationClosesAt, st == ContestStatus.REGISTRATION_OPEN,
            userId?.let { c.registered.containsKey(it) }, c.problems.size, if (visible) c.problems else emptyList(), c.registered.size, attending(c))
    }

    private fun ensureRegistrationOpen(c: Contest) {
        when (statusOf(c)) {
            ContestStatus.REGISTRATION_OPEN -> {}
            ContestStatus.CANCELLED -> throw conflict("CONTEST_CANCELLED", "This contest was cancelled")
            else -> throw conflict("REGISTRATION_CLOSED", "Registration closed 15 minutes before the contest start")
        }
    }

    fun register(id: String, p: Principal, displayName: String?): ContestDetailDto {
        val c = get(id)
        ensureRegistrationOpen(c)
        val name = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: p.userId
        synchronized(c.registered) {
            if (c.registered.containsKey(p.userId)) throw conflict("ALREADY_REGISTERED", "You are already registered for this contest")
            c.registered[p.userId] = name
        }
        return detail(id, p.userId)
    }

    fun unregister(id: String, p: Principal): ContestDetailDto {
        val c = get(id)
        ensureRegistrationOpen(c)
        if (c.registered.remove(p.userId) == null) throw notFound("NOT_REGISTERED", "You are not registered for this contest")
        return detail(id, p.userId)
    }

    fun stats(id: String): ContestStatsDto { val c = get(id); return ContestStatsDto(c.id, statusOf(c), c.registered.size, attending(c), c.start, c.end, clock.now()) }

    /** What a submission to [contestId] is for; the submissions part only asks. */
    fun kindFor(userId: String, contestId: String, slug: String): SubmissionKind {
        val c = store[contestId] ?: throw notFound("CONTEST_NOT_FOUND", "Contest $contestId not found")
        if (c.problems.none { it.problemSlug == slug }) throw badRequest("PROBLEM_NOT_IN_CONTEST", "Problem '$slug' is not part of this contest")
        return when (statusOf(c)) {
            ContestStatus.CANCELLED -> throw conflict("CONTEST_CANCELLED", "This contest was cancelled")
            ContestStatus.ENDED -> SubmissionKind.PAST_CONTEST
            ContestStatus.LIVE -> if (c.registered.containsKey(userId)) SubmissionKind.CONTEST else throw forbidden("NOT_REGISTERED", "You are not registered for this contest")
            else -> throw conflict("CONTEST_NOT_LIVE", "The contest has not started yet")
        }
    }

    fun record(contestId: String, userId: String, slug: String, accepted: Boolean, at: Instant) {
        val c = store[contestId] ?: return
        if (at.isBefore(c.start) || !at.isBefore(c.end) || !c.registered.containsKey(userId)) return
        synchronized(c) {
            val progress = c.board.getOrPut(userId) { LinkedHashMap() }.getOrPut(slug) { Contest.Progress() }
            if (progress.solvedAt != null) return
            if (accepted) progress.solvedAt = at else progress.wrong++
            c.updatedAt = clock.now()
        }
        listeners.filter { it.contestId == contestId }.forEach { push(it, c) }
    }

    private fun ranked(c: Contest): List<LeaderboardEntryDto> {
        val points = c.problems.associate { it.problemSlug to it.points }
        data class Row(val userId: String, val score: Int, val solved: Int, val penalty: Long, val make: (Int) -> LeaderboardEntryDto)
        val rows = synchronized(c) {
            c.board.map { (uid, per) ->
                val solved = per.filterValues { it.solvedAt != null }
                val score = solved.keys.sumOf { points[it] ?: 0 }
                val last = solved.values.maxOfOrNull { Duration.between(c.start, it.solvedAt!!).seconds } ?: 0L
                val penalty = if (solved.isEmpty()) 0L else last + solved.values.sumOf { it.wrong } * wrongAttemptPenaltySeconds
                val name = c.registered[uid] ?: uid
                Row(uid, score, solved.size, penalty) { rank ->
                    LeaderboardEntryDto(rank, uid, name, score, solved.size, penalty, c.problems.associate { p ->
                        val pr = per[p.problemSlug]
                        p.problemSlug to ProblemProgressDto(pr?.solvedAt != null, pr?.wrong ?: 0, pr?.solvedAt?.let { Duration.between(c.start, it).seconds })
                    })
                }
            }
        }
        val sorted = rows.sortedWith(compareByDescending<Row> { it.score }.thenBy { if (it.solved == 0) Long.MAX_VALUE else it.penalty }.thenBy { it.userId })
        var lastKey: Pair<Int, Long>? = null; var lastRank = 0
        return sorted.mapIndexed { i, r -> val k = r.score to r.penalty; if (k != lastKey) { lastRank = i + 1; lastKey = k }; r.make(lastRank) }
    }

    fun leaderboard(id: String, limit: Int?, offset: Int): LeaderboardDto {
        val c = get(id); val all = ranked(c)
        return LeaderboardDto(id, all.size, if (c.updatedAt == Instant.EPOCH) clock.now() else c.updatedAt, all.drop(offset.coerceAtLeast(0)).take((limit ?: 100).coerceIn(1, 1000)))
    }

    private fun push(l: Listener, c: Contest) {
        try {
            val board = leaderboard(c.id, 100, 0)
            l.emitter.send(SseEmitter.event().name("leaderboard").data(LeaderboardEventDto(board, l.userId?.let { u -> ranked(c).find { it.userId == u } })))
            l.emitter.send(SseEmitter.event().name("stats").data(stats(c.id)))
        } catch (e: Exception) { listeners.remove(l) }
    }

    fun subscribe(id: String, userId: String?): SseEmitter {
        val c = get(id)
        val l = Listener(id, userId, SseEmitter(0L))
        listeners.add(l)
        l.emitter.onCompletion { listeners.remove(l) }; l.emitter.onTimeout { listeners.remove(l) }; l.emitter.onError { listeners.remove(l) }
        push(l, c)
        return l.emitter
    }
}

@RestController
@RequestMapping("/api/contests")
class ContestsController(private val contests: Contests) {
    @GetMapping fun list(@RequestParam(required = false) status: ContestStatus?) = contests.list(status)
    @GetMapping("/{id}") fun get(@PathVariable id: String, req: HttpServletRequest) = contests.detail(id, req.principal()?.userId)
    @GetMapping("/{id}/stats") fun stats(@PathVariable id: String) = contests.stats(id)
    @PostMapping("/{id}/register")
    fun register(@PathVariable id: String, @RequestBody(required = false) body: ContestRegisterRequest?, req: HttpServletRequest): ResponseEntity<ContestDetailDto> =
        ResponseEntity.status(HttpStatus.CREATED).body(contests.register(id, req.requireUser(), body?.displayName))
    @DeleteMapping("/{id}/register") fun unregister(@PathVariable id: String, req: HttpServletRequest) = contests.unregister(id, req.requireUser())
    @GetMapping("/{id}/leaderboard")
    fun leaderboard(@PathVariable id: String, @RequestParam(required = false) limit: Int?, @RequestParam(defaultValue = "0") offset: Int) = contests.leaderboard(id, limit, offset)
    @GetMapping("/{id}/leaderboard/stream", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun stream(@PathVariable id: String, req: HttpServletRequest): SseEmitter = contests.subscribe(id, req.principal()?.userId)
}

@RestController
@RequestMapping("/api/admin/contests")
class AdminContestsController(private val contests: Contests) {
    @PostMapping fun create(@RequestBody r: CreateContestRequest, req: HttpServletRequest): ResponseEntity<ContestDetailDto> = ResponseEntity.status(HttpStatus.CREATED).body(contests.create(r, req.principal()?.userId))
    @GetMapping("/{id}") fun get(@PathVariable id: String, req: HttpServletRequest) = contests.detail(id, req.principal()?.userId, forAdmin = true)
    @DeleteMapping("/{id}") fun cancel(@PathVariable id: String, req: HttpServletRequest) = contests.cancel(id, req.principal()?.userId)
}

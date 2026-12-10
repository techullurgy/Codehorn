package com.techullurgy.codehorn.fake

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap

data class UserProfileDto(
    val userId: String, val username: String, val email: String, val fullName: String, val avatarUrl: String, val bio: String,
    val githubUrl: String? = null, val linkedInUrl: String? = null, val points: Int, val ranking: Int, val joinedAt: Instant
)
data class UpdateUserProfileRequest(
    val fullName: String? = null, val avatarUrl: String? = null, val bio: String? = null,
    val githubUrl: String? = null, val linkedInUrl: String? = null
)
data class ProblemStatsDto(val easySolved: Int, val mediumSolved: Int, val hardSolved: Int, val totalSolved: Int)
data class SubmissionStatsDto(val totalSubmissions: Int, val acceptedSubmissions: Int, val acceptanceRate: Double)
data class StreakDto(val currentStreak: Int, val maxStreak: Int, val lastActiveDate: LocalDate?)
data class RecentSubmissionDto(
    val id: String, val problemId: String, val problemSlug: String, val problemTitle: String, val difficulty: Difficulty,
    val status: String, val language: String, val runtime: Double, val memory: Double, val timestamp: Instant
)
data class UserDashboardDto(
    val profile: UserProfileDto, val problemStats: ProblemStatsDto, val submissionStats: SubmissionStatsDto, val streak: StreakDto,
    val solvedProblemIds: Set<String>, val recentSubmissions: List<RecentSubmissionDto>, val activityMap: Map<String, Int>
)

private data class Profile(
    val userId: String, val username: String, val email: String, var fullName: String, var avatarUrl: String, var bio: String,
    var githubUrl: String?, var linkedInUrl: String?, var points: Int, val joinedAt: Instant
)

/** One judged submission, as the profile remembers it. */
data class UserSubmission(
    val id: String, val problemId: String, val problemSlug: String, val problemTitle: String, val difficulty: Difficulty,
    val accepted: Boolean, val status: String, val language: String, val runtime: Double, val timestamp: Instant
)

@Component
class Users(private val clock: FakeClock) : Resettable {
    private val profiles = ConcurrentHashMap<String, Profile>()
    private val records = ConcurrentHashMap<String, MutableList<UserSubmission>>()
    private val solved = ConcurrentHashMap<String, MutableSet<String>>()

    override fun reset() { profiles.clear(); records.clear(); solved.clear() }

    fun ensureProfile(id: String, username: String, email: String) {
        profiles.computeIfAbsent(id) {
            Profile(id, username, email, "", "https://api.dicebear.com/9.x/identicon/svg?seed=$username", "", null, null, 0, clock.now())
        }
    }

    private fun dto(p: Profile): UserProfileDto {
        val rank = profiles.values.count { it.points > p.points } + 1
        return UserProfileDto(p.userId, p.username, p.email, p.fullName, p.avatarUrl, p.bio, p.githubUrl, p.linkedInUrl, p.points, rank, p.joinedAt)
    }

    fun profile(id: String): UserProfileDto? = profiles[id]?.let(::dto)

    fun update(id: String, r: UpdateUserProfileRequest): UserProfileDto? = profiles[id]?.let { p ->
        r.fullName?.let { p.fullName = it }; r.avatarUrl?.let { p.avatarUrl = it }; r.bio?.let { p.bio = it }
        p.githubUrl = r.githubUrl ?: p.githubUrl; p.linkedInUrl = r.linkedInUrl ?: p.linkedInUrl
        dto(p)
    }

    fun addPoints(id: String, points: Int) { profiles[id]?.let { it.points += points } }

    /** Records a judged submission. Returns true when it is the first accepted solve of the problem (points are given then). */
    fun record(userId: String, s: UserSubmission): Boolean {
        if (userId == "anonymous" || profiles[userId] == null) return false
        records.computeIfAbsent(userId) { java.util.Collections.synchronizedList(mutableListOf()) }.add(s)
        if (!s.accepted) return false
        val first = solved.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }.add(s.problemId)
        if (first) addPoints(userId, when (s.difficulty) { Difficulty.Easy -> 10; Difficulty.Medium -> 20; Difficulty.Hard -> 30 })
        return first
    }

    fun submissions(userId: String): List<UserSubmission> = synchronized(records) { records[userId]?.toList().orEmpty() }.sortedByDescending { it.timestamp }
    fun solvedIds(userId: String): Set<String> = solved[userId]?.toSet().orEmpty()

    fun dashboard(id: String, problems: Problems): UserDashboardDto? {
        val p = profiles[id] ?: return null
        val subs = submissions(id)
        val ids = solvedIds(id)
        val byDifficulty = ids.mapNotNull { sid -> problems.all().find { it.id == sid }?.difficulty }
        val days = subs.map { it.timestamp.atZone(ZoneOffset.UTC).toLocalDate() }.toSortedSet()
        var max = 0; var run = 0; var prev: LocalDate? = null
        for (d in days) { run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1; max = maxOf(max, run); prev = d }
        val today = clock.today()
        val current = if (prev != null && (prev == today || prev.plusDays(1) == today)) run else 0
        val accepted = subs.count { it.accepted }
        return UserDashboardDto(
            dto(p),
            ProblemStatsDto(byDifficulty.count { it == Difficulty.Easy }, byDifficulty.count { it == Difficulty.Medium }, byDifficulty.count { it == Difficulty.Hard }, ids.size),
            SubmissionStatsDto(subs.size, accepted, if (subs.isEmpty()) 0.0 else Math.round(accepted * 1000.0 / subs.size) / 10.0),
            StreakDto(current, max, days.lastOrNull()),
            ids,
            subs.take(10).map { RecentSubmissionDto(it.id, it.problemId, it.problemSlug, it.problemTitle, it.difficulty, it.status, it.language, it.runtime, 0.0, it.timestamp) },
            subs.groupingBy { it.timestamp.atZone(ZoneOffset.UTC).toLocalDate().toString() }.eachCount()
        )
    }
}

@RestController
@RequestMapping("/api/users")
class UsersController(private val users: Users, private val problems: Problems) {
    @GetMapping("/{id}")
    fun get(@PathVariable id: String): ResponseEntity<UserProfileDto> = users.profile(id)?.let { ResponseEntity.ok(it) } ?: ResponseEntity.notFound().build()

    @GetMapping("/{id}/dashboard")
    fun dashboard(@PathVariable id: String): ResponseEntity<UserDashboardDto> =
        users.dashboard(id, problems)?.let { ResponseEntity.ok(it) } ?: ResponseEntity.notFound().build()

    @GetMapping("/{id}/submissions")
    fun submissions(@PathVariable id: String): List<RecentSubmissionDto> =
        users.submissions(id).map { RecentSubmissionDto(it.id, it.problemId, it.problemSlug, it.problemTitle, it.difficulty, it.status, it.language, it.runtime, 0.0, it.timestamp) }

    @GetMapping("/{id}/solved")
    fun solved(@PathVariable id: String): Set<String> = users.solvedIds(id)

    @PutMapping("/{id}/profile")
    fun update(@PathVariable id: String, @RequestBody body: UpdateUserProfileRequest, req: HttpServletRequest): ResponseEntity<UserProfileDto> {
        val me = req.requireUser()
        if (me.userId != id) throw forbidden("FORBIDDEN", "You can only edit your own profile")
        return users.update(id, body)?.let { ResponseEntity.ok(it) } ?: ResponseEntity.notFound().build()
    }
}

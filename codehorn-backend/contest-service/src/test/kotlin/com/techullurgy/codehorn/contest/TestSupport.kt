package com.techullurgy.codehorn.contest

import com.techullurgy.codehorn.contest.config.ContestProperties
import com.techullurgy.codehorn.contest.data.InMemoryContestRepository
import com.techullurgy.codehorn.contest.dto.ContestProblemInput
import com.techullurgy.codehorn.contest.dto.CreateContestRequest
import com.techullurgy.codehorn.contest.service.ContestService
import com.techullurgy.codehorn.contest.service.ContestStreamHub
import com.techullurgy.codehorn.contest.service.LeaderboardService
import com.techullurgy.codehorn.contest.web.Caller
import com.techullurgy.codehorn.contest.web.Role
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Executor

class MutableClock(private var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneId.of("UTC")
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now
    fun set(instant: Instant) { now = instant }
    fun advance(d: Duration) { now = now.plus(d) }
}

val ADMIN = Caller("admin-1", Role.ADMIN)
val SERVICE = Caller(null, Role.SERVICE)
fun user(id: String) = Caller(id, Role.USER)

val T0: Instant = Instant.parse("2030-01-01T10:00:00Z")

class Fixture(startsAt: Instant = T0) {
    val clock = MutableClock(startsAt.minus(Duration.ofHours(2)))
    val props = ContestProperties()
    val repo = InMemoryContestRepository()
    val hub = ContestStreamHub(Executor { it.run() })
    val contests = ContestService(repo, hub, props, clock)
    val leaderboard = LeaderboardService(repo, hub, contests, props, clock)

    fun problems(vararg slugs: String, points: Int = 100) = slugs.map { ContestProblemInput(it, points) }

    fun newContest(
        start: Instant = T0,
        duration: Long = 90,
        problems: List<ContestProblemInput> = problems("a", "b", "c", "d")
    ) = contests.create(ADMIN, CreateContestRequest("Weekly 1", "desc", start, duration, problems))
}

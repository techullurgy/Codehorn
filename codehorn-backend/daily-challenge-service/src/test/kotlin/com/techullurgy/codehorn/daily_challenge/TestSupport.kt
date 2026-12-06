package com.techullurgy.codehorn.daily_challenge

import com.techullurgy.codehorn.daily_challenge.config.DailyChallengeProperties
import com.techullurgy.codehorn.daily_challenge.data.InMemoryDailyChallengeRepository
import com.techullurgy.codehorn.daily_challenge.dto.DailySubmissionRequest
import com.techullurgy.codehorn.daily_challenge.service.DailyChallengeService
import com.techullurgy.codehorn.daily_challenge.web.Caller
import com.techullurgy.codehorn.daily_challenge.web.Role
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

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

/** 2030-01-10 12:00 UTC */
val NOON: Instant = Instant.parse("2030-01-10T12:00:00Z")

class Fixture(start: Instant = NOON, pool: List<String> = listOf("p0", "p1", "p2", "p3", "p4")) {
    val clock = MutableClock(start)
    val props = DailyChallengeProperties(fallbackPool = pool)
    val repo = InMemoryDailyChallengeRepository()
    val service = DailyChallengeService(repo, props, clock)

    fun solve(userId: String, slug: String, at: Instant? = null) =
        service.recordSubmission(SERVICE, DailySubmissionRequest(userId, slug, accepted = true, submittedAt = at))
}

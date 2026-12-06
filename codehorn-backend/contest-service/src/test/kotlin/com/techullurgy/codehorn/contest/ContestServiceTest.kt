package com.techullurgy.codehorn.contest

import com.techullurgy.codehorn.contest.domain.model.ContestStatus
import com.techullurgy.codehorn.contest.web.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContestServiceTest {
    private val f = Fixture()

    @Test
    fun `admin queues a contest and it starts with registration open`() {
        val c = f.newContest()
        assertEquals(ContestStatus.REGISTRATION_OPEN, c.status)
        assertTrue(c.registrationOpen)
        assertEquals(T0.minus(Duration.ofMinutes(15)), c.registrationClosesAt)
        assertEquals(T0.plus(Duration.ofMinutes(90)), c.endTime)
        assertEquals(4, c.problemCount)
        assertEquals(listOf("a", "b", "c", "d"), c.problems.map { it.problemSlug }) // admin sees them
    }

    @Test
    fun `only admins can create or cancel contests`() {
        val req = com.techullurgy.codehorn.contest.dto.CreateContestRequest("x", "", T0, 60, f.problems("a"))
        assertThrows<ForbiddenException> { f.contests.create(user("u1"), req) }
        assertThrows<UnauthorizedException> { f.contests.create(Caller.of(null, "ADMIN"), req) }
        val c = f.newContest()
        assertThrows<ForbiddenException> { f.contests.cancel(user("u1"), c.id) }
    }

    @Test
    fun `creation validates problems, duration and start time`() {
        assertThrows<BadRequestException> { f.newContest(problems = emptyList()) }
        assertThrows<BadRequestException> { f.newContest(problems = f.problems("a", "a")) }
        assertThrows<BadRequestException> { f.newContest(problems = f.problems("a", points = 0)) }
        assertThrows<BadRequestException> { f.newContest(duration = 0) }
        assertThrows<BadRequestException> { f.newContest(problems = f.problems(*Array(11) { "p$it" })) }
        // start must leave room for the 15 minute registration window
        assertThrows<BadRequestException> { f.newContest(start = f.clock.instant().plus(Duration.ofMinutes(10))) }
    }

    @Test
    fun `user can register once`() {
        val c = f.newContest()
        val r = f.contests.register(user("u1"), c.id, "Alice")
        assertEquals(true, r.registered)
        assertEquals(1, r.registeredCount)
        val e = assertThrows<ConflictException> { f.contests.register(user("u1"), c.id, null) }
        assertEquals("ALREADY_REGISTERED", e.code)
    }

    @Test
    fun `registration requires a user`() {
        val c = f.newContest()
        assertThrows<UnauthorizedException> { f.contests.register(Caller.of(null, null), c.id, null) }
    }

    @Test
    fun `registration is open until exactly 15 minutes before start`() {
        val c = f.newContest()
        f.clock.set(T0.minus(Duration.ofMinutes(15)).minusSeconds(1))
        f.contests.register(user("early"), c.id, null)

        f.clock.set(T0.minus(Duration.ofMinutes(15)))
        val closed = assertThrows<ConflictException> { f.contests.register(user("late"), c.id, null) }
        assertEquals("REGISTRATION_CLOSED", closed.code)
        assertEquals(ContestStatus.REGISTRATION_CLOSED, f.contests.get(c.id, user("late")).status)

        f.clock.set(T0.minusSeconds(1))
        assertThrows<ConflictException> { f.contests.register(user("late"), c.id, null) }
        f.clock.set(T0.plusSeconds(1)) // live
        assertThrows<ConflictException> { f.contests.register(user("late"), c.id, null) }
    }

    @Test
    fun `unregistering follows the same cutoff`() {
        val c = f.newContest()
        f.contests.register(user("u1"), c.id, null)
        assertEquals(0, f.contests.unregister(user("u1"), c.id).registeredCount)
        assertThrows<NotFoundException> { f.contests.unregister(user("u1"), c.id) }

        f.contests.register(user("u1"), c.id, null)
        f.clock.set(T0.minus(Duration.ofMinutes(5)))
        assertThrows<ConflictException> { f.contests.unregister(user("u1"), c.id) }
    }

    @Test
    fun `status moves through the lifecycle and problems are hidden until live`() {
        val c = f.newContest()
        assertEquals(emptyList(), f.contests.get(c.id, user("u1")).problems)

        f.clock.set(T0.plusSeconds(1))
        val live = f.contests.get(c.id, user("u1"))
        assertEquals(ContestStatus.LIVE, live.status)
        assertEquals(4, live.problems.size)
        // problems opened from a contest are flagged for the UI
        assertTrue(live.problems.all { it.fromContest && it.contestId == c.id })

        f.clock.set(T0.plus(Duration.ofMinutes(90)))
        assertEquals(ContestStatus.ENDED, f.contests.get(c.id, user("u1")).status)
    }

    @Test
    fun `cancel works before the start and not after`() {
        val c = f.newContest()
        val cancelled = f.contests.cancel(ADMIN, c.id)
        assertEquals(ContestStatus.CANCELLED, cancelled.status)
        assertFalse(cancelled.registrationOpen)
        assertThrows<ConflictException> { f.contests.register(user("u1"), c.id, null) }

        val other = f.newContest()
        f.clock.set(T0.plusSeconds(5))
        assertThrows<ConflictException> { f.contests.cancel(ADMIN, other.id) }
    }

    @Test
    fun `list filters by status`() {
        val c = f.newContest()
        assertEquals(1, f.contests.list(ContestStatus.REGISTRATION_OPEN).size)
        assertEquals(0, f.contests.list(ContestStatus.LIVE).size)
        f.clock.set(T0.plusSeconds(1))
        assertEquals(listOf(c.id), f.contests.list(ContestStatus.LIVE).map { it.id })
    }

    @Test
    fun `unknown contest is a 404`() {
        assertThrows<NotFoundException> { f.contests.get("nope", user("u1")) }
    }
}

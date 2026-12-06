package com.techullurgy.codehorn.daily_challenge

import com.techullurgy.codehorn.daily_challenge.dto.DailySubmissionRequest
import com.techullurgy.codehorn.daily_challenge.dto.ScheduleRequest
import com.techullurgy.codehorn.daily_challenge.web.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DailyChallengeServiceTest {
    private val f = Fixture()
    private val today = LocalDate.of(2030, 1, 10)

    private fun schedule(date: LocalDate, slug: String) = f.service.schedule(ADMIN, date, ScheduleRequest(slug))

    @Test
    fun `today gets a fallback problem when nothing was scheduled and keeps it`() {
        val first = f.service.today(user("u1"))
        assertEquals(today, first.date)
        assertEquals("AUTO", first.source)
        assertTrue(first.fromDailyChallenge)
        assertTrue(first.active)
        assertEquals(12 * 3600L, first.secondsUntilReset)
        assertEquals(Instant.parse("2030-01-11T00:00:00Z"), first.resetsAt)
        assertEquals(first.problemSlug, f.service.today(user("u2")).problemSlug) // stable for everyone
    }

    @Test
    fun `an admin scheduled challenge wins over the fallback`() {
        schedule(today, "custom")
        val dto = f.service.today(user("u1"))
        assertEquals("custom", dto.problemSlug)
        assertEquals("ADMIN", dto.source)
    }

    @Test
    fun `the day rolls over at midnight UTC`() {
        val d1 = f.service.today(user("u1"))
        f.clock.set(Instant.parse("2030-01-10T23:59:59Z"))
        assertEquals(d1.problemSlug, f.service.today(user("u1")).problemSlug)
        f.clock.set(Instant.parse("2030-01-11T00:00:00Z"))
        val d2 = f.service.today(user("u1"))
        assertEquals(today.plusDays(1), d2.date)
        assertTrue(d2.problemSlug != d1.problemSlug) // fallback prefers problems not used before
    }

    @Test
    fun `future challenges are hidden from users but visible to admins`() {
        val tomorrow = today.plusDays(1)
        schedule(tomorrow, "secret")
        assertThrows<NotFoundException> { f.service.forDate(tomorrow, user("u1")) }
        assertThrows<NotFoundException> { f.service.forDate(tomorrow, Caller.of(null, null)) }
        assertEquals("secret", f.service.forDate(tomorrow, ADMIN).problemSlug)
        assertThrows<NotFoundException> { f.service.forDate(today.plusDays(2), ADMIN) } // unscheduled
    }

    @Test
    fun `past days are viewable, unknown past days are not`() {
        f.service.today(user("u1"))
        f.clock.set(Instant.parse("2030-01-12T08:00:00Z"))
        val old = f.service.forDate(today, user("u1"))
        assertFalse(old.active)
        assertNull(old.resetsAt)
        assertThrows<NotFoundException> { f.service.forDate(today.minusDays(5), user("u1")) }
    }

    @Test
    fun `scheduling rules`() {
        assertThrows<ForbiddenException> { f.service.schedule(user("u1"), today.plusDays(1), ScheduleRequest("x")) }
        assertThrows<BadRequestException> { schedule(today.plusDays(1), " ") }
        // past
        assertThrows<ConflictException> { schedule(today.minusDays(1), "x") }
        // today, unreleased -> allowed; once released it is locked
        schedule(today, "t1")
        assertThrows<ConflictException> { schedule(today, "t2") }
        // future days can be replaced
        schedule(today.plusDays(1), "a")
        schedule(today.plusDays(1), "b")
        assertEquals("b", f.service.forDate(today.plusDays(1), ADMIN).problemSlug)
        // a problem can only be the daily challenge once
        val e = assertThrows<ConflictException> { schedule(today.plusDays(2), "b") }
        assertEquals("PROBLEM_ALREADY_USED", e.code)
        schedule(today.plusDays(1), "b") // re-saving the same day is fine
        // unschedule
        f.service.unschedule(ADMIN, today.plusDays(1))
        assertThrows<NotFoundException> { f.service.forDate(today.plusDays(1), ADMIN) }
        assertThrows<ConflictException> { f.service.unschedule(ADMIN, today) }
    }

    @Test
    fun `solving the daily challenge on its day completes it and awards points`() {
        val slug = f.service.today(user("u1")).problemSlug
        val r = f.solve("u1", slug)
        assertTrue(r.counted)
        assertEquals("COMPLETED", r.result)
        assertEquals(10, r.pointsAwarded)
        assertEquals(1, r.stats!!.currentStreak)
        assertTrue(r.stats!!.completedToday)

        val dto = f.service.today(user("u1"))
        assertEquals(true, dto.completed)
        assertEquals(10, dto.pointsAwarded)
        assertEquals(false, f.service.today(user("u2")).completed)
        assertNull(f.service.today(Caller.of(null, null)).completed)
    }

    @Test
    fun `submissions that do not count`() {
        val slug = f.service.today(user("u1")).problemSlug
        // wrong answer
        val wa = f.service.recordSubmission(SERVICE, DailySubmissionRequest("u1", slug, accepted = false))
        assertEquals("NOT_ACCEPTED", wa.result)
        // another problem
        assertEquals("NOT_DAILY_CHALLENGE", f.solve("u1", "something-else").result)
        // twice
        assertTrue(f.solve("u1", slug).counted)
        val again = f.solve("u1", slug)
        assertFalse(again.counted)
        assertEquals("ALREADY_COMPLETED", again.result)
        assertEquals(10, again.stats!!.totalPoints) // not paid twice
        // permissions & time
        assertThrows<ForbiddenException> {
            f.service.recordSubmission(user("u1"), DailySubmissionRequest("u1", slug, true))
        }
        assertThrows<BadRequestException> {
            f.service.recordSubmission(SERVICE, DailySubmissionRequest("u1", slug, true, NOON.plusSeconds(5)))
        }
    }

    @Test
    fun `solving an old daily later does not count`() {
        val yesterdaySlug = f.service.today(user("u1")).problemSlug
        f.clock.set(Instant.parse("2030-01-11T09:00:00Z"))
        val r = f.solve("u1", yesterdaySlug)
        assertFalse(r.counted)
        assertEquals("NOT_DAILY_CHALLENGE", r.result)
        assertEquals(0, f.service.stats(user("u1")).totalCompleted)
    }

    @Test
    fun `a submission made before midnight but judged after counts for the day it was made`() {
        val slug = f.service.today(user("u1")).problemSlug
        f.clock.set(Instant.parse("2030-01-11T00:00:05Z"))
        val r = f.solve("u1", slug, Instant.parse("2030-01-10T23:59:58Z"))
        assertTrue(r.counted)
        assertEquals(today, f.service.forDate(today, user("u1")).date)
        assertEquals(true, f.service.forDate(today, user("u1")).completed)
    }

    @Test
    fun `streak grows daily, survives an unsolved today, resets after a missed day`() {
        fun solveToday(u: String) = f.solve(u, f.service.today(user(u)).problemSlug)

        solveToday("u1")                                              // Jan 10
        f.clock.set(Instant.parse("2030-01-11T10:00:00Z")); solveToday("u1")   // Jan 11
        f.clock.set(Instant.parse("2030-01-12T10:00:00Z"))
        assertEquals(2, f.service.stats(user("u1")).currentStreak)      // today (12th) not solved yet: streak alive
        solveToday("u1")                                              // Jan 12
        assertEquals(3, f.service.stats(user("u1")).currentStreak)

        f.clock.set(Instant.parse("2030-01-13T10:00:00Z"))            // 13th unsolved so far: still alive
        assertEquals(3, f.service.stats(user("u1")).currentStreak)
        f.clock.set(Instant.parse("2030-01-14T10:00:00Z"))            // 13th was missed -> broken
        val s = f.service.stats(user("u1"))
        assertEquals(0, s.currentStreak)
        assertEquals(3, s.longestStreak)
        assertEquals(3, s.totalCompleted)
        assertEquals(30, s.totalPoints)
        assertFalse(s.completedToday)

        solveToday("u1")                                              // Jan 14 starts a new streak
        val s2 = f.service.stats(user("u1"))
        assertEquals(1, s2.currentStreak)
        assertEquals(3, s2.longestStreak)
    }

    @Test
    fun `calendar lists released days with the users completion and a monthly badge`() {
        // Feb 2030 has 28 days. Play the whole month, solving every day.
        f.clock.set(Instant.parse("2030-02-01T01:00:00Z"))
        repeat(28) { day ->
            f.clock.set(Instant.parse("2030-02-01T01:00:00Z").plus(Duration.ofDays(day.toLong())))
            f.solve("champ", f.service.today(user("champ")).problemSlug)
            if (day < 27) f.solve("casual", f.service.today(user("casual")).problemSlug).takeIf { day % 2 == 0 }
        }
        f.clock.set(Instant.parse("2030-03-02T00:00:00Z"))

        val champ = f.service.calendar(YearMonth.of(2030, 2), user("champ"))
        assertEquals(28, champ.days.size)
        assertEquals(28, champ.completedDays)
        assertEquals(true, champ.monthlyBadgeEarned)
        assertTrue(champ.days.all { it.completed == true })

        val casual = f.service.calendar(YearMonth.of(2030, 2), user("casual"))
        assertEquals(false, casual.monthlyBadgeEarned)

        val anon = f.service.calendar(YearMonth.of(2030, 2), Caller.of(null, null))
        assertEquals(28, anon.days.size)
        assertNull(anon.monthlyBadgeEarned)

        // a month that is still running never has the badge; future months do not exist for users
        val march = f.service.calendar(YearMonth.of(2030, 3), user("champ"))
        assertEquals(false, march.monthlyBadgeEarned)
        assertThrows<NotFoundException> { f.service.calendar(YearMonth.of(2030, 4), user("champ")) }
    }
}

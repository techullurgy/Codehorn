package com.techullurgy.codehorn.contest

import com.techullurgy.codehorn.contest.dto.ContestSubmissionRequest
import com.techullurgy.codehorn.contest.web.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LeaderboardServiceTest {
    private val f = Fixture()
    private lateinit var id: String

    @BeforeEach
    fun setUp() {
        id = f.newContest(problems = f.problems("a", "b", "c", "d", points = 100)).id
        listOf("alice", "bob", "carol").forEach { f.contests.register(user(it), id, it.replaceFirstChar(Char::uppercase)) }
        f.clock.set(T0) // contest starts
    }

    private fun submit(user: String, slug: String, accepted: Boolean, afterMinutes: Long) {
        f.clock.set(T0.plus(Duration.ofMinutes(afterMinutes)))
        f.leaderboard.recordSubmission(SERVICE, id, ContestSubmissionRequest(user, slug, accepted))
    }

    private fun board() = f.leaderboard.snapshot(id).entries

    @Test
    fun `ranks by score then penalty`() {
        submit("alice", "a", true, 10)
        submit("bob", "a", true, 5)
        submit("bob", "b", true, 20)       // bob: 200 points
        submit("carol", "a", true, 3)      // carol: 100 points, fastest

        val b = board()
        assertEquals(listOf("bob", "carol", "alice"), b.map { it.userId })
        assertEquals(listOf(1, 2, 3), b.map { it.rank })
        assertEquals(200, b[0].score)
        assertEquals(20 * 60L, b[0].penaltySeconds) // last accepted at 20:00
    }

    @Test
    fun `wrong attempts add a penalty only when the problem is eventually solved`() {
        submit("alice", "a", false, 1)
        submit("alice", "a", false, 2)
        submit("alice", "a", true, 10)
        submit("alice", "b", false, 11)          // never solved -> no penalty

        val alice = board().single()
        assertEquals(100, alice.score)
        assertEquals(10 * 60L + 2 * 300L, alice.penaltySeconds)
        assertEquals(2, alice.problems.getValue("a").wrongAttempts)
        assertEquals(1, alice.problems.getValue("b").wrongAttempts)
        assertFalse(alice.problems.getValue("b").solved)
    }

    @Test
    fun `equal score and penalty share a rank`() {
        submit("alice", "a", true, 10)
        f.clock.set(T0.plus(Duration.ofMinutes(10)))
        f.leaderboard.recordSubmission(SERVICE, id, ContestSubmissionRequest("bob", "a", true))
        submit("carol", "a", true, 30)

        assertEquals(listOf(1, 1, 3), board().map { it.rank })
    }

    @Test
    fun `users with only wrong attempts are listed below solvers`() {
        submit("alice", "a", false, 1)
        submit("bob", "a", true, 50)
        val b = board()
        assertEquals(listOf("bob", "alice"), b.map { it.userId })
        assertEquals(0, b[1].score)
    }

    @Test
    fun `a solved problem is not counted twice`() {
        submit("alice", "a", true, 10)
        f.clock.set(T0.plus(Duration.ofMinutes(20)))
        val again = f.leaderboard.recordSubmission(SERVICE, id, ContestSubmissionRequest("alice", "a", true))
        assertFalse(again.counted)
        assertEquals("ALREADY_SOLVED", again.result)
        assertEquals(100, board().single().score)
        assertEquals(10 * 60L, board().single().penaltySeconds)
    }

    @Test
    fun `rejects submissions that are not valid for the contest`() {
        // unregistered user
        assertThrows<ForbiddenException> {
            f.leaderboard.recordSubmission(SERVICE, id, ContestSubmissionRequest("mallory", "a", true))
        }
        // problem not in contest
        assertThrows<BadRequestException> {
            f.leaderboard.recordSubmission(SERVICE, id, ContestSubmissionRequest("alice", "zzz", true))
        }
        // before start
        assertThrows<ConflictException> {
            f.leaderboard.recordSubmission(
                SERVICE, id, ContestSubmissionRequest("alice", "a", true, T0.minusSeconds(1))
            )
        }
        // after end
        f.clock.set(T0.plus(Duration.ofMinutes(91)))
        assertThrows<ConflictException> {
            f.leaderboard.recordSubmission(SERVICE, id, ContestSubmissionRequest("alice", "a", true))
        }
        // future timestamp
        assertThrows<BadRequestException> {
            f.leaderboard.recordSubmission(
                SERVICE, id, ContestSubmissionRequest("alice", "a", true, f.clock.instant().plusSeconds(60))
            )
        }
        assertTrue(board().isEmpty())
    }

    @Test
    fun `a late judged submission keeps its original submission time`() {
        f.clock.set(T0.plus(Duration.ofMinutes(91)))
        f.leaderboard.recordSubmission(
            SERVICE, id, ContestSubmissionRequest("alice", "a", true, T0.plus(Duration.ofMinutes(89)))
        )
        assertEquals(89 * 60L, board().single().penaltySeconds)
    }

    @Test
    fun `only services or admins can report submissions`() {
        assertThrows<ForbiddenException> {
            f.leaderboard.recordSubmission(user("alice"), id, ContestSubmissionRequest("alice", "a", true))
        }
    }

    @Test
    fun `pagination and per user lookup`() {
        submit("alice", "a", true, 1)
        submit("bob", "a", true, 2)
        submit("carol", "a", true, 3)
        val page = f.leaderboard.snapshot(id, limit = 1, offset = 1)
        assertEquals(3, page.totalParticipants)
        assertEquals(listOf("bob"), page.entries.map { it.userId })
        assertEquals(3, f.leaderboard.entryFor(id, "carol")?.rank)
        assertNull(f.leaderboard.entryFor(id, "nobody"))
    }
}

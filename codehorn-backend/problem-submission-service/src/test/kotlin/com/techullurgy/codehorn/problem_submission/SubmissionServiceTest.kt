package com.techullurgy.codehorn.problem_submission

import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.common.models.Difficulty
import com.techullurgy.codehorn.problem_submission.catalog.ProblemCatalog
import com.techullurgy.codehorn.problem_submission.catalog.ProblemInfo
import com.techullurgy.codehorn.problem_submission.reporting.UserActivityReporter
import com.techullurgy.codehorn.problem_submission.classify.Classification
import com.techullurgy.codehorn.problem_submission.classify.HttpSubmissionClassifier
import com.techullurgy.codehorn.problem_submission.classify.SubmissionClassifier
import com.techullurgy.codehorn.problem_submission.config.SubmissionProperties
import com.techullurgy.codehorn.problem_submission.data.InMemorySubmissionRepository
import com.techullurgy.codehorn.problem_submission.domain.*
import com.techullurgy.codehorn.problem_submission.dto.CreateSubmissionRequest
import com.techullurgy.codehorn.problem_submission.judge.CodeJudge
import com.techullurgy.codehorn.problem_submission.judge.JudgeOutcome
import com.techullurgy.codehorn.problem_submission.judge.JudgeRequest
import com.techullurgy.codehorn.problem_submission.reporting.HttpSubmissionReporter
import com.techullurgy.codehorn.problem_submission.reporting.SubmissionReporter
import com.techullurgy.codehorn.problem_submission.service.SubmissionService
import com.techullurgy.codehorn.problem_submission.web.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.web.client.RestClient
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.Executor
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val NOW = Instant.parse("2030-01-10T12:00:00Z")

class FakeJudge(var outcome: () -> JudgeOutcome) : CodeJudge {
    val requests = mutableListOf<JudgeRequest>()
    override fun judge(request: JudgeRequest): JudgeOutcome { requests += request; return outcome() }
}

class FakeClassifier(var answer: () -> Classification = { Classification(SubmissionKind.NORMAL) }) : SubmissionClassifier {
    val calls = mutableListOf<Triple<String, String, String?>>()
    override fun classify(userId: String, problemSlug: String, contestId: String?): Classification {
        calls += Triple(userId, problemSlug, contestId); return answer()
    }
}

class FakeReporter : SubmissionReporter {
    data class ContestCall(val contestId: String, val userId: String, val slug: String, val accepted: Boolean, val at: Instant)
    data class DailyCall(val userId: String, val slug: String, val accepted: Boolean, val at: Instant)
    val contestCalls = mutableListOf<ContestCall>()
    val dailyCalls = mutableListOf<DailyCall>()
    var contestAnswer = Report(ReportStatus.REPORTED, "RECORDED")
    var dailyAnswer = Report(ReportStatus.REPORTED, "COMPLETED")

    override fun reportToContest(contestId: String, userId: String, problemSlug: String, accepted: Boolean, submittedAt: Instant): Report {
        contestCalls += ContestCall(contestId, userId, problemSlug, accepted, submittedAt); return contestAnswer
    }
    override fun reportToDailyChallenge(userId: String, problemSlug: String, accepted: Boolean, submittedAt: Instant): Report {
        dailyCalls += DailyCall(userId, problemSlug, accepted, submittedAt); return dailyAnswer
    }
    fun nothingReported() = contestCalls.isEmpty() && dailyCalls.isEmpty()
}

class FakeCatalog : ProblemCatalog {
    val unknown = mutableSetOf("no-such-problem")
    var down = false
    override fun find(slug: String): ProblemInfo? {
        if (down) throw ServiceUnavailableException("PROBLEMS_UNAVAILABLE", "down")
        return if (slug in unknown) null else ProblemInfo("1", slug, "Title of $slug", Difficulty.Easy)
    }
}

class FakeActivity : UserActivityReporter {
    val calls = mutableListOf<Pair<String, String>>()
    override fun record(problem: ProblemInfo, submission: Submission, status: String) { calls += submission.userId to status }
}

private fun cases(vararg v: CaseVerdict) = JudgeOutcome.Executed(v.mapIndexed { i, c -> CaseResult("${i + 1}", c) })

class SubmissionServiceTest {
    private val judge = FakeJudge { cases(CaseVerdict.ACCEPTED, CaseVerdict.ACCEPTED) }
    private val classifier = FakeClassifier()
    private val reporter = FakeReporter()
    private val catalog = FakeCatalog()
    private val activity = FakeActivity()
    private val repo = InMemorySubmissionRepository()
    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)
    private val queued = mutableListOf<Runnable>()
    private val service = SubmissionService(repo, classifier, judge, reporter, catalog, activity, SubmissionProperties(), clock, Executor { queued += it })

    private val alice = Caller("alice")
    private fun req(slug: String = "two-sum", contestId: String? = null) =
        CreateSubmissionRequest(slug, Language.PYTHON, "print(1)", contestId)

    private fun kind(k: SubmissionKind, contestId: String? = null) { classifier.answer = { Classification(k, contestId) } }

    private fun submitAndJudge(r: CreateSubmissionRequest = req()) =
        service.submit(alice, r).also { queued.removeLast().run() }.let { service.get(alice, it.id) }

    @Test
    fun `submit returns immediately as QUEUED and judging happens in the background`() {
        val dto = service.submit(alice, req())
        assertEquals(SubmissionStatus.QUEUED, dto.status)
        assertEquals(NOW, dto.submittedAt)
        assertTrue(judge.requests.isEmpty())
        queued.single().run()
        val done = service.get(alice, dto.id)
        assertEquals(SubmissionStatus.JUDGED, done.status)
        assertEquals(Verdict.ACCEPTED, done.verdict)
        assertEquals(2, done.testcases.size)
        assertEquals(dto.id, judge.requests.single().executionId)
    }

    @Test
    fun `the classifier is asked with the user, problem and contest the UI sent`() {
        submitAndJudge(req("two-sum", contestId = "c1"))
        assertEquals(listOf(Triple<String, String, String?>("alice", "two-sum", "c1")), classifier.calls)
    }

    @Test
    fun `CONTEST goes to the contest only, as accepted or as a wrong attempt`() {
        kind(SubmissionKind.CONTEST, "c1")
        val ok = submitAndJudge(req(contestId = "c1"))
        assertEquals(SubmissionKind.CONTEST, ok.kind)
        assertEquals("c1", ok.contestId)
        assertEquals(listOf(FakeReporter.ContestCall("c1", "alice", "two-sum", true, NOW)), reporter.contestCalls)
        assertEquals(ReportStatus.REPORTED, ok.report.status)

        for (failing in listOf(CaseVerdict.WRONG_ANSWER, CaseVerdict.RUNTIME_ERROR, CaseVerdict.TIME_LIMIT_EXCEEDED, CaseVerdict.MEMORY_LIMIT_EXCEEDED)) {
            reporter.contestCalls.clear()
            judge.outcome = { cases(CaseVerdict.ACCEPTED, failing) }
            submitAndJudge(req(contestId = "c1"))
            assertEquals(false, reporter.contestCalls.single().accepted, "$failing")
        }
        assertTrue(reporter.dailyCalls.isEmpty())
    }

    @Test
    fun `DAILY_CHALLENGE goes to the daily challenge only, and only when accepted`() {
        kind(SubmissionKind.DAILY_CHALLENGE)
        val ok = submitAndJudge()
        assertEquals(SubmissionKind.DAILY_CHALLENGE, ok.kind)
        assertEquals(listOf(FakeReporter.DailyCall("alice", "two-sum", true, NOW)), reporter.dailyCalls)
        assertTrue(reporter.contestCalls.isEmpty())
        assertEquals(ReportStatus.REPORTED, ok.report.status)

        reporter.dailyCalls.clear()
        judge.outcome = { cases(CaseVerdict.WRONG_ANSWER) }
        assertEquals(ReportStatus.NOT_APPLICABLE, submitAndJudge().report.status)
        assertTrue(reporter.nothingReported())
    }

    @Test
    fun `PAST_CONTEST and NORMAL are judged but never reported`() {
        for (k in listOf(SubmissionKind.PAST_CONTEST, SubmissionKind.NORMAL)) {
            kind(k, if (k == SubmissionKind.PAST_CONTEST) "old" else null)
            val s = submitAndJudge()
            assertEquals(k, s.kind)
            assertEquals(Verdict.ACCEPTED, s.verdict)
            assertEquals(ReportStatus.NOT_APPLICABLE, s.report.status)
        }
        assertTrue(reporter.nothingReported())
    }

    @Test
    fun `compile errors are shown to the user but not counted as a contest attempt`() {
        kind(SubmissionKind.CONTEST, "c1")
        judge.outcome = { JudgeOutcome.CompilationError("SyntaxError: ...") }
        val s = submitAndJudge(req(contestId = "c1"))
        assertEquals(Verdict.COMPILE_ERROR, s.verdict)
        assertEquals("SyntaxError: ...", s.compilationError)
        assertEquals(ReportStatus.SKIPPED, s.report.status)
        assertTrue(reporter.nothingReported())
    }

    @Test
    fun `a judge failure is an internal error, never held against the user`() {
        kind(SubmissionKind.CONTEST, "c1")
        judge.outcome = { error("code-execution-service is down") }
        val s = submitAndJudge(req(contestId = "c1"))
        assertEquals(SubmissionStatus.JUDGED, s.status)
        assertEquals(Verdict.INTERNAL_ERROR, s.verdict)
        assertEquals(ReportStatus.SKIPPED, s.report.status)
        assertTrue(reporter.nothingReported())
    }

    @Test
    fun `a rejected or failed report does not change the verdict`() {
        kind(SubmissionKind.CONTEST, "c1")
        reporter.contestAnswer = Report(ReportStatus.REJECTED, "409 NOT_REGISTERED")
        val rejected = submitAndJudge(req(contestId = "c1"))
        assertEquals(Verdict.ACCEPTED, rejected.verdict)
        assertEquals(ReportStatus.REJECTED, rejected.report.status)
        assertEquals("409 NOT_REGISTERED", rejected.report.detail)

        kind(SubmissionKind.DAILY_CHALLENGE)
        reporter.dailyAnswer = Report(ReportStatus.FAILED, "gave up")
        assertEquals(ReportStatus.FAILED, submitAndJudge().report.status)
    }

    @Test
    fun `a refused submission is not stored and not judged`() {
        classifier.answer = { throw ConflictException("CONTEST_NOT_LIVE", "not running") }
        val e = assertThrows<ConflictException> { service.submit(alice, req(contestId = "c1")) }
        assertEquals("CONTEST_NOT_LIVE", e.code)
        assertTrue(queued.isEmpty() && judge.requests.isEmpty())
        assertTrue(service.listMine(alice, null).isEmpty())
    }

    @Test
    fun `verdict rules`() {
        fun v(vararg c: CaseVerdict) = SubmissionService.overallVerdict(cases(*c).cases)
        assertEquals(Verdict.ACCEPTED, v(CaseVerdict.ACCEPTED, CaseVerdict.ACCEPTED))
        assertEquals(Verdict.WRONG_ANSWER, v(CaseVerdict.ACCEPTED, CaseVerdict.WRONG_ANSWER))
        // first failing testcase decides
        assertEquals(Verdict.RUNTIME_ERROR, v(CaseVerdict.RUNTIME_ERROR, CaseVerdict.WRONG_ANSWER))
        assertEquals(Verdict.TIME_LIMIT_EXCEEDED, v(CaseVerdict.ACCEPTED, CaseVerdict.TIME_LIMIT_EXCEEDED, CaseVerdict.WRONG_ANSWER))
        // a definite failure beats a testcase that could not run
        assertEquals(Verdict.WRONG_ANSWER, v(CaseVerdict.NOT_EXECUTED, CaseVerdict.WRONG_ANSWER))
        // ...but an unexecuted testcase alone is our problem
        assertEquals(Verdict.INTERNAL_ERROR, v(CaseVerdict.ACCEPTED, CaseVerdict.NOT_EXECUTED))
        assertEquals(Verdict.INTERNAL_ERROR, SubmissionService.overallVerdict(emptyList()))
        // numeric ordering of ids: "10" comes after "2"
        val ordered = listOf(CaseResult("10", CaseVerdict.WRONG_ANSWER), CaseResult("2", CaseVerdict.RUNTIME_ERROR))
        assertEquals(Verdict.RUNTIME_ERROR, SubmissionService.overallVerdict(ordered))
    }

    @Test
    fun `validation and privacy`() {
        assertThrows<UnauthorizedException> { service.listMine(Caller.of(null), null) }
        assertThrows<BadRequestException> { service.submit(alice, req(slug = " ")) }
        assertThrows<BadRequestException> { service.submit(alice, req().copy(code = " ")) }
        assertThrows<BadRequestException> { service.submit(alice, req().copy(code = "x".repeat(70_000))) }

        val mine = service.submit(alice, req())
        // someone else's code is private: it looks like it does not exist
        assertThrows<NotFoundException> { service.get(Caller("bob"), mine.id) }
        assertThrows<NotFoundException> { service.get(alice, "missing") }
    }

    @Test
    fun `list mine filters by problem and only shows my own`() {
        service.submit(alice, req("a")); service.submit(alice, req("b"))
        service.submit(Caller("bob"), req("a"))
        assertEquals(2, service.listMine(alice, null).size)
        assertEquals(listOf("a"), service.listMine(alice, "a").map { it.problemSlug })
    }

    // ---- the HTTP adapters, against an unreachable service ----------------------------------

    private val dead = RestClient.builder().baseUrl("http://localhost:1").build() // nothing listens on port 1

    @Test
    fun `reporter gives up with FAILED when the target service is unreachable`() {
        val r = HttpSubmissionReporter(dead, dead, SubmissionProperties(reportAttempts = 2, reportRetryDelayMillis = 0))
        val report = r.reportToContest("c1", "alice", "a", true, NOW)
        assertEquals(ReportStatus.FAILED, report.status)
        assertTrue(report.detail!!.startsWith("gave up after 2 attempts"))
    }

    @Test
    fun `classifier refuses a contest submission when contest-service is unreachable, but not a normal one`() {
        val c = HttpSubmissionClassifier(dead, dead)
        assertThrows<ServiceUnavailableException> { c.classify("alice", "a", "c1") }
        // the daily challenge lookup degrades to NORMAL instead of blocking everyone
        assertEquals(SubmissionKind.NORMAL, c.classify("alice", "a", null).kind)
    }

    @Test
    fun `anonymous practice submissions are judged, never classified, reported or recorded`() {
        val dto = service.submit(Caller(null), req())
        queued.removeFirst().run()
        val done = service.get(Caller(null), dto.id)
        assertEquals(SubmissionKind.NORMAL, done.kind)
        assertEquals(Verdict.ACCEPTED, done.verdict)
        assertTrue(classifier.calls.isEmpty() && reporter.nothingReported() && activity.calls.isEmpty())
        // anyone holding the id can read an anonymous result; a user's own result stays private
        assertEquals(done.id, service.get(Caller("bob"), dto.id).id)
        val mine = service.submit(alice, req()).id
        assertThrows<NotFoundException> { service.get(Caller("bob"), mine) }
    }

    @Test
    fun `anonymous callers cannot submit into a contest`() {
        assertThrows<UnauthorizedException> { service.submit(Caller(null), req(contestId = "c1")) }
        assertTrue(queued.isEmpty())
    }

    @Test
    fun `an unknown problem is refused up front and a missing catalog is a 503`() {
        assertThrows<NotFoundException> { service.submit(alice, req(slug = "no-such-problem")) }
        catalog.down = true
        assertThrows<ServiceUnavailableException> { service.submit(alice, req()) }
        assertTrue(queued.isEmpty())
    }

    @Test
    fun `a logged in user's judged submission feeds their profile, our own failures do not`() {
        service.submit(alice, req()); queued.removeFirst().run()
        judge.outcome = { cases(CaseVerdict.WRONG_ANSWER) }
        service.submit(alice, req()); queued.removeFirst().run()
        judge.outcome = { error("judge down") }
        service.submit(alice, req()); queued.removeFirst().run()
        assertEquals(listOf("alice" to "Accepted", "alice" to "Wrong Answer"), activity.calls)
    }

    @Test
    fun `awaitJudged waits for the verdict and gives up after the timeout`() {
        val dto = service.submit(alice, req())
        assertEquals(null, service.awaitJudged(dto.id, 100))
        queued.removeFirst().run()
        assertEquals(Verdict.ACCEPTED, service.awaitJudged(dto.id, 100)!!.verdict)
    }

    @Test
    fun `statuses use the frontend's wording`() {
        assertEquals("Accepted", SubmissionService.statusOf(Verdict.ACCEPTED))
        assertEquals("Wrong Answer", SubmissionService.statusOf(Verdict.WRONG_ANSWER))
        assertEquals("Compilation Error", SubmissionService.statusOf(Verdict.COMPILE_ERROR))
        assertEquals("Time Limit Exceeded", SubmissionService.statusOf(Verdict.TIME_LIMIT_EXCEEDED))
    }
}

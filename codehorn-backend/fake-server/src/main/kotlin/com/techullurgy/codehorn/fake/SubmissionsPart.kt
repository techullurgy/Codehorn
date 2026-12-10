package com.techullurgy.codehorn.fake

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.*
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class CreateSubmissionRequest(val problemSlug: String = "", val language: String = "", val code: String = "", val contestId: String? = null)
data class CaseResultDto(val testcaseId: String, val verdict: CaseVerdict, val input: String, val expected: String, val actual: String, val stdout: String, val error: String? = null)
data class ReportDto(val status: ReportStatus, val detail: String? = null)
data class SubmissionDto(
    val id: String, val userId: String, val problemSlug: String, val language: Language, val code: String, val elapsedMillis: Long,
    val kind: SubmissionKind, val contestId: String?, val status: SubmissionStatus, val verdict: Verdict?, val compilationError: String?,
    val testcases: List<CaseResultDto>, val submittedAt: Instant, val judgedAt: Instant?, val report: ReportDto
)
data class FrontendSubmission(
    val id: String, val problemId: String, val problemTitle: String, val problemSlug: String, val language: String, val code: String,
    val status: String, val timestamp: Instant, val runtime: Double, val memory: Double, val compileError: String?,
    val failedTestCase: FailedCase?, val kind: SubmissionKind, val verdict: Verdict?, val contestId: String?, val passedCount: Int, val totalCount: Int
)

class Stored(
    val id: String, val userId: String, val problem: Problem, val language: Language, val code: String, val kind: SubmissionKind,
    val contestId: String?, val submittedAt: Instant, val judgement: Judgement, val queuedMillis: Long, val judgingMillis: Long,
    val report: ReportDto
) { var settled = false }

@Component
class Submissions(
    private val clock: FakeClock, private val settings: SettingsHolder, private val judge: FakeJudge, private val users: Users,
    private val daily: Daily, private val contests: Contests, private val problems: Problems
) : Resettable {
    private val store = ConcurrentHashMap<String, Stored>()
    override fun reset() = store.clear()

    /** Decides only what the submission is for; everything else is the judge's and the other modules' business. */
    private fun kindOf(userId: String, problem: Problem, contestId: String?): SubmissionKind {
        if (contestId != null) return contests.kindFor(userId, contestId, problem.slug)
        if (userId != "anonymous" && daily.isToday(problem.slug)) return SubmissionKind.DAILY_CHALLENGE
        return SubmissionKind.NORMAL
    }

    fun submit(p: Principal?, r: CreateSubmissionRequest): Stored {
        val s = settings.get()
        if (r.code.isBlank()) throw badRequest("EMPTY_CODE", "Code must not be empty")
        if (r.code.length > s.maxCodeLength) throw badRequest("CODE_TOO_LONG", "Code must be at most ${s.maxCodeLength} characters")
        val lang = parseLanguage(r.language)
        val problem = problems.find(r.problemSlug) ?: throw notFound("PROBLEM_NOT_FOUND", "Problem '${r.problemSlug}' not found")
        val userId = p?.userId ?: "anonymous"
        val kind = if (userId == "anonymous") SubmissionKind.NORMAL else kindOf(userId, problem, r.contestId)
        val cases = problem.testcases
        var j = if (lang !in s.supportedLanguages)
            Judgement(Verdict.INTERNAL_ERROR, emptyList(), "no driver for ${lang.name}", 0.0)
        else judge.judge(r.code, problem, cases)
        j = j.copy(cases = j.cases)
        val extra = judge.directives(r.code)["delay"]?.toLongOrNull() ?: 0
        val report = when {
            kind == SubmissionKind.NORMAL || kind == SubmissionKind.PAST_CONTEST -> ReportDto(ReportStatus.NOT_APPLICABLE)
            j.verdict == Verdict.COMPILE_ERROR || j.verdict == Verdict.INTERNAL_ERROR -> ReportDto(ReportStatus.SKIPPED, "not reportable")
            else -> when (judge.directives(r.code)["report"]?.uppercase()) {
                "FAILED" -> ReportDto(ReportStatus.FAILED, "reporting target unreachable")
                "REJECTED" -> ReportDto(ReportStatus.REJECTED, "target answered 409")
                else -> ReportDto(ReportStatus.REPORTED)
            }
        }
        val st = Stored(UUID.randomUUID().toString(), userId, problem, lang, r.code, kind, r.contestId.takeIf { kind == SubmissionKind.CONTEST || kind == SubmissionKind.PAST_CONTEST },
            clock.now(), j, s.queuedMillis + extra, s.judgingMillis, report)
        store[st.id] = st
        return st
    }

    fun find(id: String): Stored? = store[id]?.also { settle(it) }
    fun status(s: Stored): SubmissionStatus {
        val elapsed = clock.now().toEpochMilli() - s.submittedAt.toEpochMilli()
        return when { elapsed < s.queuedMillis -> SubmissionStatus.QUEUED; elapsed < s.queuedMillis + s.judgingMillis -> SubmissionStatus.JUDGING; else -> SubmissionStatus.JUDGED }
    }

    fun forUser(userId: String, slug: String?): List<Stored> =
        store.values.filter { it.userId == userId && (slug == null || it.problem.slug == slug) }.onEach { settle(it) }.sortedByDescending { it.submittedAt }

    /** Side effects (activity, points, daily completion, contest standings) happen once the verdict is out. */
    @Synchronized
    fun settle(s: Stored) {
        if (s.settled || status(s) != SubmissionStatus.JUDGED) return
        s.settled = true
        val judgedAt = s.submittedAt.plusMillis(s.queuedMillis + s.judgingMillis)
        val accepted = s.judgement.verdict == Verdict.ACCEPTED
        if (s.judgement.verdict == Verdict.INTERNAL_ERROR) return
        users.record(s.userId, UserSubmission(s.id, s.problem.id, s.problem.slug, s.problem.title, s.problem.difficulty, accepted,
            statusText(s.judgement.verdict), s.language.name.lowercase(), s.judgement.runtimeMillis, s.submittedAt))
        if (accepted && s.kind == SubmissionKind.DAILY_CHALLENGE) daily.complete(s.userId, s.problem.slug, s.submittedAt)
        if (s.kind == SubmissionKind.CONTEST && s.contestId != null) contests.record(s.contestId, s.userId, s.problem.slug, accepted, judgedAt)
    }

    fun dto(s: Stored): SubmissionDto {
        val st = status(s)
        val judged = st == SubmissionStatus.JUDGED
        val j = s.judgement
        return SubmissionDto(s.id, s.userId, s.problem.slug, s.language, s.code, if (judged) s.queuedMillis + s.judgingMillis else clock.now().toEpochMilli() - s.submittedAt.toEpochMilli(),
            s.kind, s.contestId, st, if (judged) j.verdict else null, if (judged && j.verdict == Verdict.COMPILE_ERROR) j.message else null,
            if (judged && j.verdict != Verdict.COMPILE_ERROR) j.cases.map { CaseResultDto(it.id, it.verdict, it.input, it.expected, it.actual, it.stdout, it.stderr.ifEmpty { null }) } else emptyList(),
            s.submittedAt, if (judged) s.submittedAt.plusMillis(s.queuedMillis + s.judgingMillis) else null, if (judged) s.report else ReportDto(ReportStatus.NOT_APPLICABLE))
    }

    fun frontend(s: Stored): FrontendSubmission {
        val j = s.judgement
        val first = j.cases.firstOrNull { it.verdict != CaseVerdict.ACCEPTED && it.verdict != CaseVerdict.NOT_EXECUTED }
        return FrontendSubmission(s.id, s.problem.id, s.problem.title, s.problem.slug, s.language.name.lowercase(), s.code, statusText(j.verdict),
            s.submittedAt, j.runtimeMillis, 0.0, if (j.verdict == Verdict.COMPILE_ERROR) j.message else first?.stderr?.ifEmpty { null },
            first?.let { FailedCase(it.input, it.expected, it.actual, it.stdout.ifEmpty { null }) }, s.kind, j.verdict, s.contestId,
            j.cases.count { it.verdict == CaseVerdict.ACCEPTED }, j.cases.size)
    }
}

@RestController
class SubmissionsController(private val subs: Submissions, private val settings: SettingsHolder, private val clock: FakeClock) {
    /** Waits for the verdict, like the real gateway-facing endpoint. */
    @PostMapping("/api/submit")
    fun submit(@RequestBody r: CreateSubmissionRequest, req: HttpServletRequest): ResponseEntity<Any> {
        val s = subs.submit(req.principal(), r)
        val waitMillis = s.queuedMillis + s.judgingMillis + settings.get().judgeLatencyMillis
        if (waitMillis > settings.get().syncWaitMillis) {
            Thread.sleep(minOf(settings.get().judgeLatencyMillis, 2000))
            throw ApiException(HttpStatus.GATEWAY_TIMEOUT, "STILL_JUDGING", "Still judging, check the submission later", s.id)
        }
        Thread.sleep(minOf(waitMillis, 30_000))
        subs.settle(s)
        if (s.judgement.verdict == Verdict.INTERNAL_ERROR)
            throw ApiException(HttpStatus.BAD_GATEWAY, "JUDGING_FAILED", "Could not judge this submission: ${s.judgement.message}", s.id)
        return ResponseEntity.ok(subs.frontend(s))
    }

    @PostMapping("/api/submissions")
    fun create(@RequestBody r: CreateSubmissionRequest, req: HttpServletRequest): ResponseEntity<SubmissionDto> =
        ResponseEntity.status(HttpStatus.ACCEPTED).body(subs.dto(subs.submit(req.principal(), r)))

    @GetMapping("/api/submissions/{id}")
    fun get(@PathVariable id: String): SubmissionDto = subs.find(id)?.let(subs::dto) ?: throw notFound("SUBMISSION_NOT_FOUND", "Submission $id not found")

    @GetMapping("/api/submissions")
    fun list(@RequestParam(required = false) problemSlug: String?, req: HttpServletRequest): List<SubmissionDto> =
        subs.forUser(req.requireUser().userId, problemSlug).map(subs::dto)
}

package com.techullurgy.codehorn.problem_submission.controllers

import com.techullurgy.codehorn.problem_submission.config.SubmissionProperties
import com.techullurgy.codehorn.problem_submission.domain.CaseVerdict
import com.techullurgy.codehorn.problem_submission.domain.SubmissionKind
import com.techullurgy.codehorn.problem_submission.domain.Verdict
import com.techullurgy.codehorn.problem_submission.web.ErrorResponse
import java.time.Instant
import com.techullurgy.codehorn.problem_submission.dto.CreateSubmissionRequest
import com.techullurgy.codehorn.problem_submission.dto.SubmissionDto
import com.techullurgy.codehorn.problem_submission.service.SubmissionService
import com.techullurgy.codehorn.problem_submission.web.Caller
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/**
 * Reachable at `/`, `/submissions` and `/api/submissions` (the gateway strips the leading `/problem-submission`
 * segment, so the public URL is e.g. `POST /problem-submission`).
 */
@RestController
@RequestMapping("", "/submissions", "/api/submissions")
class SubmissionController(private val service: SubmissionService) {

    /** Returns 202 right away; poll `GET /{id}` until `status` is JUDGED. */
    @PostMapping("", "/")
    fun submit(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestBody request: CreateSubmissionRequest
    ): ResponseEntity<SubmissionDto> =
        ResponseEntity.status(HttpStatus.ACCEPTED).body(service.submit(Caller.of(userId), request))

    @GetMapping("/{id}")
    fun get(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable id: String
    ): SubmissionDto = service.get(Caller.of(userId), id)

    @GetMapping("", "/")
    fun mine(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestParam(required = false) problemSlug: String?
    ): List<SubmissionDto> = service.listMine(Caller.of(userId), problemSlug)
}

/** What the frontend's `Submission` looks like (plus `kind`, `verdict` and `contestId`, which the UI may use). */
data class FrontendSubmission(
    val id: String,
    val problemId: String,
    val problemTitle: String,
    val problemSlug: String,
    val language: String,
    val code: String,
    val status: String,
    val timestamp: Instant,
    val runtime: Long,
    val memory: Double,
    val compileError: String? = null,
    val failedTestCase: FrontendFailedTestCase? = null,
    val kind: SubmissionKind,
    val verdict: Verdict?,
    val contestId: String? = null,
    val passedCount: Int = 0,
    val totalCount: Int = 0
)

data class FrontendFailedTestCase(val input: String, val expected: String, val actual: String, val stdout: String? = null)

/**
 * The "Submit" button. Unlike `POST /submissions` it waits for the verdict and answers with it, in the shape the frontend
 * already uses. Works without a login (practice only); with a token, contest and daily challenge rules apply.
 */
@RestController
@RequestMapping("/api/submit", "/submit")
class SubmitController(private val service: SubmissionService, private val props: SubmissionProperties) {

    @PostMapping("", "/")
    fun submit(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestBody request: CreateSubmissionRequest
    ): ResponseEntity<Any> {
        val queued = service.enqueue(Caller.of(userId), request)
        val judged = service.awaitJudged(queued.id, props.syncWaitMillis)
            ?: return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).body(
                ErrorResponse("STILL_JUDGING", "Judging takes longer than expected; poll GET /api/submissions/${queued.id}", id = queued.id)
            )
        if (judged.verdict == Verdict.INTERNAL_ERROR) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(
                ErrorResponse("JUDGING_FAILED", "Could not judge this submission: ${judged.internalError ?: "unknown error"}", id = judged.id)
            )
        }
        val problem = service.problem(judged.problemSlug)
        val failed = judged.cases.firstOrNull { it.verdict != CaseVerdict.ACCEPTED }
        return ResponseEntity.ok(
            FrontendSubmission(
                id = judged.id,
                problemId = problem?.id ?: judged.problemSlug,
                problemTitle = problem?.title ?: judged.problemSlug,
                problemSlug = judged.problemSlug,
                language = judged.language.name.lowercase(),
                code = judged.code,
                status = SubmissionService.statusOf(judged.verdict!!),
                timestamp = judged.submittedAt,
                runtime = judged.elapsedMillis,
                memory = 0.0,
                compileError = judged.compilationError ?: failed?.error?.takeIf { judged.verdict == Verdict.RUNTIME_ERROR },
                failedTestCase = failed?.let { FrontendFailedTestCase(it.input, it.expected, it.actual, it.stdout.ifBlank { null }) },
                kind = judged.kind,
                verdict = judged.verdict,
                contestId = judged.contestId,
                passedCount = judged.cases.count { it.verdict == CaseVerdict.ACCEPTED },
                totalCount = judged.cases.size
            )
        )
    }
}

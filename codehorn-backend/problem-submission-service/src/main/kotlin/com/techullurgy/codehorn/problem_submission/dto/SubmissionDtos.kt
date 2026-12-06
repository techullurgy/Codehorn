package com.techullurgy.codehorn.problem_submission.dto

import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.problem_submission.domain.*
import java.time.Instant

data class CreateSubmissionRequest(
    val problemSlug: String,
    val language: Language,
    val code: String,
    /** Set when the problem was opened from a contest (the UI flags those problems as "contest"). */
    val contestId: String? = null
)

data class ReportDto(val status: ReportStatus, val detail: String?)

data class SubmissionDto(
    val id: String,
    val userId: String,
    val problemSlug: String,
    val language: Language,
    val code: String,
    /** How long judging took in milliseconds. */
    val elapsedMillis: Long,
    /** DAILY_CHALLENGE | CONTEST | PAST_CONTEST | NORMAL */
    val kind: SubmissionKind,
    val contestId: String?,
    val status: SubmissionStatus,
    val verdict: Verdict?,
    val compilationError: String?,
    val testcases: List<CaseResult>,
    val submittedAt: Instant,
    val judgedAt: Instant?,
    /** What contest-service (CONTEST) or daily-challenge-service (DAILY_CHALLENGE) did with the result. */
    val report: ReportDto
) {
    companion object {
        fun from(s: Submission) = SubmissionDto(
            id = s.id,
            userId = s.userId,
            problemSlug = s.problemSlug,
            language = s.language,
            code = s.code,
            elapsedMillis = s.elapsedMillis,
            kind = s.kind,
            contestId = s.contestId,
            status = s.status,
            verdict = s.verdict,
            compilationError = s.compilationError,
            testcases = s.cases,
            submittedAt = s.submittedAt,
            judgedAt = s.judgedAt,
            report = ReportDto(s.report.status, s.report.detail)
        )
    }
}

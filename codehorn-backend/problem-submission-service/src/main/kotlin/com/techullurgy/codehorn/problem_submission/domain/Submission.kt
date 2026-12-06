package com.techullurgy.codehorn.problem_submission.domain

import com.techullurgy.codehorn.common.models.Language
import java.time.Instant

enum class SubmissionStatus { QUEUED, JUDGING, JUDGED }

/**
 * What a submission is for. Decided once, when it is submitted:
 *  - CONTEST: made from a contest that is live right now (user registered) -> scored on the contest leaderboard
 *  - PAST_CONTEST: made from a contest that has ended (practice) -> judged, never scored
 *  - DAILY_CHALLENGE: the problem is today's daily challenge -> counts for streak and points
 *  - NORMAL: everything else
 */
enum class SubmissionKind { DAILY_CHALLENGE, CONTEST, PAST_CONTEST, NORMAL }

enum class Verdict {
    ACCEPTED, WRONG_ANSWER, COMPILE_ERROR, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED,

    /** Our side failed (judge unreachable, testcase not executed...). Never held against the user. */
    INTERNAL_ERROR
}

enum class CaseVerdict { ACCEPTED, WRONG_ANSWER, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, NOT_EXECUTED }

data class CaseResult(
    val testcaseId: String,
    val verdict: CaseVerdict,
    /** One value per line. Only for the user's own result, e.g. to show the failing testcase. */
    val input: String = "",
    val expected: String = "",
    val actual: String = "",
    val stdout: String = "",
    val error: String? = null
)

enum class ReportStatus {
    /** This kind of submission is not reported anywhere (normal, past contest, or nothing to count). */
    NOT_APPLICABLE,

    /** The verdict is not something the target should see (compile / internal errors in a contest). */
    SKIPPED,
    REPORTED,

    /** The target answered with a 4xx. Not retried. */
    REJECTED,

    /** The target could not be reached (after retries) or answered 5xx. */
    FAILED
}

data class Report(val status: ReportStatus, val detail: String? = null) {
    companion object {
        val NOT_APPLICABLE = Report(ReportStatus.NOT_APPLICABLE)
    }
}

data class Submission(
    val id: String,
    val userId: String,
    val problemSlug: String,
    val language: Language,
    val code: String,
    val kind: SubmissionKind,
    /** Set for CONTEST and PAST_CONTEST. */
    val contestId: String?,
    val submittedAt: Instant,
    val status: SubmissionStatus = SubmissionStatus.QUEUED,
    val verdict: Verdict? = null,
    val compilationError: String? = null,
    val cases: List<CaseResult> = emptyList(),
    /** How long judging took (compile + containers), milliseconds. */
    val elapsedMillis: Long = 0,
    /** Why the verdict is INTERNAL_ERROR. */
    val internalError: String? = null,
    val judgedAt: Instant? = null,
    /** What the service for this [kind] (contest-service or daily-challenge-service) did with the result. */
    val report: Report = Report.NOT_APPLICABLE
)

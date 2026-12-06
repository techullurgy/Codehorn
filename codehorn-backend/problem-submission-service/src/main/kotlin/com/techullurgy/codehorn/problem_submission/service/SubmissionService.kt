package com.techullurgy.codehorn.problem_submission.service

import com.techullurgy.codehorn.problem_submission.classify.SubmissionClassifier
import com.techullurgy.codehorn.problem_submission.config.SubmissionProperties
import com.techullurgy.codehorn.problem_submission.data.SubmissionRepository
import com.techullurgy.codehorn.problem_submission.domain.*
import com.techullurgy.codehorn.problem_submission.dto.CreateSubmissionRequest
import com.techullurgy.codehorn.problem_submission.dto.SubmissionDto
import com.techullurgy.codehorn.problem_submission.judge.CodeJudge
import com.techullurgy.codehorn.problem_submission.judge.JudgeOutcome
import com.techullurgy.codehorn.problem_submission.judge.JudgeRequest
import com.techullurgy.codehorn.problem_submission.reporting.SubmissionReporter
import com.techullurgy.codehorn.problem_submission.web.*
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Service
import java.time.Clock
import java.util.UUID
import java.util.concurrent.Executor

/**
 * Accepts a submission, decides what it is for (daily challenge / contest / past contest / normal), judges it in the
 * background and reports the result to the one service that cares:
 *  - CONTEST         -> contest-service (accepted or a definite failure; compile errors and our own errors are
 *                       not held against the user, so they are not reported)
 *  - DAILY_CHALLENGE -> daily-challenge-service (accepted solves only)
 *  - PAST_CONTEST, NORMAL -> nobody
 * Scoring, streaks and leaderboards stay in those services; this one only routes.
 */
@Service
class SubmissionService(
    private val repository: SubmissionRepository,
    private val classifier: SubmissionClassifier,
    private val judge: CodeJudge,
    private val reporter: SubmissionReporter,
    private val props: SubmissionProperties,
    private val clock: Clock,
    @Qualifier("submissionExecutor") private val executor: Executor
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun submit(caller: Caller, request: CreateSubmissionRequest): SubmissionDto {
        val userId = caller.requireUser()
        if (request.problemSlug.isBlank()) throw BadRequestException("INVALID_PROBLEM", "problemSlug must not be blank")
        if (request.code.isBlank()) throw BadRequestException("EMPTY_CODE", "code must not be blank")
        if (request.code.length > props.maxCodeLength) {
            throw BadRequestException("CODE_TOO_LONG", "code is longer than ${props.maxCodeLength} characters")
        }

        val problemSlug = request.problemSlug.trim()
        // Decide first: a submission that is not allowed (contest not live, not registered...) is refused before any judging.
        val classification = classifier.classify(userId, problemSlug, request.contestId?.trim()?.takeIf { it.isNotEmpty() })

        val submission = repository.save(
            Submission(
                id = UUID.randomUUID().toString(),
                userId = userId,
                problemSlug = problemSlug,
                language = request.language,
                code = request.code,
                kind = classification.kind,
                contestId = classification.contestId,
                submittedAt = clock.instant()
            )
        )
        executor.execute { process(submission.id) }
        return SubmissionDto.from(submission)
    }

    fun get(caller: Caller, id: String): SubmissionDto {
        val userId = caller.requireUser()
        val submission = repository.findById(id) ?: throw NotFoundException("SUBMISSION_NOT_FOUND", "Submission $id not found")
        // Someone else's code is private; answer like it does not exist.
        if (submission.userId != userId) {
            throw NotFoundException("SUBMISSION_NOT_FOUND", "Submission $id not found")
        }
        return SubmissionDto.from(submission)
    }

    fun listMine(caller: Caller, problemSlug: String?): List<SubmissionDto> =
        repository.findByUser(caller.requireUser(), problemSlug?.takeIf { it.isNotBlank() }).map(SubmissionDto::from)

    // ---- background work --------------------------------------------------------------------

    internal fun process(id: String) {
        var current = repository.findById(id) ?: return
        current = repository.save(current.copy(status = SubmissionStatus.JUDGING))

        val judged = try {
            applyJudgement(current)
        } catch (e: Exception) {
            log.error("Judging submission {} failed", id, e)
            current.copy(verdict = Verdict.INTERNAL_ERROR)
        }.copy(status = SubmissionStatus.JUDGED, judgedAt = clock.instant())

        // Persist the verdict first so users see it even while reporting is still retrying.
        var saved = repository.save(judged)

        saved = repository.save(saved.copy(report = report(saved)))
        log.info("Submission {} ({}) judged: {} (report={})", id, saved.kind, saved.verdict, saved.report.status)
    }

    private fun applyJudgement(s: Submission): Submission =
        when (val outcome = judge.judge(JudgeRequest(s.id, s.problemSlug, s.language, s.code))) {
            is JudgeOutcome.CompilationError ->
                s.copy(verdict = Verdict.COMPILE_ERROR, compilationError = outcome.message)
            is JudgeOutcome.Executed ->
                s.copy(verdict = overallVerdict(outcome.cases), cases = outcome.cases)
        }

    /** Routes the result by kind. */
    private fun report(s: Submission): Report = when (s.kind) {
        SubmissionKind.CONTEST -> reportToContest(s)
        SubmissionKind.DAILY_CHALLENGE -> reportToDailyChallenge(s)
        SubmissionKind.PAST_CONTEST, SubmissionKind.NORMAL -> Report.NOT_APPLICABLE
    }

    private fun reportToContest(s: Submission): Report {
        val contestId = s.contestId ?: return Report.NOT_APPLICABLE
        val accepted = when (s.verdict) {
            Verdict.ACCEPTED -> true
            Verdict.WRONG_ANSWER, Verdict.RUNTIME_ERROR, Verdict.TIME_LIMIT_EXCEEDED, Verdict.MEMORY_LIMIT_EXCEEDED -> false
            else -> return Report(ReportStatus.SKIPPED, "${s.verdict} is not counted in contests")
        }
        return reporter.reportToContest(contestId, s.userId, s.problemSlug, accepted, s.submittedAt)
    }

    private fun reportToDailyChallenge(s: Submission): Report =
        if (s.verdict == Verdict.ACCEPTED) {
            reporter.reportToDailyChallenge(s.userId, s.problemSlug, true, s.submittedAt)
        } else Report.NOT_APPLICABLE

    companion object {
        /**
         * First definite failure (lowest testcase id) decides. NOT_EXECUTED cases only matter when nothing definite
         * failed: then we could not judge properly, which is our fault.
         */
        fun overallVerdict(cases: List<CaseResult>): Verdict {
            if (cases.isEmpty()) return Verdict.INTERNAL_ERROR
            val ordered = cases.sortedWith(compareBy({ it.testcaseId.toIntOrNull() ?: Int.MAX_VALUE }, { it.testcaseId }))
            ordered.firstOrNull { it.verdict !in setOf(CaseVerdict.ACCEPTED, CaseVerdict.NOT_EXECUTED) }?.let {
                return when (it.verdict) {
                    CaseVerdict.WRONG_ANSWER -> Verdict.WRONG_ANSWER
                    CaseVerdict.RUNTIME_ERROR -> Verdict.RUNTIME_ERROR
                    CaseVerdict.TIME_LIMIT_EXCEEDED -> Verdict.TIME_LIMIT_EXCEEDED
                    CaseVerdict.MEMORY_LIMIT_EXCEEDED -> Verdict.MEMORY_LIMIT_EXCEEDED
                    else -> Verdict.INTERNAL_ERROR
                }
            }
            return if (ordered.any { it.verdict == CaseVerdict.NOT_EXECUTED }) Verdict.INTERNAL_ERROR else Verdict.ACCEPTED
        }
    }
}

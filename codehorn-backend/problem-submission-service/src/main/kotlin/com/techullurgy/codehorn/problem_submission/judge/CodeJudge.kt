package com.techullurgy.codehorn.problem_submission.judge

import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.common.responses.LanguageExecutionResponse
import com.techullurgy.codehorn.problem_submission.config.SubmissionProperties
import com.techullurgy.codehorn.problem_submission.domain.CaseResult
import com.techullurgy.codehorn.problem_submission.domain.CaseVerdict
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

data class JudgeRequest(val executionId: String, val problemSlug: String, val language: Language, val userCode: String)

sealed interface JudgeOutcome {
    data class CompilationError(val message: String) : JudgeOutcome
    data class Executed(val cases: List<CaseResult>, val elapsedMillis: Long = 0) : JudgeOutcome
}

/** Runs the user's code against ALL testcases of a problem. */
interface CodeJudge {
    fun judge(request: JudgeRequest): JudgeOutcome
}

/**
 * Calls code-execution-service: `POST /internal/executions/full`
 *
 *     request : { executionId, problemId, language, userCode }
 *     response: { compilationError: string|null, testcases: [{ testcaseId, verdict }] }
 *
 * `verdict` is one of ACCEPTED, WRONG_ANSWER, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, NOT_EXECUTED.
 */
@Component
class HttpCodeJudge(
    @Qualifier("judgeRestClient") private val client: RestClient,
    @Suppress("unused") private val props: SubmissionProperties
) : CodeJudge {
    override fun judge(request: JudgeRequest): JudgeOutcome {
        val response = client.post()
            .uri("/internal/executions/full")
            .body(
                mapOf(
                    "executionId" to request.executionId,
                    "problemId" to request.problemSlug,
                    "language" to request.language.name,
                    "userCode" to request.userCode
                )
            )
            .retrieve()
            .body(LanguageExecutionResponse::class.java)
            ?: error("code-execution-service returned an empty body")

        response.compilationError?.let { return JudgeOutcome.CompilationError(it) }
        return JudgeOutcome.Executed(
            response.testcases.map {
                CaseResult(
                    it.testcaseId, CaseVerdict.valueOf(it.verdict.name), it.input, it.expected, it.actual,
                    it.stdout, it.error ?: it.stderr.takeIf { e -> e.isNotBlank() }
                )
            },
            response.elapsedMillis
        )
    }
}

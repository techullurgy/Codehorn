package com.techullurgy.codehorn.problem_submission.judge

import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.problem_submission.config.SubmissionProperties
import com.techullurgy.codehorn.problem_submission.domain.CaseResult
import com.techullurgy.codehorn.problem_submission.domain.CaseVerdict
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

data class JudgeRequest(val executionId: String, val problemSlug: String, val language: Language, val userCode: String)

sealed interface JudgeOutcome {
    data class CompilationError(val message: String) : JudgeOutcome
    data class Executed(val cases: List<CaseResult>) : JudgeOutcome
}

/** Runs the user's code against ALL testcases of a problem. */
interface CodeJudge {
    fun judge(request: JudgeRequest): JudgeOutcome
}

/**
 * Calls code-execution-service: `POST /executions/full`
 *
 *     request : { executionId, problemId, language, userCode }
 *     response: { compilationError: string|null, testcases: [{ testcaseId, verdict }] }
 *
 * `verdict` is one of ACCEPTED, WRONG_ANSWER, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, NOT_EXECUTED.
 * NOTE: code-execution-service does not expose this endpoint yet, see this service's README.
 */
@Component
class HttpCodeJudge(
    @Qualifier("judgeRestClient") private val client: RestClient,
    @Suppress("unused") private val props: SubmissionProperties
) : CodeJudge {
    override fun judge(request: JudgeRequest): JudgeOutcome {
        val response = client.post()
            .uri("/executions/full")
            .body(
                mapOf(
                    "executionId" to request.executionId,
                    "problemId" to request.problemSlug,
                    "language" to request.language.name,
                    "userCode" to request.userCode
                )
            )
            .retrieve()
            .body(Map::class.java)
            ?: error("code-execution-service returned an empty body")

        (response["compilationError"] as? String)?.let { return JudgeOutcome.CompilationError(it) }
        val cases = (response["testcases"] as? List<*>).orEmpty().map {
            val case = it as Map<*, *>
            CaseResult(case["testcaseId"].toString(), CaseVerdict.valueOf(case["verdict"].toString()))
        }
        return JudgeOutcome.Executed(cases)
    }
}

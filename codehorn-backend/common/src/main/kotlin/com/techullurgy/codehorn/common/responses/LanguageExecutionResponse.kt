package com.techullurgy.codehorn.common.responses

import com.techullurgy.codehorn.common.models.ExecutionResult
import com.techullurgy.codehorn.common.models.ExecutionVerdict

enum class TestcaseVerdict { ACCEPTED, WRONG_ANSWER, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, NOT_EXECUTED }

data class TestcaseOutcome(
    val testcaseId: String,
    val verdict: TestcaseVerdict,
    val expected: String = "",
    val actual: String = "",
    val stdout: String = "",
    val stderr: String = "",
    /** The input of the testcase, one value per line. Filled in by code-execution-service. */
    val input: String = "",
    /** The error output for RUNTIME_ERROR. */
    val error: String? = null
)

/**
 * What the language execution services (and code-execution-service) answer with.
 * Plain JSON on purpose: the sealed [ExecutionResult] hierarchy has no JSON type tag, so it cannot cross the wire.
 *
 * Either [compilationError] is set (nothing ran), or [testcases] has one outcome per testcase.
 */
data class LanguageExecutionResponse(
    val compilationError: String? = null,
    val testcases: List<TestcaseOutcome> = emptyList(),
    /** Wall time of the whole run in milliseconds (compile + containers). Filled in by code-execution-service. */
    val elapsedMillis: Long = 0
)

fun Set<ExecutionResult>.toLanguageResponse(): LanguageExecutionResponse {
    filterIsInstance<ExecutionResult.CompilationError>().firstOrNull()?.let {
        return LanguageExecutionResponse(compilationError = it.error.ifBlank { "Compilation failed" })
    }
    val outcomes = mapNotNull { result ->
        when (result) {
            is ExecutionResult.Verdict -> TestcaseOutcome(
                testcaseId = result.testcaseId,
                verdict = when (result.verdict) {
                    ExecutionVerdict.Accepted -> TestcaseVerdict.ACCEPTED
                    ExecutionVerdict.WrongAnswer -> TestcaseVerdict.WRONG_ANSWER
                    is ExecutionVerdict.RuntimeError -> TestcaseVerdict.RUNTIME_ERROR
                    ExecutionVerdict.TimeLimitExceeded -> TestcaseVerdict.TIME_LIMIT_EXCEEDED
                    ExecutionVerdict.MemoryLimitExceeded -> TestcaseVerdict.MEMORY_LIMIT_EXCEEDED
                    ExecutionVerdict.NotExecuted -> TestcaseVerdict.NOT_EXECUTED
                },
                expected = result.expected,
                actual = result.actual,
                stdout = result.stdout,
                stderr = result.stderr,
                error = (result.verdict as? ExecutionVerdict.RuntimeError)?.error
            )
            is ExecutionResult.NonExecutedVerdict -> TestcaseOutcome(result.testcaseId, TestcaseVerdict.NOT_EXECUTED)
            is ExecutionResult.CompilationError -> null
        }
    }
    return LanguageExecutionResponse(testcases = outcomes.sortedBy { it.testcaseId })
}

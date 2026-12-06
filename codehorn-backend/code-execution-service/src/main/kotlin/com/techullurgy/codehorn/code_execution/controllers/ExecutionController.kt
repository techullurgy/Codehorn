package com.techullurgy.codehorn.code_execution.controllers

import com.techullurgy.codehorn.code_execution.services.CodeExecutionService
import com.techullurgy.codehorn.code_execution.web.ExecutionException
import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.common.responses.LanguageExecutionResponse
import com.techullurgy.codehorn.common.responses.TestcaseVerdict
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class ExecuteRequest(
    /** Problem slug (or id). */
    val problemId: String,
    val language: Language,
    val userCode: String,
    val executionId: String? = null
) {
    fun validate() {
        if (problemId.isBlank()) throw ExecutionException(HttpStatus.BAD_REQUEST, "INVALID_PROBLEM", "problemId must not be blank")
        if (userCode.isBlank()) throw ExecutionException(HttpStatus.BAD_REQUEST, "EMPTY_CODE", "userCode must not be blank")
    }
}

/** Public: the "Run" button. Sample testcases only, so hidden testcases never leave the platform. */
@RestController
@RequestMapping("/executions", "/api/executions")
class ExecutionController(private val service: CodeExecutionService) {

    /** The "Run" button: sample testcases or the ones the user typed. Nothing is stored, nothing is scored. */
    @PostMapping("/run")
    fun run(@RequestBody request: RunRequest): RunResult {
        if (request.problemSlug.isBlank()) throw ExecutionException(HttpStatus.BAD_REQUEST, "INVALID_PROBLEM", "problemSlug must not be blank")
        if (request.code.isBlank()) throw ExecutionException(HttpStatus.BAD_REQUEST, "EMPTY_CODE", "code must not be blank")
        val language = parseLanguage(request.language)
        val response = if (request.customTestcases.isNullOrBlank())
            service.executeForSampleTestcases(request.problemSlug.trim(), language, request.code, null)
        else
            service.executeForCustomTestcases(request.problemSlug.trim(), language, request.code, null, request.customTestcases)
        return RunResults.from(response)
    }

    @PostMapping("/sample")
    fun sample(@RequestBody request: ExecuteRequest): LanguageExecutionResponse {
        request.validate()
        return service.executeForSampleTestcases(request.problemId, request.language, request.userCode, request.executionId)
    }
}

/** What the frontend's "Run" button sends. */
data class RunRequest(
    val problemSlug: String,
    /** `javascript`, `python`, `java`, `cpp` (any case). */
    val language: String,
    val code: String,
    /** Optional. Testcases separated by a `---` line, one JSON value per line. Empty: the sample testcases. */
    val customTestcases: String? = null
)

/** What the frontend's `ExecutionResult` looks like. */
data class RunResult(
    val status: String,
    val runtime: Long,
    val memory: Double,
    val stdout: String? = null,
    val errorMessage: String? = null,
    val passedCount: Int,
    val totalCount: Int,
    val failedTestCase: FailedTestCase? = null,
    /** Every testcase that ran, in order. */
    val results: List<RunCaseResult> = emptyList()
)

/** One testcase of a run. */
data class RunCaseResult(
    val id: String,
    val verdict: String,
    val input: String,
    val expected: String,
    val actual: String,
    val stdout: String,
    val stderr: String
)

data class FailedTestCase(val input: String, val expected: String, val actual: String, val stdout: String? = null)

/**
 * Service-to-service API for problem-submission-service. The answer contains expected / actual output of the hidden
 * testcases, so this must NOT be routed by the gateway.
 */
@RestController
@RequestMapping("/internal/executions", "/api/internal/executions")
class InternalExecutionController(private val service: CodeExecutionService) {

    @PostMapping("/full")
    fun full(@RequestBody request: ExecuteRequest): LanguageExecutionResponse {
        request.validate()
        return service.executeForFullTestcases(request.problemId, request.language, request.userCode, request.executionId)
    }
}

fun parseLanguage(value: String): Language =
    Language.entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
        ?: throw ExecutionException(HttpStatus.BAD_REQUEST, "UNKNOWN_LANGUAGE", "Unknown language '$value'")

object RunResults {
    fun statusOf(verdict: TestcaseVerdict): String = when (verdict) {
        TestcaseVerdict.ACCEPTED -> "Accepted"
        TestcaseVerdict.WRONG_ANSWER -> "Wrong Answer"
        TestcaseVerdict.TIME_LIMIT_EXCEEDED -> "Time Limit Exceeded"
        TestcaseVerdict.MEMORY_LIMIT_EXCEEDED -> "Memory Limit Exceeded"
        TestcaseVerdict.RUNTIME_ERROR, TestcaseVerdict.NOT_EXECUTED -> "Runtime Error"
    }

    fun from(response: LanguageExecutionResponse): RunResult {
        response.compilationError?.let {
            return RunResult("Compilation Error", response.elapsedMillis, 0.0, errorMessage = it, passedCount = 0, totalCount = 0)
        }
        val cases = response.testcases
        val results = cases.map {
            RunCaseResult(it.testcaseId, statusOf(it.verdict), it.input, it.expected, it.actual, it.stdout, it.error ?: it.stderr)
        }
        val failed = cases.firstOrNull { it.verdict != TestcaseVerdict.ACCEPTED }
        val passed = cases.count { it.verdict == TestcaseVerdict.ACCEPTED }
        if (failed == null) {
            return RunResult("Accepted", response.elapsedMillis, 0.0, stdout = cases.joinToString("\n") { it.stdout }.ifBlank { null },
                passedCount = passed, totalCount = cases.size, results = results)
        }
        return RunResult(
            status = statusOf(failed.verdict),
            runtime = response.elapsedMillis,
            memory = 0.0,
            stdout = failed.stdout.ifBlank { null },
            errorMessage = (failed.error ?: failed.stderr).takeIf { failed.verdict == TestcaseVerdict.RUNTIME_ERROR && it.isNotBlank() }
                ?: "Testcase ${failed.testcaseId} was not executed".takeIf { failed.verdict == TestcaseVerdict.NOT_EXECUTED },
            passedCount = passed,
            totalCount = cases.size,
            failedTestCase = FailedTestCase(failed.input, failed.expected, failed.actual, failed.stdout.ifBlank { null }),
            results = results
        )
    }
}

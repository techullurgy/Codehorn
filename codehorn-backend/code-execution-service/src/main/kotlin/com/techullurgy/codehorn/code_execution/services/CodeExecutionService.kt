package com.techullurgy.codehorn.code_execution.services

import com.techullurgy.codehorn.code_execution.services.clients.LanguageRunner
import com.techullurgy.codehorn.code_execution.services.clients.ProblemsSource
import com.techullurgy.codehorn.code_execution.web.ExecutionException
import com.techullurgy.codehorn.common.code.execution.parsers.CodehornTestcaseParserStrategy
import com.techullurgy.codehorn.common.code.execution.parsers.TestcaseInputNotValidException
import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.common.models.ProblemTestcase
import com.techullurgy.codehorn.common.responses.ProblemForExecutionResponse
import org.springframework.http.HttpStatus
import com.techullurgy.codehorn.common.requests.ExecutionRequest
import com.techullurgy.codehorn.common.responses.LanguageExecutionResponse
import org.springframework.stereotype.Service
import java.util.UUID

/**
 * Judges user code: asks problems-service for the problem's testcases + reference solution + driver, builds one
 * source file around the user's code and has the language's execution service run it.
 */
@Service
class CodeExecutionService(
    private val problems: ProblemsSource,
    private val languages: LanguageRunner
) {
    private val parser = CodehornTestcaseParserStrategy()

    /** Runs against the sample testcases only (the "Run" button). */
    fun executeForSampleTestcases(problemRef: String, language: Language, userCode: String, executionId: String?) =
        execute(problemRef, language, userCode, executionId, full = false, custom = null)

    /** Runs against all testcases (a submission). */
    fun executeForFullTestcases(problemRef: String, language: Language, userCode: String, executionId: String?) =
        execute(problemRef, language, userCode, executionId, full = true, custom = null)

    /**
     * Runs against testcases the user typed in. [custom] is raw text: testcases separated by a line with `---`, each
     * testcase one value per line (JSON), exactly like the `input` of a problem's testcases. The expected output
     * comes from the reference solution.
     */
    fun executeForCustomTestcases(problemRef: String, language: Language, userCode: String, executionId: String?, custom: String) =
        execute(problemRef, language, userCode, executionId, full = false, custom = custom)

    private fun execute(
        problemRef: String, language: Language, userCode: String, executionId: String?, full: Boolean, custom: String?
    ): LanguageExecutionResponse {
        val problem = problems.getProblemForExecution(problemRef, language, full)
        val harness = LanguageTemplates.of(language)

        val testcases = if (custom == null) problem.testcases else customTestcases(problem, custom)

        val fileContent = FileContentBuilder.build(
            imports = listOf(harness.imports, problem.metadata.imports).filter { it.isNotBlank() }.joinToString("\n"),
            utils = harness.utils + "\n" + problem.metadata.utils,
            solution = problem.metadata.solution,
            main = problem.metadata.main,
            userCode = userCode
        )

        val started = System.nanoTime()
        val response = languages.execute(
            language,
            ExecutionRequest(executionId ?: UUID.randomUUID().toString(), fileContent, testcases)
        )
        val inputs = testcases.associate { it.id to it.inputs.joinToString("\n") }
        return response.copy(
            elapsedMillis = (System.nanoTime() - started) / 1_000_000,
            testcases = response.testcases.map { it.copy(input = inputs[it.testcaseId].orEmpty()) }
        )
    }

    private fun customTestcases(problem: ProblemForExecutionResponse, raw: String): List<ProblemTestcase> {
        val template = problem.testcases.firstOrNull()
            ?: throw ExecutionException(HttpStatus.UNPROCESSABLE_ENTITY, "NO_TESTCASES", "Problem ${problem.problemId} has no testcases to take the input format from")
        val cases = raw.replace("\r\n", "\n").split(Regex("(?m)^\\s*---\\s*$")).map { it.trim() }.filter { it.isNotEmpty() }
        if (cases.isEmpty()) return problem.testcases
        if (cases.size > MAX_CUSTOM_TESTCASES) {
            throw ExecutionException(HttpStatus.BAD_REQUEST, "TOO_MANY_TESTCASES", "At most $MAX_CUSTOM_TESTCASES custom testcases")
        }
        return cases.mapIndexed { index, text ->
            val inputs = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (inputs.size != template.inputNames.size) {
                throw ExecutionException(
                    HttpStatus.BAD_REQUEST, "INVALID_TESTCASE",
                    "Testcase #${index + 1} needs ${template.inputNames.size} lines (${template.inputNames.joinToString(", ")}), got ${inputs.size}"
                )
            }
            val testcase = ProblemTestcase("custom-${index + 1}", template.inputNames, inputs, template.masks)
            try {
                parser.parse(testcase) // same parser the language services use: reject bad input here, with a clear message
            } catch (e: TestcaseInputNotValidException) {
                throw ExecutionException(
                    HttpStatus.BAD_REQUEST, "INVALID_TESTCASE",
                    "Testcase #${index + 1}: each line must be a valid JSON value of the right type (${template.inputNames.joinToString(", ")})"
                )
            }
            testcase
        }
    }

    private companion object {
        const val MAX_CUSTOM_TESTCASES = 20
    }
}

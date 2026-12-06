package com.techullurgy.codehorn.code_execution.services

import com.techullurgy.codehorn.code_execution.services.clients.LanguageRunner
import com.techullurgy.codehorn.code_execution.services.clients.ProblemsSource
import com.techullurgy.codehorn.common.models.Language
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
    /** Runs against the sample testcases only (the "Run" button). */
    fun executeForSampleTestcases(problemRef: String, language: Language, userCode: String, executionId: String?) =
        execute(problemRef, language, userCode, executionId, full = false)

    /** Runs against all testcases (a submission). */
    fun executeForFullTestcases(problemRef: String, language: Language, userCode: String, executionId: String?) =
        execute(problemRef, language, userCode, executionId, full = true)

    private fun execute(
        problemRef: String, language: Language, userCode: String, executionId: String?, full: Boolean
    ): LanguageExecutionResponse {
        val problem = problems.getProblemForExecution(problemRef, language, full)
        val harness = LanguageTemplates.of(language)

        val fileContent = FileContentBuilder.build(
            imports = listOf(harness.imports, problem.metadata.imports).filter { it.isNotBlank() }.joinToString("\n"),
            utils = harness.utils + "\n" + problem.metadata.utils,
            solution = problem.metadata.solution,
            main = problem.metadata.main,
            userCode = userCode
        )

        return languages.execute(
            language,
            ExecutionRequest(executionId ?: UUID.randomUUID().toString(), fileContent, problem.testcases)
        )
    }
}

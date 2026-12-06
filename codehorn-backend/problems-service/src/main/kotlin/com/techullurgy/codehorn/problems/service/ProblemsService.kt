package com.techullurgy.codehorn.problems.service

import com.techullurgy.codehorn.common.dto.ProblemExecutionMetadataDto
import com.techullurgy.codehorn.common.models.Difficulty
import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.common.models.ProblemTestcase
import com.techullurgy.codehorn.common.models.TestcaseCollectionType
import com.techullurgy.codehorn.common.models.TestcaseDataType
import com.techullurgy.codehorn.common.models.TestcaseType
import com.techullurgy.codehorn.common.responses.ProblemForExecutionResponse
import com.techullurgy.codehorn.problems.domain.model.ExecutionInputType
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import com.techullurgy.codehorn.problems.domain.model.Problem
import com.techullurgy.codehorn.problems.domain.model.TestCase
import com.techullurgy.codehorn.problems.domain.repository.ProblemRepository
import com.techullurgy.codehorn.problems.dto.CreateProblemRequest
import com.techullurgy.codehorn.problems.dto.UpdateProblemRequest
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class ProblemsService(
    private val problemRepository: ProblemRepository
) {
    fun getAllProblems(difficulty: Difficulty? = null, category: String? = null, search: String? = null): List<Problem> {
        return problemRepository.findAll(difficulty, category, search)
    }

    fun getProblemBySlug(slug: String): Problem? {
        return problemRepository.findBySlug(slug)
    }

    fun getProblemTestcases(slug: String, sampleOnly: Boolean = false): List<TestCase>? {
        val problem = problemRepository.findBySlug(slug) ?: return null
        return if (sampleOnly) {
            problem.testcases.filter { it.isSample }
        } else {
            problem.testcases
        }
    }

    fun getProblemTemplates(slug: String): Map<String, String>? {
        val problem = problemRepository.findBySlug(slug) ?: return null
        return problem.templates
    }

    fun getProblemSolutions(slug: String): Map<String, String>? {
        val problem = problemRepository.findBySlug(slug) ?: return null
        return problem.solutions
    }

    /**
     * What the judge needs to run [language] code for a problem: the testcases in typed form plus the reference
     * solution and driver. [problemRef] is a slug or an id. Only sample testcases when [sampleOnly].
     */
    fun getExecutionSpec(problemRef: String, language: Language, sampleOnly: Boolean): ProblemForExecutionResponse {
        val problem = problemRepository.findBySlug(problemRef)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Problem $problemRef not found")
        val execution = problem.execution
            ?: throw ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Problem ${problem.slug} cannot be judged yet")
        val driver = executionKey(language)?.let { execution.drivers[it] }
            ?: throw ResponseStatusException(
                HttpStatus.UNPROCESSABLE_ENTITY, "Problem ${problem.slug} is not available in ${language.name}"
            )

        val masks = execution.inputTypes.map { it.toType().mask }
        val testcases = problem.testcases
            .filter { !sampleOnly || it.isSample }
            .map { ProblemTestcase(it.id, execution.inputNames, it.input.split("\n"), masks) }

        return ProblemForExecutionResponse(
            problemId = problem.slug,
            language = language,
            testcases = testcases,
            metadata = ProblemExecutionMetadataDto(
                language = language,
                imports = driver.extraImports,
                utils = "",
                main = driver.main,
                solution = driver.solution
            )
        )
    }

    private fun executionKey(language: Language): String? = when (language) {
        Language.PYTHON -> "python"
        Language.JAVASCRIPT -> "javascript"
        Language.JAVA -> "java"
        Language.CPP -> "cpp"
        Language.C -> null
    }

    private fun ExecutionInputType.toType() = when (this) {
        ExecutionInputType.INT -> TestcaseType(TestcaseDataType.INT, TestcaseCollectionType.SINGLE)
        ExecutionInputType.INT_LIST -> TestcaseType(TestcaseDataType.INT, TestcaseCollectionType.LIST)
        ExecutionInputType.STRING -> TestcaseType(TestcaseDataType.STRING, TestcaseCollectionType.SINGLE)
    }

    fun createProblem(request: CreateProblemRequest): Problem {
        val slug = request.slug?.takeIf { it.isNotBlank() } ?: generateSlug(request.title)
        val id = UUID.randomUUID().toString()

        val problem = Problem(
            id = id,
            title = request.title,
            slug = slug,
            difficulty = request.difficulty,
            category = request.category,
            acceptanceRate = request.acceptanceRate,
            description = request.description,
            examples = request.examples,
            constraints = request.constraints,
            hints = request.hints,
            editorial = request.editorial,
            solutionApproaches = request.solutionApproaches,
            starterCode = request.starterCode,
            templates = request.templates,
            solutions = request.solutions,
            testcases = request.testcases,
            execution = request.execution
        )

        return problemRepository.save(problem)
    }

    fun updateProblem(slug: String, request: UpdateProblemRequest): Problem? {
        val existing = problemRepository.findBySlug(slug) ?: return null

        val updated = existing.copy(
            title = request.title ?: existing.title,
            difficulty = request.difficulty ?: existing.difficulty,
            category = request.category ?: existing.category,
            acceptanceRate = request.acceptanceRate ?: existing.acceptanceRate,
            description = request.description ?: existing.description,
            examples = request.examples ?: existing.examples,
            constraints = request.constraints ?: existing.constraints,
            hints = request.hints ?: existing.hints,
            editorial = request.editorial ?: existing.editorial,
            solutionApproaches = request.solutionApproaches ?: existing.solutionApproaches,
            starterCode = request.starterCode ?: existing.starterCode,
            execution = request.execution ?: existing.execution,
            templates = request.templates ?: existing.templates,
            solutions = request.solutions ?: existing.solutions,
            testcases = request.testcases ?: existing.testcases
        )

        return problemRepository.save(updated)
    }

    fun deleteProblem(slug: String): Boolean {
        return problemRepository.deleteBySlug(slug)
    }

    private fun generateSlug(title: String): String {
        return title.lowercase()
            .replace(Regex("[^a-z0-9\\s-]"), "")
            .replace(Regex("\\s+"), "-")
    }
}

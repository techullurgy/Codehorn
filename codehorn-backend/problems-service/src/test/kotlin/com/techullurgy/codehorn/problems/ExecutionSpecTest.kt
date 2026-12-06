package com.techullurgy.codehorn.problems

import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.problems.data.InMemoryProblemRepository
import com.techullurgy.codehorn.problems.service.ProblemsService
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ExecutionSpecTest {
    private val service = ProblemsService(InMemoryProblemRepository())
    private val judgable = listOf(Language.PYTHON, Language.JAVASCRIPT, Language.JAVA, Language.CPP)

    @Test
    fun `every seeded problem has a driver for the four supported languages`() {
        service.getAllProblems().forEach { problem ->
            judgable.forEach {
                val spec = service.getExecutionSpec(problem.slug, it, sampleOnly = false)
                assertTrue(spec.metadata.main.isNotBlank() && spec.metadata.solution.isNotBlank(), "${problem.slug}/$it")
                assertEquals(problem.testcases.size, spec.testcases.size)
            }
        }
    }

    @Test
    fun `sample only filters, ids work and masks follow the input types`() {
        val all = service.getExecutionSpec("two-sum", Language.PYTHON, false)
        val sample = service.getExecutionSpec("1", Language.PYTHON, true)
        assertTrue(sample.testcases.size in 1 until all.testcases.size)
        assertEquals(listOf("nums", "target"), all.testcases.first().inputNames)
        assertEquals(2, all.testcases.first().masks.size)
        assertTrue(all.testcases.first().masks[0] != all.testcases.first().masks[1])
    }

    @Test
    fun `unknown problem is 404, unsupported language is 422`() {
        assertEquals(HttpStatus.NOT_FOUND, assertFailsWith<ResponseStatusException> {
            service.getExecutionSpec("nope", Language.PYTHON, false)
        }.statusCode)
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, assertFailsWith<ResponseStatusException> {
            service.getExecutionSpec("two-sum", Language.C, false)
        }.statusCode)
    }
}

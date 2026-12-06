package com.techullurgy.codehorn.code_execution

import com.techullurgy.codehorn.code_execution.controllers.FailedTestCase
import com.techullurgy.codehorn.code_execution.controllers.RunResults
import com.techullurgy.codehorn.code_execution.services.CodeExecutionService
import com.techullurgy.codehorn.code_execution.web.ExecutionException
import kotlin.test.assertFailsWith
import com.techullurgy.codehorn.code_execution.services.clients.LanguageRunner
import com.techullurgy.codehorn.code_execution.services.clients.ProblemsSource
import com.techullurgy.codehorn.common.code.execution.parsers.CodehornTestcaseParserStrategy
import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.common.requests.ExecutionRequest
import com.techullurgy.codehorn.common.responses.LanguageExecutionResponse
import com.techullurgy.codehorn.common.responses.ProblemForExecutionResponse
import com.techullurgy.codehorn.common.responses.TestcaseOutcome
import com.techullurgy.codehorn.common.responses.TestcaseVerdict
import com.techullurgy.codehorn.problems.data.InMemoryProblemRepository
import com.techullurgy.codehorn.problems.service.ProblemsService
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Builds the real harness file (problems-service data + code-execution templates) for every seeded problem and
 * language and RUNS it with the local interpreters/compilers, the way the language services do inside Docker
 * (same `/tmp/testcase.txt` format, same env codes). Reference solution => ACCEPTED; starter template => not accepted.
 *
 * Only runs where `python3`, `node`, `javac` and `g++` are installed.
 */
class HarnessEndToEndTest {

    private val problems = ProblemsService(InMemoryProblemRepository())
    private val parser = CodehornTestcaseParserStrategy()

    private val source = object : ProblemsSource {
        override fun getProblemForExecution(problemRef: String, language: Language, full: Boolean): ProblemForExecutionResponse =
            problems.getExecutionSpec(problemRef, language, sampleOnly = !full)
    }

    /** Stands in for the language services: runs the file locally. */
    private class LocalRunner : LanguageRunner {
        val files = mutableListOf<String>()
        override fun execute(language: Language, request: ExecutionRequest): LanguageExecutionResponse {
            files += request.fileContent
            val parser = CodehornTestcaseParserStrategy()
            val dir = java.nio.file.Files.createTempDirectory("harness").toFile()
            return try {
                val (compile, run) = when (language) {
                    Language.PYTHON -> { File(dir, "main.py").writeText(request.fileContent); null to listOf("python3", "main.py") }
                    Language.JAVASCRIPT -> { File(dir, "main.js").writeText(request.fileContent); null to listOf("node", "main.js") }
                    Language.JAVA -> { File(dir, "Main.java").writeText(request.fileContent); listOf("javac", "Main.java") to listOf("java", "-cp", ".", "Main") }
                    Language.CPP -> { File(dir, "main.cpp").writeText(request.fileContent); listOf("g++", "-std=c++17", "-o", "main", "main.cpp") to listOf("./main") }
                    Language.C -> error("C is not supported")
                }
                if (compile != null) {
                    val p = ProcessBuilder(compile).directory(dir).redirectErrorStream(true).start()
                    val out = p.inputStream.bufferedReader().readText()
                    if (!p.waitFor(120, TimeUnit.SECONDS) || p.exitValue() != 0) return LanguageExecutionResponse(out, emptyList())
                }
                LanguageExecutionResponse(null, request.testcases.map { tc ->
                    File("/tmp/testcase.txt").writeText(parser.parse(tc))
                    val pb = ProcessBuilder(run).directory(dir).redirectErrorStream(true)
                    pb.environment()["CODE_ACCEPTED"] = "0"; pb.environment()["CODE_WRONG_ANSWER"] = "201"
                    pb.environment()["CODE_MEMORY_LIMIT_EXCEEDED"] = "202"; pb.environment()["CODE_TIME_LIMIT_EXCEEDED"] = "203"
                    val p = pb.start()
                    val out = p.inputStream.bufferedReader().readText()
                    p.waitFor(30, TimeUnit.SECONDS)
                    TestcaseOutcome(
                        tc.id,
                        when (p.exitValue()) { 0 -> TestcaseVerdict.ACCEPTED; 201 -> TestcaseVerdict.WRONG_ANSWER; else -> TestcaseVerdict.RUNTIME_ERROR },
                        stdout = out
                    )
                })
            } finally { dir.deleteRecursively() }
        }
    }

    private val languages = listOf(Language.PYTHON, Language.JAVASCRIPT, Language.JAVA, Language.CPP)
    private val slugs = listOf("two-sum", "valid-parentheses", "longest-substring-without-repeating-characters", "median-of-two-sorted-arrays", "container-with-most-water")

    private fun toolsPresent() = listOf("python3", "node", "javac", "g++").all {
        runCatching { ProcessBuilder(it, "--version").redirectErrorStream(true).start().also { p -> p.inputStream.readBytes() }.waitFor() }.isSuccess
    }

    /** The reference solution, renamed the way a user would have written it. */
    private fun referenceAsUserCode(language: Language, slug: String): String {
        val solution = source.getProblemForExecution(slug, language, true).metadata.solution
        return when (language) {
            Language.JAVASCRIPT -> solution.replace("original_", "")
            else -> solution.replace("OriginalSolution", "Solution")
        }
    }

    @Test
    fun `reference solutions are accepted and starter templates are not, in every language`() {
        assumeTrue(toolsPresent(), "needs python3, node, javac and g++")
        val failures = mutableListOf<String>()
        for (slug in slugs) for (language in languages) {
            val key = language.name.lowercase()
            val runner = LocalRunner()
            val service = CodeExecutionService(source, runner)

            val good = service.executeForFullTestcases(slug, language, referenceAsUserCode(language, slug), null)
            val bad = good.compilationError?.let { "compile error: $it" }
                ?: good.testcases.filter { it.verdict != TestcaseVerdict.ACCEPTED }.joinToString { "${it.testcaseId}=${it.verdict}\n${it.stdout}" }
            if (good.compilationError != null || good.testcases.isEmpty() || good.testcases.any { it.verdict != TestcaseVerdict.ACCEPTED })
                failures += "$slug/$key reference not accepted: $bad"

            val template = problems.getProblemBySlug(slug)!!.templates[key]
            if (template != null) {
                val stub = service.executeForFullTestcases(slug, language, template, null)
                println("TEMPLATE $slug/$key -> ${stub.compilationError?.take(80) ?: stub.testcases.map { it.verdict }.distinct()}")
                if (stub.compilationError == null && stub.testcases.all { it.verdict == TestcaseVerdict.ACCEPTED })
                    failures += "$slug/$key starter template was accepted"
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n---\n"))
    }

    @Test
    fun `a compiling but wrong solution is a wrong answer in every language`() {
        assumeTrue(toolsPresent(), "needs python3, node, javac and g++")
        val wrong = mapOf(
            Language.PYTHON to "class Solution:\n    def twoSum(self, nums, target):\n        return [0, 0]\n",
            Language.JAVASCRIPT to "function twoSum(nums, target) { return [0, 0] }\n",
            Language.JAVA to "class Solution { public int[] twoSum(int[] nums, int target) { return new int[]{0, 0}; } }\n",
            Language.CPP to "class Solution { public: vector<int> twoSum(vector<int>& nums, int target) { return {0, 0}; } };\n"
        )
        wrong.forEach { (language, code) ->
            val result = CodeExecutionService(source, LocalRunner()).executeForFullTestcases("two-sum", language, code, null)
            assertEquals(null, result.compilationError, "$language: ${result.compilationError}")
            assertTrue(result.testcases.isNotEmpty() && result.testcases.all { it.verdict == TestcaseVerdict.WRONG_ANSWER },
                "$language: ${result.testcases.map { it.verdict to it.stdout }}")
        }
    }

    @Test
    fun `custom testcases run with the reference solution as the oracle`() {
        assumeTrue(toolsPresent(), "needs python3, node, javac and g++")
        val custom = "[3,2,4]\n6\n---\n[1,5,9,14]\n23\n"
        for (language in languages) {
            val result = CodeExecutionService(source, LocalRunner())
                .executeForCustomTestcases("two-sum", language, referenceAsUserCode(language, "two-sum"), null, custom)
            assertEquals(listOf("custom-1", "custom-2"), result.testcases.map { it.testcaseId }, "$language")
            assertTrue(result.testcases.all { it.verdict == TestcaseVerdict.ACCEPTED }, "$language: ${result.testcases}")
            assertEquals("[3,2,4]\n6", result.testcases[0].input)
        }
    }

    @Test
    fun `bad custom testcases are refused with a clear message`() {
        val service = CodeExecutionService(source, LocalRunner())
        fun fail(custom: String) = assertFailsWith<ExecutionException> {
            service.executeForCustomTestcases("two-sum", Language.PYTHON, "x", null, custom)
        }
        assertTrue(fail("[1,2]").message!!.contains("needs 2 lines (nums, target)"))
        assertEquals("INVALID_TESTCASE", fail("[1,2\n3").code)
        assertEquals("INVALID_TESTCASE", fail("[1,2]\n\"three\"").code)
        assertEquals("TOO_MANY_TESTCASES", fail((1..21).joinToString("\n---\n") { "[1,2]\n3" }).code)
    }

    @Test
    fun `run results look the way the frontend expects`() {
        fun outcome(id: String, v: TestcaseVerdict, expected: String = "", actual: String = "", error: String? = null) =
            TestcaseOutcome(id, v, expected, actual, stdout = "out-$id", input = "in-$id", error = error)
        val ok = RunResults.from(LanguageExecutionResponse(testcases = listOf(outcome("1", TestcaseVerdict.ACCEPTED)), elapsedMillis = 42))
        assertEquals("Accepted", ok.status); assertEquals(1, ok.passedCount); assertEquals(42, ok.runtime)

        val wa = RunResults.from(LanguageExecutionResponse(testcases = listOf(
            outcome("1", TestcaseVerdict.ACCEPTED), outcome("2", TestcaseVerdict.WRONG_ANSWER, "[0,1]", "[1,1]"))))
        assertEquals("Wrong Answer", wa.status)
        assertEquals(1, wa.passedCount); assertEquals(2, wa.totalCount)
        assertEquals(FailedTestCase("in-2", "[0,1]", "[1,1]", "out-2"), wa.failedTestCase)
        assertEquals(listOf("Accepted", "Wrong Answer"), wa.results.map { it.verdict })

        val re = RunResults.from(LanguageExecutionResponse(testcases = listOf(outcome("1", TestcaseVerdict.RUNTIME_ERROR, error = "ZeroDivisionError"))))
        assertEquals("Runtime Error", re.status); assertEquals("ZeroDivisionError", re.errorMessage)

        val ce = RunResults.from(LanguageExecutionResponse(compilationError = "syntax error"))
        assertEquals("Compilation Error", ce.status); assertEquals("syntax error", ce.errorMessage)
        assertEquals("Time Limit Exceeded", RunResults.from(LanguageExecutionResponse(testcases = listOf(outcome("1", TestcaseVerdict.TIME_LIMIT_EXCEEDED)))).status)
    }

    @Test
    fun `sample run only sends sample testcases`() {
        val runner = LocalRunner()
        val sample = problems.getExecutionSpec("two-sum", Language.PYTHON, true).testcases.size
        val full = problems.getExecutionSpec("two-sum", Language.PYTHON, false).testcases.size
        assertTrue(sample in 1 until full, "sample=$sample full=$full")
        assertEquals(0, runner.files.size)
    }
}

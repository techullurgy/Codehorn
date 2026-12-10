package com.techullurgy.codehorn.fake

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import tools.jackson.databind.ObjectMapper

data class FailedCase(val input: String, val expected: String, val actual: String, val stdout: String? = null)
data class CaseOutcome(val id: String, val verdict: CaseVerdict, val input: String, val expected: String, val actual: String, val stdout: String = "", val stderr: String = "")

/** What the judge made of one piece of code. */
data class Judgement(val verdict: Verdict, val cases: List<CaseOutcome>, val message: String?, val runtimeMillis: Double)

/**
 * The fake judge never runs code. It reads the code like a script of the outcome you want:
 *  - `fake:verdict=WRONG_ANSWER|COMPILE_ERROR|RUNTIME_ERROR|TIME_LIMIT_EXCEEDED|MEMORY_LIMIT_EXCEEDED|INTERNAL_ERROR|ACCEPTED`
 *  - `fake:fail-at=N` which testcase (1-based) fails; `fake:delay=ms` extra judging time (submissions only)
 *  - the untouched starter code is a Wrong Answer, `while(true)` / `while True` / `for(;;)` a Time Limit Exceeded,
 *    unbalanced brackets a Compilation Error, anything else Accepted.
 */
@org.springframework.stereotype.Component
class FakeJudge(private val settings: SettingsHolder) {
    private val directive = Regex("fake:([a-z-]+)=([A-Za-z_0-9]+)")

    fun directives(code: String): Map<String, String> = directive.findAll(code).associate { it.groupValues[1] to it.groupValues[2] }

    fun verdictOf(code: String, problem: Problem): Verdict {
        settings.get().forceVerdict?.let { return it }
        directives(code)["verdict"]?.let { v -> Verdict.entries.find { it.name.equals(v, true) }?.let { return it } }
        val trimmed = code.trim()
        if (placeholder(trimmed, problem)) return Verdict.WRONG_ANSWER
        if (Regex("while\\s*\\(\\s*(true|1)\\s*\\)|while\\s+True\\s*:|for\\s*\\(\\s*;\\s*;\\s*\\)").containsMatchIn(code)) return Verdict.TIME_LIMIT_EXCEEDED
        if (!balanced(code)) return Verdict.COMPILE_ERROR
        if (constantAnswer(code)) return Verdict.WRONG_ANSWER
        return Verdict.ACCEPTED
    }

    /** No loop, branch or helper, just `return <literal>`: it cannot be solving anything. */
    private fun constantAnswer(code: String): Boolean =
        Regex("(?m)^\\s*return\\s*[-\\[\\]\\d\\s,.]*;?\\s*$|^\\s*return\\s+(true|false|True|False|null|None)\\s*;?\\s*$").containsMatchIn(code) &&
            !Regex("\\b(for|while|if|switch|sort|sorted|map|Map|enumerate|stack|Stack|append|push|reduce|seen)\\b").containsMatchIn(code)

    private fun placeholder(code: String, problem: Problem): Boolean =
        problem.starterCode.values.any { it.trim() == code } || code.length < 12 ||
            Regex("^(pass|return|//.*|#.*)$", RegexOption.MULTILINE).matches(code)

    private fun balanced(code: String): Boolean {
        val stack = ArrayDeque<Char>(); val pairs = mapOf(')' to '(', ']' to '[', '}' to '{')
        var inString: Char? = null
        for ((i, c) in code.withIndex()) {
            if (inString != null) { if (c == inString && code.getOrNull(i - 1) != '\\') inString = null; continue }
            if (c == '"' || c == '\'' || c == '`') { inString = c; continue }
            if (c in "([{") stack.addLast(c) else if (c in pairs) { if (stack.removeLastOrNull() != pairs[c]) return false }
        }
        return stack.isEmpty()
    }

    /** Judges [cases] (id, input, expected). [problem] only matters for the verdict. */
    fun judge(code: String, problem: Problem, cases: List<TestCase>): Judgement {
        val verdict = verdictOf(code, problem)
        val failAt = (directives(code)["fail-at"]?.toIntOrNull() ?: 1).coerceIn(1, maxOf(cases.size, 1)) - 1
        val runtime = 12.0 + (code.length % 40)
        val names = problem.inputNames()
        fun display(c: TestCase) = if (names.isEmpty()) c.input else c.input.lines().mapIndexed { i, l -> "${names.getOrElse(i) { "arg$i" }} = $l" }.joinToString(", ")
        if (verdict == Verdict.COMPILE_ERROR) {
            return Judgement(verdict, cases.map { CaseOutcome(it.id, CaseVerdict.NOT_EXECUTED, display(it), pretty(it.expectedOutput), "") },
                "Main.java:3: error: ';' expected", 0.0)
        }
        if (verdict == Verdict.INTERNAL_ERROR) return Judgement(verdict, emptyList(), "judge worker crashed", 0.0)
        val out = cases.mapIndexed { i, c ->
            when {
                verdict == Verdict.ACCEPTED || i < failAt -> CaseOutcome(c.id, CaseVerdict.ACCEPTED, display(c), pretty(c.expectedOutput), pretty(c.expectedOutput))
                i > failAt && verdict != Verdict.ACCEPTED -> CaseOutcome(c.id, CaseVerdict.NOT_EXECUTED, display(c), pretty(c.expectedOutput), "")
                else -> when (verdict) {
                    Verdict.WRONG_ANSWER -> CaseOutcome(c.id, CaseVerdict.WRONG_ANSWER, display(c), pretty(c.expectedOutput), wrong(c.expectedOutput), "debug output")
                    Verdict.RUNTIME_ERROR -> CaseOutcome(c.id, CaseVerdict.RUNTIME_ERROR, display(c), pretty(c.expectedOutput), "", "", "Exception: index out of range")
                    Verdict.TIME_LIMIT_EXCEEDED -> CaseOutcome(c.id, CaseVerdict.TIME_LIMIT_EXCEEDED, display(c), pretty(c.expectedOutput), "")
                    else -> CaseOutcome(c.id, CaseVerdict.MEMORY_LIMIT_EXCEEDED, display(c), pretty(c.expectedOutput), "")
                }
            }
        }
        return Judgement(verdict, out, null, runtime)
    }

    /** The real service prints lists with a space after the comma. */
    fun pretty(s: String): String = s.replace(Regex(",(?=\\S)(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)"), ", ")

    private fun wrong(expected: String): String = when {
        expected == "true" -> "false"
        expected == "false" -> "true"
        expected.toDoubleOrNull() != null -> (expected.toDouble() + 1).let { if (expected.contains('.')) it.toString() else it.toLong().toString() }
        else -> "[]"
    }
}

fun statusText(v: Verdict) = when (v) {
    Verdict.ACCEPTED -> "Accepted"; Verdict.WRONG_ANSWER -> "Wrong Answer"; Verdict.COMPILE_ERROR -> "Compilation Error"
    Verdict.RUNTIME_ERROR -> "Runtime Error"; Verdict.TIME_LIMIT_EXCEEDED -> "Time Limit Exceeded"
    Verdict.MEMORY_LIMIT_EXCEEDED -> "Memory Limit Exceeded"; Verdict.INTERNAL_ERROR -> "Runtime Error"
}

fun parseLanguage(s: String): Language = when (s.trim().lowercase()) {
    "c" -> Language.C; "cpp", "c++" -> Language.CPP; "java" -> Language.JAVA; "python", "python3", "py" -> Language.PYTHON
    "javascript", "js" -> Language.JAVASCRIPT
    else -> throw badRequest("UNKNOWN_LANGUAGE", "Unknown language '$s'")
}

data class RunRequest(val problemSlug: String = "", val language: String = "", val code: String = "", val customTestcases: String? = null)
data class RunCaseDto(val id: String, val verdict: String, val input: String, val expected: String, val actual: String, val stdout: String, val stderr: String)
data class RunResult(
    val status: String, val runtime: Double, val memory: Double, val stdout: String?, val errorMessage: String?,
    val passedCount: Int, val totalCount: Int, val failedTestCase: FailedCase?, val results: List<RunCaseDto>
)

@RestController
class RunController(private val problems: Problems, private val judge: FakeJudge, private val settings: SettingsHolder, private val mapper: ObjectMapper, private val reference: Reference) {
    @PostMapping("/api/run")
    fun run(@RequestBody r: RunRequest, req: HttpServletRequest): RunResult {
        val s = settings.get()
        if (r.code.isBlank()) throw badRequest("EMPTY_CODE", "Code must not be empty")
        if (r.problemSlug.isBlank()) throw badRequest("INVALID_PROBLEM", "problemSlug is required")
        val lang = parseLanguage(r.language)
        val problem = problems.find(r.problemSlug) ?: throw notFound("PROBLEM_NOT_FOUND", "Problem '${r.problemSlug}' not found")
        if (lang !in s.supportedLanguages) throw ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "LANGUAGE_NOT_SUPPORTED", "Language ${lang.name} is not supported for this problem")
        val cases = if (r.customTestcases.isNullOrBlank()) problem.testcases.filter { it.isSample } else custom(problem, r.customTestcases)
        if (cases.isEmpty()) throw ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NO_TESTCASES", "Problem '${problem.slug}' has no testcases to run")
        val j = judge.judge(r.code, problem, cases)
        if (j.verdict == Verdict.INTERNAL_ERROR) throw ApiException(HttpStatus.BAD_GATEWAY, "RUN_FAILED", "Could not run the code: ${j.message}")
        val first = j.cases.firstOrNull { it.verdict != CaseVerdict.ACCEPTED && it.verdict != CaseVerdict.NOT_EXECUTED }
        return RunResult(
            statusText(j.verdict), j.runtimeMillis, 0.0, first?.stdout?.takeIf { it.isNotEmpty() },
            if (j.verdict == Verdict.COMPILE_ERROR) j.message else first?.stderr?.takeIf { it.isNotEmpty() },
            j.cases.count { it.verdict == CaseVerdict.ACCEPTED }, j.cases.size,
            first?.let { FailedCase(it.input, it.expected, it.actual, it.stdout.takeIf { s -> s.isNotEmpty() }) },
            (if (j.verdict == Verdict.COMPILE_ERROR) emptyList() else j.cases).map { RunCaseDto(it.id, verdictName(it.verdict), it.input, it.expected, it.actual, it.stdout, it.stderr) }
        )
    }

    private fun verdictName(v: CaseVerdict) = when (v) {
        CaseVerdict.ACCEPTED -> "Accepted"; CaseVerdict.WRONG_ANSWER -> "Wrong Answer"; CaseVerdict.RUNTIME_ERROR -> "Runtime Error"
        CaseVerdict.TIME_LIMIT_EXCEEDED -> "Time Limit Exceeded"; CaseVerdict.MEMORY_LIMIT_EXCEEDED -> "Memory Limit Exceeded"
        CaseVerdict.NOT_EXECUTED -> "Runtime Error"
    }

    /** Blocks separated by `---`; each block has one JSON value per line, one per input name. */
    private fun custom(problem: Problem, text: String): List<TestCase> {
        val names = problem.inputNames()
        val blocks = text.split(Regex("(?m)^\\s*---\\s*$")).map { it.trim() }.filter { it.isNotEmpty() }
        if (blocks.size > settings.get().maxCustomTestcases) throw badRequest("TOO_MANY_TESTCASES", "At most ${settings.get().maxCustomTestcases} custom testcases are allowed")
        return blocks.mapIndexed { i, b ->
            val lines = b.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size != names.size) throw badRequest("INVALID_TESTCASE", "Testcase #${i + 1} needs ${names.size} lines (${names.joinToString(", ")}), got ${lines.size}")
            lines.forEach { l -> try { mapper.readTree(l) } catch (e: Exception) {
                throw badRequest("INVALID_TESTCASE", "Testcase #${i + 1}: each line must be a valid JSON value of the right type (${names.joinToString(", ")})") } }
            TestCase("custom-${i + 1}", lines.joinToString("\n"), reference.expected(problem.slug, lines) ?: "")
        }
    }
}

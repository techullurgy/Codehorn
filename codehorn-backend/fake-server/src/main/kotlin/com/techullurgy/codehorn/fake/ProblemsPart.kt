package com.techullurgy.codehorn.fake

import org.springframework.core.io.ClassPathResource
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.*
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ProblemExample(val id: Int, val input: String, val output: String, val explanation: String? = null)
data class TestCase(val id: String, val input: String, val expectedOutput: String, val isSample: Boolean = false)

/** The full problem, as the administrator sees it. The public sees [PublicProblemDto]. */
data class Problem(
    val id: String,
    val title: String,
    val slug: String,
    val difficulty: Difficulty,
    val category: String,
    val acceptanceRate: Double,
    val description: String,
    val examples: List<ProblemExample> = emptyList(),
    val constraints: List<String> = emptyList(),
    val hints: List<String> = emptyList(),
    val editorial: String = "",
    val solutionApproaches: List<String> = emptyList(),
    val starterCode: Map<String, String> = emptyMap(),
    val templates: Map<String, String> = emptyMap(),
    val solutions: Map<String, String> = emptyMap(),
    val testcases: List<TestCase> = emptyList(),
    /** Judge drivers and input names. Null means the problem is listed but cannot be judged. */
    val execution: JsonNode? = null
) {
    fun inputNames(): List<String> = execution?.get("inputNames")?.toList()?.map { it.asString() }.orEmpty()
}

data class CreateProblemRequest(
    val title: String,
    val slug: String? = null,
    val difficulty: Difficulty,
    val category: String,
    val acceptanceRate: Double = 0.0,
    val description: String,
    val examples: List<ProblemExample> = emptyList(),
    val constraints: List<String> = emptyList(),
    val hints: List<String> = emptyList(),
    val editorial: String = "",
    val solutionApproaches: List<String> = emptyList(),
    val starterCode: Map<String, String> = emptyMap(),
    val templates: Map<String, String> = emptyMap(),
    val solutions: Map<String, String> = emptyMap(),
    val testcases: List<TestCase> = emptyList(),
    val execution: JsonNode? = null
)

data class UpdateProblemRequest(
    val title: String? = null,
    val difficulty: Difficulty? = null,
    val category: String? = null,
    val acceptanceRate: Double? = null,
    val description: String? = null,
    val examples: List<ProblemExample>? = null,
    val constraints: List<String>? = null,
    val hints: List<String>? = null,
    val editorial: String? = null,
    val solutionApproaches: List<String>? = null,
    val starterCode: Map<String, String>? = null,
    val templates: Map<String, String>? = null,
    val solutions: Map<String, String>? = null,
    val testcases: List<TestCase>? = null,
    val execution: JsonNode? = null
)

/** No reference solutions, drivers or templates, and only the sample testcases. */
data class PublicProblemDto(
    val id: String,
    val title: String,
    val slug: String,
    val difficulty: Difficulty,
    val category: String,
    val acceptanceRate: Double,
    val description: String,
    val examples: List<ProblemExample>,
    val constraints: List<String>,
    val hints: List<String>,
    val editorial: String,
    val solutionApproaches: List<String>,
    val starterCode: Map<String, String>,
    val testcases: List<TestCase>,
    val inputNames: List<String> = emptyList()
) {
    companion object {
        fun from(p: Problem) = PublicProblemDto(
            p.id, p.title, p.slug, p.difficulty, p.category, p.acceptanceRate, p.description, p.examples, p.constraints,
            p.hints, p.editorial, p.solutionApproaches, p.starterCode, p.testcases.filter { it.isSample }, p.inputNames()
        )
    }
}

/** The problem catalogue. Seeded from `seed/problems.json`, which was taken from the real problems-service. */
@Component
class Problems(private val mapper: ObjectMapper) : Resettable {
    private val bySlug = ConcurrentHashMap<String, Problem>()

    init { reset() }

    override fun reset() {
        bySlug.clear()
        val seeded: List<Problem> = mapper.readValue(ClassPathResource("seed/problems.json").inputStream)
        val names: List<List<String>> = mapper.readTree(ClassPathResource("seed/problems.json").inputStream).toList().map { p -> p.get("inputNames").toList().map { it.asString() } }
        seeded.forEachIndexed { i, p ->
            val execution = mapper.createObjectNode().apply {
                set("inputNames", mapper.valueToTree(names[i]))
                set("inputTypes", mapper.createArrayNode())
                set("drivers", mapper.createObjectNode())
            }
            bySlug[p.slug] = p.copy(execution = execution)
        }
    }

    /** Removes every problem: the "nothing there yet" state. */
    fun clear() = bySlug.clear()

    fun all(difficulty: Difficulty? = null, category: String? = null, search: String? = null): List<Problem> =
        bySlug.values.filter { p ->
            (difficulty == null || p.difficulty == difficulty) &&
                (category.isNullOrBlank() || p.category.contains(category, ignoreCase = true)) &&
                (search.isNullOrBlank() || p.title.contains(search, true) || p.description.contains(search, true) || p.category.contains(search, true))
        }.sortedBy { it.id.toIntOrNull() ?: Int.MAX_VALUE }

    fun find(ref: String): Problem? = bySlug[ref] ?: bySlug.values.find { it.id == ref }

    fun create(r: CreateProblemRequest): Problem {
        val slug = r.slug?.takeIf { it.isNotBlank() }
            ?: r.title.lowercase().replace(Regex("[^a-z0-9\\s-]"), "").replace(Regex("\\s+"), "-")
        val p = Problem(UUID.randomUUID().toString(), r.title, slug, r.difficulty, r.category, r.acceptanceRate, r.description, r.examples,
            r.constraints, r.hints, r.editorial, r.solutionApproaches, r.starterCode, r.templates, r.solutions, r.testcases, r.execution)
        bySlug[slug] = p
        return p
    }

    fun update(slug: String, r: UpdateProblemRequest): Problem? {
        val e = find(slug) ?: return null
        val u = e.copy(
            title = r.title ?: e.title, difficulty = r.difficulty ?: e.difficulty, category = r.category ?: e.category,
            acceptanceRate = r.acceptanceRate ?: e.acceptanceRate, description = r.description ?: e.description,
            examples = r.examples ?: e.examples, constraints = r.constraints ?: e.constraints, hints = r.hints ?: e.hints,
            editorial = r.editorial ?: e.editorial, solutionApproaches = r.solutionApproaches ?: e.solutionApproaches,
            starterCode = r.starterCode ?: e.starterCode, templates = r.templates ?: e.templates, solutions = r.solutions ?: e.solutions,
            testcases = r.testcases ?: e.testcases, execution = r.execution ?: e.execution
        )
        bySlug[e.slug] = u
        return u
    }

    fun delete(slug: String): Boolean = find(slug)?.let { bySlug.remove(it.slug) != null } ?: false
}

@RestController
@RequestMapping("/api/problems")
class ProblemsController(private val problems: Problems) {
    @GetMapping
    fun list(
        @RequestParam(required = false) difficulty: Difficulty?,
        @RequestParam(required = false) category: String?,
        @RequestParam(required = false) search: String?
    ): List<PublicProblemDto> = problems.all(difficulty, category, search).map(PublicProblemDto::from)

    @GetMapping("/{slug}")
    fun get(@PathVariable slug: String): ResponseEntity<PublicProblemDto> =
        problems.find(slug)?.let { ResponseEntity.ok(PublicProblemDto.from(it)) } ?: ResponseEntity.notFound().build()

    // Administrators only (the edge enforces it).
    @GetMapping("/{slug}/testcases")
    fun testcases(@PathVariable slug: String, @RequestParam(defaultValue = "false") sampleOnly: Boolean): ResponseEntity<List<TestCase>> =
        problems.find(slug)?.let { p -> ResponseEntity.ok(p.testcases.filter { !sampleOnly || it.isSample }) } ?: ResponseEntity.notFound().build()

    @GetMapping("/{slug}/templates")
    fun templates(@PathVariable slug: String): ResponseEntity<Map<String, String>> =
        problems.find(slug)?.let { ResponseEntity.ok(it.templates) } ?: ResponseEntity.notFound().build()

    @GetMapping("/{slug}/solutions")
    fun solutions(@PathVariable slug: String): ResponseEntity<Map<String, String>> =
        problems.find(slug)?.let { ResponseEntity.ok(it.solutions) } ?: ResponseEntity.notFound().build()

    @PostMapping
    fun create(@RequestBody request: CreateProblemRequest): ResponseEntity<Problem> =
        ResponseEntity.status(HttpStatus.CREATED).body(problems.create(request))

    @PutMapping("/{slug}")
    fun update(@PathVariable slug: String, @RequestBody request: UpdateProblemRequest): ResponseEntity<Problem> =
        problems.update(slug, request)?.let { ResponseEntity.ok(it) } ?: ResponseEntity.notFound().build()

    @DeleteMapping("/{slug}")
    fun delete(@PathVariable slug: String): ResponseEntity<Void> =
        if (problems.delete(slug)) ResponseEntity.noContent().build() else ResponseEntity.notFound().build()
}

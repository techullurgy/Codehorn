package com.techullurgy.codehorn.problems.dto

import com.techullurgy.codehorn.common.models.Difficulty
import com.techullurgy.codehorn.problems.domain.model.Problem
import com.techullurgy.codehorn.problems.domain.model.ProblemExecution
import com.techullurgy.codehorn.problems.domain.model.ProblemExample
import com.techullurgy.codehorn.problems.domain.model.TestCase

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
    /** Drivers + reference solutions. Without them the problem is listed but cannot be judged. */
    val execution: ProblemExecution? = null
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
    val execution: ProblemExecution? = null
)

data class ProblemSummaryDto(
    val id: String,
    val title: String,
    val slug: String,
    val difficulty: Difficulty,
    val category: String,
    val acceptanceRate: Double
)

/**
 * What the public sees of a problem: no reference solutions, no judge drivers, no driver templates and only the sample
 * testcases (hidden testcases stay hidden). Same shape as the frontend's `Problem`.
 */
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
    /** Names of the values of a testcase `input`, in order (one value per line), e.g. `nums`, `target`. Empty if not judgeable. */
    val inputNames: List<String> = emptyList()
) {
    companion object {
        fun from(p: Problem) = PublicProblemDto(
            p.id, p.title, p.slug, p.difficulty, p.category, p.acceptanceRate, p.description, p.examples, p.constraints,
            p.hints, p.editorial, p.solutionApproaches, p.starterCode, p.testcases.filter { it.isSample },
            p.execution?.inputNames.orEmpty()
        )
    }
}

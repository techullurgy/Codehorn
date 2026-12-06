package com.techullurgy.codehorn.problems.domain.model

/** Type of one input value of a problem, as written (as JSON) on one line of a testcase `input`. */
enum class ExecutionInputType { INT, INT_LIST, STRING }

/**
 * Everything the judge needs for one language, next to the user's own code:
 *  - [extraImports]: imports the starter code needs on top of the harness imports (e.g. `from typing import List`)
 *  - [solution]: the reference solution, named `OriginalSolution` / `original_<fn>` so it never clashes with the user's
 *  - [main]: the driver. It reads the testcase file, runs the reference and the user's solution, writes
 *    `/tmp/expected.txt` and `/tmp/actual.txt` and exits with CODE_ACCEPTED / CODE_WRONG_ANSWER.
 */
data class ExecutionDriver(
    val extraImports: String = "",
    val solution: String,
    val main: String
)

data class ProblemExecution(
    /** Names of the inputs, in the order of the lines of a testcase `input`. */
    val inputNames: List<String>,
    val inputTypes: List<ExecutionInputType>,
    /** Keyed by lowercase language: python, javascript, java, cpp. */
    val drivers: Map<String, ExecutionDriver>
)

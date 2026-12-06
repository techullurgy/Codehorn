package com.techullurgy.codehorn.problems.controllers

import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.common.responses.ProblemForExecutionResponse
import com.techullurgy.codehorn.problems.service.ProblemsService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * What code-execution-service needs to judge code. Service-to-service: the full variant contains the hidden
 * testcases and the reference solution, so it must NOT be routed publicly.
 */
@RestController
@RequestMapping("/problems/execution")
class ProblemForExecutionController(private val problemsService: ProblemsService) {

    /** Sample testcases only (the "Run" button). */
    @GetMapping("sample/{problemId}/{language}")
    fun getProblemForSampleExecution(
        @PathVariable("problemId") problemId: String,
        @PathVariable("language") language: Language
    ): ProblemForExecutionResponse = problemsService.getExecutionSpec(problemId, language, sampleOnly = true)

    /** All testcases (a submission). */
    @GetMapping("full/{problemId}/{language}")
    fun getProblemForFullExecution(
        @PathVariable("problemId") problemId: String,
        @PathVariable("language") language: Language
    ): ProblemForExecutionResponse = problemsService.getExecutionSpec(problemId, language, sampleOnly = false)
}

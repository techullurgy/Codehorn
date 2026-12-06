package com.techullurgy.codehorn.code_execution.controllers

import com.techullurgy.codehorn.code_execution.services.CodeExecutionService
import com.techullurgy.codehorn.code_execution.web.ExecutionException
import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.common.responses.LanguageExecutionResponse
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class ExecuteRequest(
    /** Problem slug (or id). */
    val problemId: String,
    val language: Language,
    val userCode: String,
    val executionId: String? = null
) {
    fun validate() {
        if (problemId.isBlank()) throw ExecutionException(HttpStatus.BAD_REQUEST, "INVALID_PROBLEM", "problemId must not be blank")
        if (userCode.isBlank()) throw ExecutionException(HttpStatus.BAD_REQUEST, "EMPTY_CODE", "userCode must not be blank")
    }
}

/** Public: the "Run" button. Sample testcases only, so hidden testcases never leave the platform. */
@RestController
@RequestMapping("/executions", "/api/executions")
class ExecutionController(private val service: CodeExecutionService) {

    @PostMapping("/sample")
    fun sample(@RequestBody request: ExecuteRequest): LanguageExecutionResponse {
        request.validate()
        return service.executeForSampleTestcases(request.problemId, request.language, request.userCode, request.executionId)
    }
}

/**
 * Service-to-service API for problem-submission-service. The answer contains expected / actual output of the hidden
 * testcases, so this must NOT be routed by the gateway.
 */
@RestController
@RequestMapping("/internal/executions", "/api/internal/executions")
class InternalExecutionController(private val service: CodeExecutionService) {

    @PostMapping("/full")
    fun full(@RequestBody request: ExecuteRequest): LanguageExecutionResponse {
        request.validate()
        return service.executeForFullTestcases(request.problemId, request.language, request.userCode, request.executionId)
    }
}

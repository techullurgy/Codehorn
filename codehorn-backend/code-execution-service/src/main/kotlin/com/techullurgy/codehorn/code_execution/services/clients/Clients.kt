package com.techullurgy.codehorn.code_execution.services.clients

import com.techullurgy.codehorn.code_execution.web.ExecutionException
import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.common.requests.ExecutionRequest
import com.techullurgy.codehorn.common.responses.LanguageExecutionResponse
import com.techullurgy.codehorn.common.responses.ProblemForExecutionResponse
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException

/** Where the testcases + reference solution + driver of a problem come from (problems-service). */
interface ProblemsSource {
    fun getProblemForExecution(problemRef: String, language: Language, full: Boolean): ProblemForExecutionResponse
}

/** Runs a built source file against testcases (the language execution services). */
interface LanguageRunner {
    fun execute(language: Language, request: ExecutionRequest): LanguageExecutionResponse
}

@Component
class ProblemsApiClient(@Qualifier("problemsRestClient") private val client: RestClient) : ProblemsSource {

    override fun getProblemForExecution(problemRef: String, language: Language, full: Boolean): ProblemForExecutionResponse {
        val kind = if (full) "full" else "sample"
        return try {
            client.get().uri("/problems/execution/{kind}/{problem}/{language}", kind, problemRef, language.name)
                .retrieve().body(ProblemForExecutionResponse::class.java)
                ?: throw unavailable("problems-service returned an empty answer")
        } catch (e: RestClientResponseException) {
            when (e.statusCode.value()) {
                404 -> throw ExecutionException(HttpStatus.NOT_FOUND, "PROBLEM_NOT_FOUND", "Problem $problemRef not found")
                422 -> throw ExecutionException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "LANGUAGE_NOT_SUPPORTED",
                    "Problem $problemRef cannot be judged in ${language.name}"
                )
                else -> throw unavailable("problems-service answered ${e.statusCode.value()}")
            }
        } catch (e: RestClientException) {
            throw unavailable("problems-service is not reachable: ${e.message}")
        }
    }

    private fun unavailable(message: String) = ExecutionException(HttpStatus.BAD_GATEWAY, "PROBLEMS_SERVICE_UNAVAILABLE", message)
}

/** The language execution services (`POST /api/v1/<language>/execute`). */
@Component
class LanguageExecutionClient(@Qualifier("languageRestClients") private val clients: Map<String, RestClient>) : LanguageRunner {

    override fun execute(language: Language, request: ExecutionRequest): LanguageExecutionResponse {
        val key = language.name.lowercase()
        val client = clients[key]
            ?: throw ExecutionException(HttpStatus.UNPROCESSABLE_ENTITY, "LANGUAGE_NOT_SUPPORTED", "No executor for ${language.name}")
        return try {
            client.post().uri("/api/v1/$key/execute").body(request).retrieve().body(LanguageExecutionResponse::class.java)
                ?: throw unavailable(key, "empty answer")
        } catch (e: RestClientResponseException) {
            throw unavailable(key, "answered ${e.statusCode.value()}")
        } catch (e: RestClientException) {
            throw unavailable(key, "not reachable: ${e.message}")
        }
    }

    private fun unavailable(language: String, why: String) =
        ExecutionException(HttpStatus.BAD_GATEWAY, "EXECUTION_SERVICE_UNAVAILABLE", "$language-execution-service $why")
}

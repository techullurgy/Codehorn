package com.techullurgy.codehorn.problem_submission.catalog

import com.techullurgy.codehorn.common.models.Difficulty
import com.techullurgy.codehorn.problem_submission.web.ServiceUnavailableException
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException

data class ProblemInfo(val id: String, val slug: String, val title: String, val difficulty: Difficulty)

/** What problems-service knows about a problem. */
interface ProblemCatalog {
    /** Null when there is no such problem. Throws [ServiceUnavailableException] when problems-service cannot say. */
    fun find(slug: String): ProblemInfo?
}

@Component
class HttpProblemCatalog(@Qualifier("problemsRestClient") private val client: RestClient) : ProblemCatalog {
    private data class ProblemBody(val id: String = "", val slug: String = "", val title: String = "", val difficulty: Difficulty = Difficulty.Easy)

    override fun find(slug: String): ProblemInfo? = try {
        client.get().uri("/api/problems/{slug}", slug).retrieve().body(ProblemBody::class.java)
            ?.let { ProblemInfo(it.id, it.slug.ifBlank { slug }, it.title, it.difficulty) }
    } catch (e: RestClientResponseException) {
        if (e.statusCode.value() == 404) null
        else throw ServiceUnavailableException("PROBLEMS_UNAVAILABLE", "problems-service answered ${e.statusCode.value()}")
    } catch (e: RestClientException) {
        throw ServiceUnavailableException("PROBLEMS_UNAVAILABLE", "problems-service is not reachable")
    }
}

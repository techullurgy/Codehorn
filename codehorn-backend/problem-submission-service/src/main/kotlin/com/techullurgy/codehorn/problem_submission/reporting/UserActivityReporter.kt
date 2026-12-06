package com.techullurgy.codehorn.problem_submission.reporting

import com.techullurgy.codehorn.problem_submission.catalog.ProblemInfo
import com.techullurgy.codehorn.problem_submission.domain.Submission
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

/** Tells user-service about a judged submission of a logged-in user (stats, streak, solved set, heatmap). Never throws. */
interface UserActivityReporter {
    fun record(problem: ProblemInfo, submission: Submission, status: String)
}

@Component
class HttpUserActivityReporter(@Qualifier("userRestClient") private val client: RestClient) : UserActivityReporter {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun record(problem: ProblemInfo, submission: Submission, status: String) {
        try {
            client.post().uri("/internal/users/{id}/activity", submission.userId)
                .body(
                    mapOf(
                        "problemId" to problem.id, "problemSlug" to problem.slug, "problemTitle" to problem.title,
                        "difficulty" to problem.difficulty.name, "status" to status,
                        "language" to submission.language.name.lowercase(),
                        "runtime" to submission.elapsedMillis, "memory" to 0.0
                    )
                )
                .retrieve().toBodilessEntity()
        } catch (e: Exception) {
            log.warn("Could not record activity of {} in user-service: {}", submission.userId, e.message)
        }
    }
}

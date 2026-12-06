package com.techullurgy.codehorn.problem_submission.reporting

import com.techullurgy.codehorn.problem_submission.config.SubmissionProperties
import com.techullurgy.codehorn.problem_submission.domain.Report
import com.techullurgy.codehorn.problem_submission.domain.ReportStatus
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import java.time.Instant

/** Tells contest-service / daily-challenge-service about a judged submission. Never throws. */
interface SubmissionReporter {
    fun reportToContest(contestId: String, userId: String, problemSlug: String, accepted: Boolean, submittedAt: Instant): Report
    fun reportToDailyChallenge(userId: String, problemSlug: String, accepted: Boolean, submittedAt: Instant): Report
}

/**
 * Both services expose an internal endpoint that is not routed by the gateway:
 *  - contest-service:         POST /internal/contests/{id}/submissions
 *  - daily-challenge-service: POST /internal/submissions
 * with body { userId, problemSlug, accepted, submittedAt }. `submittedAt` is when the user submitted, not when
 * judging finished, so a slow judge never moves a solve past the contest end or the midnight reset.
 */
@Component
class HttpSubmissionReporter(
    @Qualifier("contestRestClient") private val contest: RestClient,
    @Qualifier("dailyChallengeRestClient") private val daily: RestClient,
    private val props: SubmissionProperties
) : SubmissionReporter {

    override fun reportToContest(contestId: String, userId: String, problemSlug: String, accepted: Boolean, submittedAt: Instant) =
        post(contest, "/internal/contests/{id}/submissions", contestId, userId, problemSlug, accepted, submittedAt)

    override fun reportToDailyChallenge(userId: String, problemSlug: String, accepted: Boolean, submittedAt: Instant) =
        post(daily, "/internal/submissions", null, userId, problemSlug, accepted, submittedAt)

    private fun post(
        client: RestClient, uri: String, pathId: String?,
        userId: String, problemSlug: String, accepted: Boolean, submittedAt: Instant
    ): Report {
        val body = mapOf(
            "userId" to userId,
            "problemSlug" to problemSlug,
            "accepted" to accepted,
            "submittedAt" to submittedAt.toString()
        )
        var last = "no attempt made"
        repeat(props.reportAttempts.coerceAtLeast(1)) { attempt ->
            try {
                val spec = if (pathId != null) client.post().uri(uri, pathId) else client.post().uri(uri)
                val response = spec
                    .body(body)
                    .retrieve()
                    .body(Map::class.java)
                return Report(ReportStatus.REPORTED, response?.get("result")?.toString())
            } catch (e: RestClientResponseException) {
                if (e.statusCode.is4xxClientError) {
                    return Report(ReportStatus.REJECTED, "${e.statusCode.value()} ${e.responseBodyAsString.take(200)}")
                }
                last = "${e.statusCode.value()}"
            } catch (e: ResourceAccessException) {
                last = e.message ?: "connection error"
            }
            if (attempt < props.reportAttempts - 1 && props.reportRetryDelayMillis > 0) {
                Thread.sleep(props.reportRetryDelayMillis * (attempt + 1))
            }
        }
        return Report(ReportStatus.FAILED, "gave up after ${props.reportAttempts} attempts: $last")
    }
}

package com.techullurgy.codehorn.problem_submission.classify

import com.techullurgy.codehorn.problem_submission.domain.SubmissionKind
import com.techullurgy.codehorn.problem_submission.web.*
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException

data class Classification(val kind: SubmissionKind, val contestId: String? = null)

/** Decides what a submission is for. Rejects submissions that are not allowed (e.g. contest not live). */
interface SubmissionClassifier {
    fun classify(userId: String, problemSlug: String, contestId: String?): Classification
}

/**
 * The facts live in the owning services; this only asks and decides:
 *  - `contestId` given (the UI flags problems opened from a contest): `GET contest-service /contests/{id}`
 *      LIVE            -> CONTEST (user must be registered, problem must be in the contest)
 *      ENDED           -> PAST_CONTEST (problem must be in the contest)
 *      anything else   -> rejected, the contest is not running
 *  - otherwise: `GET daily-challenge-service /today`, the problem is today's challenge -> DAILY_CHALLENGE, else NORMAL.
 *    If the daily challenge service is down we fall back to NORMAL rather than blocking every submission.
 */
@Component
class HttpSubmissionClassifier(
    @Qualifier("contestRestClient") private val contest: RestClient,
    @Qualifier("dailyChallengeRestClient") private val daily: RestClient
) : SubmissionClassifier {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun classify(userId: String, problemSlug: String, contestId: String?): Classification =
        if (contestId != null) classifyContest(userId, problemSlug, contestId) else classifyOutsideContest(userId, problemSlug)

    private fun classifyContest(userId: String, problemSlug: String, contestId: String): Classification {
        val view = try {
            contest.get().uri("/contests/{id}", contestId).header("X-User-Id", userId)
                .retrieve().body(Map::class.java)
        } catch (e: RestClientResponseException) {
            if (e.statusCode.value() == 404) throw NotFoundException("CONTEST_NOT_FOUND", "Contest $contestId not found")
            throw unavailable(e)
        } catch (e: RestClientException) {
            throw unavailable(e)
        } ?: throw ServiceUnavailableException("CONTEST_SERVICE_UNAVAILABLE", "contest-service returned an empty answer")

        val problems = (view["problems"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.get("problemSlug")?.toString() }
        return when (val status = view["status"]?.toString()) {
            "LIVE" -> {
                if (problemSlug !in problems) throw BadRequestException("PROBLEM_NOT_IN_CONTEST", "$problemSlug is not part of this contest")
                if (view["registered"] != true) {
                    throw ConflictException("NOT_REGISTERED", "You are not registered for this contest")
                }
                Classification(SubmissionKind.CONTEST, contestId)
            }
            "ENDED" -> {
                if (problemSlug !in problems) throw BadRequestException("PROBLEM_NOT_IN_CONTEST", "$problemSlug is not part of this contest")
                Classification(SubmissionKind.PAST_CONTEST, contestId)
            }
            else -> throw ConflictException("CONTEST_NOT_LIVE", "Contest $contestId is not running (status: $status)")
        }
    }

    private fun classifyOutsideContest(userId: String, problemSlug: String): Classification = try {
        val today = daily.get().uri("/today").header("X-User-Id", userId).retrieve().body(Map::class.java)
        if (today?.get("problemSlug") == problemSlug) Classification(SubmissionKind.DAILY_CHALLENGE)
        else Classification(SubmissionKind.NORMAL)
    } catch (e: RestClientException) {
        log.warn("daily-challenge-service unavailable, treating {} as a normal submission: {}", problemSlug, e.message)
        Classification(SubmissionKind.NORMAL)
    }

    private fun unavailable(e: Exception) = ServiceUnavailableException(
        "CONTEST_SERVICE_UNAVAILABLE", "Could not check the contest right now, try again: ${e.message}"
    )
}

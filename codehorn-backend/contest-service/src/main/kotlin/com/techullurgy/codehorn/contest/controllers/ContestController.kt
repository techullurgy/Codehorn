package com.techullurgy.codehorn.contest.controllers

import com.techullurgy.codehorn.contest.domain.model.ContestStatus
import com.techullurgy.codehorn.contest.dto.*
import com.techullurgy.codehorn.contest.service.ContestService
import com.techullurgy.codehorn.contest.service.LeaderboardService
import com.techullurgy.codehorn.contest.web.Caller
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

/**
 * Public contest APIs. Mounted at `/`, `/contests` and `/api/contests` (the gateway strips the leading `/contest`
 * segment, so the public URL is e.g. `/contest/{id}`).
 */
@RestController
@RequestMapping("", "/contests", "/api/contests")
class ContestController(
    private val contests: ContestService,
    private val leaderboard: LeaderboardService
) {
    @GetMapping("", "/")
    fun list(@RequestParam(required = false) status: ContestStatus?): List<ContestSummaryDto> = contests.list(status)

    @GetMapping("/{id}")
    fun get(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable id: String
    ): ContestDetailDto = contests.get(id, Caller.of(userId))

    /** Registered + attending (live) counts. */
    @GetMapping("/{id}/stats")
    fun stats(@PathVariable id: String): ContestStatsDto = contests.stats(id)

    @PostMapping("/{id}/register")
    fun register(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable id: String,
        @RequestBody(required = false) body: RegisterRequest?
    ): ResponseEntity<ContestDetailDto> =
        ResponseEntity.status(HttpStatus.CREATED).body(contests.register(Caller.of(userId), id, body?.displayName))

    @DeleteMapping("/{id}/register")
    fun unregister(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable id: String
    ): ContestDetailDto = contests.unregister(Caller.of(userId), id)

    @GetMapping("/{id}/leaderboard")
    fun leaderboard(
        @PathVariable id: String,
        @RequestParam(required = false) limit: Int?,
        @RequestParam(defaultValue = "0") offset: Int
    ): LeaderboardDto = leaderboard.snapshot(id, limit, offset)

    /**
     * Live leaderboard (Server-Sent Events). Events: `leaderboard` ({leaderboard, me}) and `stats`.
     * The user comes from `X-User-Id`, which the gateway sets from the token (for EventSource, which cannot send
     * headers, the gateway also accepts `?access_token=`). A user id given in the URL is NOT trusted.
     * Connecting as a registered user counts that user as attending.
     */
    @GetMapping("/{id}/leaderboard/stream", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun stream(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable id: String
    ): SseEmitter = leaderboard.stream(id, userId?.trim()?.takeIf { it.isNotEmpty() })
}

/** Admin APIs. Authorization is auth-service's job: it must only let admins through the `/admin` prefix. */
@RestController
@RequestMapping("/admin/contests", "/api/admin/contests")
class ContestAdminController(private val contests: ContestService) {

    /** Queue up a new contest. */
    @PostMapping
    fun create(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestBody request: CreateContestRequest
    ): ResponseEntity<ContestDetailDto> =
        ResponseEntity.status(HttpStatus.CREATED).body(contests.create(Caller.of(userId), request))

    /** Includes the problems even before the contest is live. */
    @GetMapping("/{id}")
    fun get(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable id: String
    ): ContestDetailDto = contests.getForAdmin(id, Caller.of(userId))

    @DeleteMapping("/{id}")
    fun cancel(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable id: String
    ): ContestDetailDto = contests.cancel(Caller.of(userId), id)
}

/**
 * Service-to-service API for problem-submission-service. Must NOT be routed by the gateway;
 * only other services should reach the `/internal` prefix.
 */
@RestController
@RequestMapping("/internal/contests", "/api/internal/contests")
class ContestInternalController(private val leaderboard: LeaderboardService) {

    /** A judged contest submission. */
    @PostMapping("/{id}/submissions")
    fun submission(
        @PathVariable id: String,
        @RequestBody request: ContestSubmissionRequest
    ): ContestSubmissionResponse = leaderboard.recordSubmission(id, request)
}

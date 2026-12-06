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

/** Mounted at `/`, `/contests` and `/api/contests` (the gateway strips the leading `/contest` segment, so the public URL is e.g. `/contest/{id}`). */
@RestController
@RequestMapping("", "/contests", "/api/contests")
class ContestController(
    private val contests: ContestService,
    private val leaderboard: LeaderboardService
) {
    // --- admin: queue up a contest ---

    @PostMapping
    fun create(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @RequestBody request: CreateContestRequest
    ): ResponseEntity<ContestDetailDto> =
        ResponseEntity.status(HttpStatus.CREATED).body(contests.create(Caller.of(userId, role), request))

    @DeleteMapping("/{id}")
    fun cancel(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @PathVariable id: String
    ): ContestDetailDto = contests.cancel(Caller.of(userId, role), id)

    // --- contest page ---

    @GetMapping
    fun list(@RequestParam(required = false) status: ContestStatus?): List<ContestSummaryDto> = contests.list(status)

    @GetMapping("/{id}")
    fun get(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @PathVariable id: String
    ): ContestDetailDto = contests.get(id, Caller.of(userId, role))

    /** Registered + attending (live) counts. */
    @GetMapping("/{id}/stats")
    fun stats(@PathVariable id: String): ContestStatsDto = contests.stats(id)

    // --- registration ---

    @PostMapping("/{id}/register")
    fun register(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @PathVariable id: String,
        @RequestBody(required = false) body: RegisterRequest?
    ): ResponseEntity<ContestDetailDto> =
        ResponseEntity.status(HttpStatus.CREATED).body(contests.register(Caller.of(userId, role), id, body?.displayName))

    @DeleteMapping("/{id}/register")
    fun unregister(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @PathVariable id: String
    ): ContestDetailDto = contests.unregister(Caller.of(userId, role), id)

    // --- leaderboard ---

    @GetMapping("/{id}/leaderboard")
    fun leaderboard(
        @PathVariable id: String,
        @RequestParam(required = false) limit: Int?,
        @RequestParam(defaultValue = "0") offset: Int
    ): LeaderboardDto = leaderboard.snapshot(id, limit, offset)

    /**
     * Live leaderboard (Server-Sent Events). Events: `leaderboard` ({leaderboard, me}) and `stats`.
     * Browsers' EventSource cannot set headers, so the user id may also come as `?userId=`.
     * Connecting as a registered user counts that user as attending.
     */
    @GetMapping("/{id}/leaderboard/stream", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun stream(
        @RequestHeader("X-User-Id", required = false) userIdHeader: String?,
        @RequestParam(name = "userId", required = false) userIdParam: String?,
        @PathVariable id: String
    ): SseEmitter = leaderboard.stream(id, (userIdHeader ?: userIdParam)?.trim()?.takeIf { it.isNotEmpty() })

    // --- internal: submission services report judged contest submissions here ---

    @PostMapping("/{id}/submissions")
    fun submission(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @PathVariable id: String,
        @RequestBody request: ContestSubmissionRequest
    ): ContestSubmissionResponse = leaderboard.recordSubmission(Caller.of(userId, role), id, request)
}

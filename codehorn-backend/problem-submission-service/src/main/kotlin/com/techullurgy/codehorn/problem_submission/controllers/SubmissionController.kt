package com.techullurgy.codehorn.problem_submission.controllers

import com.techullurgy.codehorn.problem_submission.dto.CreateSubmissionRequest
import com.techullurgy.codehorn.problem_submission.dto.SubmissionDto
import com.techullurgy.codehorn.problem_submission.service.SubmissionService
import com.techullurgy.codehorn.problem_submission.web.Caller
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/**
 * Reachable at `/`, `/submissions` and `/api/submissions` (the gateway strips the leading `/problem-submission`
 * segment, so the public URL is e.g. `POST /problem-submission`).
 */
@RestController
@RequestMapping("", "/submissions", "/api/submissions")
class SubmissionController(private val service: SubmissionService) {

    /** Returns 202 right away; poll `GET /{id}` until `status` is JUDGED. */
    @PostMapping("", "/")
    fun submit(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestBody request: CreateSubmissionRequest
    ): ResponseEntity<SubmissionDto> =
        ResponseEntity.status(HttpStatus.ACCEPTED).body(service.submit(Caller.of(userId), request))

    @GetMapping("/{id}")
    fun get(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable id: String
    ): SubmissionDto = service.get(Caller.of(userId), id)

    @GetMapping("", "/")
    fun mine(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestParam(required = false) problemSlug: String?
    ): List<SubmissionDto> = service.listMine(Caller.of(userId), problemSlug)
}

package com.techullurgy.codehorn.users.controllers

import com.techullurgy.codehorn.users.dto.*
import com.techullurgy.codehorn.users.service.UserService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping
class UserController(
    private val userService: UserService
) {

    @GetMapping("/{userId}", "/api/users/{userId}", "/users/{userId}")
    suspend fun getUserProfile(@PathVariable userId: String): ResponseEntity<UserProfileDto> {
        val profile = userService.getUserProfile(userId)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(profile)
    }

    @GetMapping("/{userId}/dashboard", "/api/users/{userId}/dashboard", "/users/{userId}/dashboard")
    suspend fun getUserDashboard(@PathVariable userId: String): ResponseEntity<UserDashboardDto> {
        val dashboard = userService.getUserDashboard(userId)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(dashboard)
    }

    @GetMapping("/{userId}/submissions", "/api/users/{userId}/submissions", "/users/{userId}/submissions")
    suspend fun getUserSubmissions(@PathVariable userId: String): ResponseEntity<List<RecentSubmissionDto>> {
        val submissions = userService.getUserSubmissions(userId)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(submissions)
    }

    @GetMapping("/{userId}/solved", "/api/users/{userId}/solved", "/users/{userId}/solved")
    suspend fun getUserSolvedProblemIds(@PathVariable userId: String): ResponseEntity<Set<String>> {
        val solved = userService.getUserSolvedProblemIds(userId)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(solved)
    }

    /** Only the owner edits a profile. Who the caller is comes from the gateway (`X-User-Id`, set from the token). */
    @PutMapping("/{userId}/profile", "/api/users/{userId}/profile", "/users/{userId}/profile")
    suspend fun updateProfile(
        @RequestHeader("X-User-Id", required = false) callerId: String?,
        @PathVariable userId: String,
        @RequestBody request: UpdateUserProfileRequest
    ): ResponseEntity<UserProfileDto> {
        if (callerId.isNullOrBlank()) throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required")
        val target = userService.getUserProfile(userId)
        if (target != null && target.userId != callerId) throw ResponseStatusException(HttpStatus.FORBIDDEN, "Not your profile")
        val updated = userService.updateProfile(userId, request)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(updated)
    }
}

/**
 * Service-to-service API (auth-service, problem-submission-service). Under `/internal`, which the gateway never routes.
 */
@RestController
@RequestMapping("/internal/users")
class InternalUserController(private val userService: UserService) {

    /** Creates the profile of a newly registered user. Idempotent. */
    @PostMapping("")
    suspend fun ensureProfile(@RequestBody request: EnsureUserRequest): ResponseEntity<UserProfileDto> =
        ResponseEntity.status(HttpStatus.CREATED).body(userService.ensureProfile(request))

    /** A judged submission of a logged-in user: updates stats, streak, solved set and heatmap. */
    @PostMapping("/{userId}/activity")
    suspend fun recordActivity(
        @PathVariable userId: String,
        @RequestBody request: RecordActivityRequest
    ): ResponseEntity<UserDashboardDto> {
        val updated = userService.recordActivity(userId, request)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.status(HttpStatus.CREATED).body(updated)
    }
}

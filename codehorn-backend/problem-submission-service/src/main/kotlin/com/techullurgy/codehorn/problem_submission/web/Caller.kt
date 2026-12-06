package com.techullurgy.codehorn.problem_submission.web

/**
 * Who is calling. Authentication and authorization live in auth-service (enforced at the gateway); this service
 * only reads the user id the gateway forwards in `X-User-Id`.
 */
data class Caller(val userId: String?) {
    val isAnonymous: Boolean get() = userId == null

    fun requireUser(): String = userId?.takeIf { it.isNotBlank() }
        ?: throw UnauthorizedException("X-User-Id header is required")

    companion object {
        fun of(userId: String?): Caller = Caller(userId?.trim()?.takeIf { it.isNotEmpty() })
    }
}

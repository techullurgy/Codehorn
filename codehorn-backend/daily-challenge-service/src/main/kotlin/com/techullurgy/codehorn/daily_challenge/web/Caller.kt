package com.techullurgy.codehorn.daily_challenge.web

/**
 * Who is calling. Authentication and authorization live in auth-service (enforced at the gateway); this service
 * only reads the user id the gateway forwards in `X-User-Id`. Admin-only endpoints live under the `/admin` prefix and
 * internal service-to-service endpoints under the `/internal` prefix so auth can protect them by path.
 */
data class Caller(val userId: String?) {
    fun requireUser(): String = userId?.takeIf { it.isNotBlank() }
        ?: throw UnauthorizedException("X-User-Id header is required")

    companion object {
        fun of(userId: String?): Caller = Caller(userId?.trim()?.takeIf { it.isNotEmpty() })
    }
}

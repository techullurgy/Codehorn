package com.techullurgy.codehorn.daily_challenge.web

enum class Role { USER, ADMIN, SERVICE }

/**
 * The calling identity. Auth is not implemented yet, so the gateway / auth-service is expected to
 * forward `X-User-Id` and `X-User-Role` (USER | ADMIN | SERVICE) once it is.
 */
data class Caller(val userId: String?, val role: Role) {
    fun requireUser(): String = userId?.takeIf { it.isNotBlank() }
        ?: throw UnauthorizedException("X-User-Id header is required")

    fun requireAdmin(): String {
        val id = requireUser()
        if (role != Role.ADMIN) throw ForbiddenException("ADMIN_ONLY", "Only admins can do this")
        return id
    }

    fun requireServiceOrAdmin() {
        if (role != Role.ADMIN && role != Role.SERVICE) {
            throw ForbiddenException("SERVICE_ONLY", "Only internal services or admins can do this")
        }
    }

    val isAdmin: Boolean get() = role == Role.ADMIN

    companion object {
        fun of(userId: String?, role: String?): Caller = Caller(
            userId = userId?.trim()?.takeIf { it.isNotEmpty() },
            role = Role.entries.firstOrNull { it.name.equals(role?.trim(), ignoreCase = true) } ?: Role.USER
        )
    }
}

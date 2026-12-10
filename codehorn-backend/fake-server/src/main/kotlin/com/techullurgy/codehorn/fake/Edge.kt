package com.techullurgy.codehorn.fake

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.util.AntPathMatcher
import org.springframework.web.filter.OncePerRequestFilter

/**
 * What the real gateway does before a request reaches a service, plus the planned failures of [Faults]:
 *  - planned failures first (so they can imitate a dead gateway or a dead service),
 *  - only `/api/...` exists; anything with an `internal` path segment is a 404,
 *  - a Bearer token (or `?access_token=` for event streams) that does not verify is a 401 INVALID_TOKEN,
 *  - administrator paths need an ADMIN (401 for anonymous callers, 403 for others),
 *  - everything else is open, anonymous callers included.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class EdgeFilter(private val accounts: Accounts, private val faults: Faults) : OncePerRequestFilter() {
    private val ant = AntPathMatcher()

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val path = request.requestURI
        if (request.method == "OPTIONS" || path.startsWith("/__fake") || path.startsWith("/actuator")) return chain.doFilter(request, response)

        faults.rules.firstOrNull { (it.method == null || it.method.equals(request.method, true)) && ant.match(it.path, path) && (it.remaining ?: 1) > 0 }
            ?.let { rule ->
                rule.remaining = rule.remaining?.minus(1)
                if (rule.delayMillis > 0) Thread.sleep(rule.delayMillis)
                return reply(response, rule.status, rule.body ?: """{"code":"FAKE_FAULT","message":"Planned failure ${rule.status}"}""")
            }

        val segments = path.split('/').filter { it.isNotEmpty() }
        if (segments.firstOrNull() != "api" || "internal" in segments) return reply(response, 404, """{"code":"NOT_FOUND","message":"Not found"}""")

        val token = request.getHeader("Authorization")?.takeIf { it.startsWith("Bearer ", true) }?.substring(7)?.trim()
            ?: request.getParameter("access_token")
        if (token != null) {
            val principal = accounts.verify(token)
                ?: return reply(response, 401, """{"code":"INVALID_TOKEN","message":"Token is invalid or expired"}""")
            request.setAttribute(PRINCIPAL_ATTRIBUTE, principal)
        }

        if (needsAdmin(request.method, segments)) {
            val p = request.principal()
                ?: return reply(response, 401, """{"code":"UNAUTHENTICATED","message":"Login required"}""")
            if (p.role != Role.ADMIN) return reply(response, 403, """{"code":"FORBIDDEN","message":"Administrators only"}""")
        }
        chain.doFilter(request, response)
    }

    private fun needsAdmin(method: String, s: List<String>): Boolean {
        if (s.getOrNull(1) == "admin") return true
        if (s.getOrNull(1) != "problems") return false
        if (method != "GET") return true
        return s.getOrNull(2) == "execution" || s.getOrNull(3) in setOf("testcases", "templates", "solutions")
    }

    private fun reply(response: HttpServletResponse, status: Int, body: String) {
        response.status = status
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.writer.write(body)
    }
}

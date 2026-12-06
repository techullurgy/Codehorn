package com.techullurgy.codehorn.gateway

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.cloud.client.loadbalancer.LoadBalanced
import org.springframework.cloud.gateway.filter.GatewayFilterChain
import org.springframework.cloud.gateway.filter.GlobalFilter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.util.UriComponentsBuilder
import reactor.core.publisher.Mono
import java.time.Duration

@ConfigurationProperties(prefix = "gateway")
data class GatewayProperties(
    /** auth-service. Default is its Consul service id. */
    val authUrl: String = "http://auth-service",
    val loadBalanced: Boolean = true,
    val verifyTimeout: Duration = Duration.ofSeconds(5)
)

@Configuration
class GatewayClientConfig {
    @Bean
    @LoadBalanced
    @ConditionalOnProperty("gateway.load-balanced", matchIfMissing = true)
    fun loadBalancedWebClientBuilder(): WebClient.Builder = WebClient.builder()

    @Bean
    @ConditionalOnProperty("gateway.load-balanced", havingValue = "false")
    fun plainWebClientBuilder(): WebClient.Builder = WebClient.builder()
}

data class VerifiedUser(val userId: String, val username: String, val role: String)

/**
 * The single place where the edge enforces who may do what. Who someone IS is decided by auth-service: every
 * token is verified there. Services behind the gateway only read `X-User-Id` (and `X-User-Role`), which only this
 * filter sets.
 *
 *  1. Anything below `/internal` is never reachable from outside.
 *  2. Identity headers sent by the client are dropped.
 *  3. A token (`Authorization: Bearer ...`, or `?access_token=` for EventSource which cannot send headers) is verified
 *     by auth-service; a bad one is a 401. No token is fine: public endpoints and anonymous run/submit work.
 *  4. Administration needs the ADMIN role: everything below `/api/admin`, changing problems, and the endpoints that expose hidden
 *     testcases and reference solutions.
 */
@Component
class EdgeSecurityFilter(
    builder: WebClient.Builder,
    private val props: GatewayProperties
) : GlobalFilter, Ordered {
    private val log = LoggerFactory.getLogger(javaClass)
    private val auth: WebClient = builder.clone().baseUrl(props.authUrl).build()

    override fun getOrder(): Int = Ordered.HIGHEST_PRECEDENCE + 10

    override fun filter(exchange: ServerWebExchange, chain: GatewayFilterChain): Mono<Void> {
        val request = exchange.request
        val path = request.path.value()

        if (path.split("/").contains("internal")) return reply(exchange, HttpStatus.NOT_FOUND, "NOT_FOUND", "No such endpoint")

        val token = bearerToken(request.headers) ?: request.queryParams.getFirst("access_token")?.takeIf { it.isNotBlank() }
        val identity: Mono<VerifiedUser> = if (token == null) Mono.empty() else verify(token)

        return identity
            .map { Result(it, null) }
            .onErrorResume(Rejected::class.java) { Mono.just(Result(null, it)) }
            .defaultIfEmpty(Result(null, null))
            .flatMap { result ->
                val rejected = result.rejected
                val user = result.user
                when {
                    rejected != null -> reply(exchange, rejected.status, rejected.code, rejected.message)
                    requiresAdmin(request.method, path) && user == null ->
                        reply(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Login required")
                    requiresAdmin(request.method, path) && user?.role != "ADMIN" ->
                        reply(exchange, HttpStatus.FORBIDDEN, "FORBIDDEN", "Administrators only")
                    else -> chain.filter(exchange.mutate().request(forward(exchange, user)).build())
                }
            }
    }

    private fun forward(exchange: ServerWebExchange, user: VerifiedUser?) = exchange.request.mutate()
        .headers { h ->
            h.remove(USER_ID); h.remove(USER_ROLE)
            if (user != null) { h.set(USER_ID, user.userId); h.set(USER_ROLE, user.role) }
        }
        .uri(
            UriComponentsBuilder.fromUri(exchange.request.uri).replaceQueryParam("access_token").build(true).toUri()
        )
        .build()

    private fun verify(token: String): Mono<VerifiedUser> =
        auth.post().uri("/internal/auth/verify").contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("token" to token))
            .retrieve().bodyToMono(VerifiedUser::class.java)
            .timeout(props.verifyTimeout)
            .onErrorMap { e ->
                if (e is WebClientResponseException && e.statusCode.value() == 401) Rejected(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Token is invalid or expired")
                else {
                    log.warn("auth-service could not verify a token: {}", e.message)
                    Rejected(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Authentication is temporarily unavailable")
                }
            }

    private class Rejected(val status: HttpStatus, val code: String, override val message: String) : RuntimeException(message, null, false, false)
    private class Result(val user: VerifiedUser?, val rejected: Rejected?)

    private fun bearerToken(headers: HttpHeaders): String? =
        headers.getFirst(HttpHeaders.AUTHORIZATION)?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }?.substring(7)?.trim()?.takeIf { it.isNotEmpty() }

    private fun reply(exchange: ServerWebExchange, status: HttpStatus, code: String, message: String): Mono<Void> {
        val response = exchange.response
        response.statusCode = status
        response.headers.contentType = MediaType.APPLICATION_JSON
        val body = """{"code":"$code","message":"$message"}""".toByteArray()
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)))
    }

    companion object {
        const val USER_ID = "X-User-Id"
        const val USER_ROLE = "X-User-Role"
        private val HIDDEN_PROBLEM_DATA = Regex("^/api/problems/[^/]+/(testcases|templates|solutions)/?$")

        fun requiresAdmin(method: HttpMethod, path: String): Boolean =
            path == "/api/admin" || path.startsWith("/api/admin/") ||
                (path == "/api/problems" || path.startsWith("/api/problems/")) &&
                (method != HttpMethod.GET && method != HttpMethod.HEAD && method != HttpMethod.OPTIONS ||
                    HIDDEN_PROBLEM_DATA.matches(path) || path.startsWith("/api/problems/execution"))
    }
}

package com.techullurgy.codehorn.gateway

import org.springframework.cloud.gateway.route.RouteLocator
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * The public API, everything under `/api`. What is deliberately NOT routed: everything below `/internal` of every service, the
 * language execution services (only code-execution-service talks to them) and the old per-service prefixes.
 *
 * Who may call what is decided in [EdgeSecurityFilter], not here.
 */
@Configuration
class CodehornGatewayRouterConfiguration {
    @Bean
    fun routes(builder: RouteLocatorBuilder): RouteLocator = builder.routes()
        .route("auth") { it.path("/api/auth/**").uri("lb://auth-service") }
        .route("users") { it.path("/api/users/**").uri("lb://user-service") }
        .route("problems") { it.path("/api/problems", "/api/problems/**").uri("lb://problems-service") }
        // "Run" button: sample or custom testcases, nothing is stored.
        .route("run") { r ->
            r.path("/api/run").filters { f -> f.setPath("/api/executions/run") }.uri("lb://code-execution-service")
        }
        // "Submit" button: judged against all testcases, answers when judged.
        .route("submit") { it.path("/api/submit").uri("lb://problem-submission-service") }
        .route("submissions") { it.path("/api/submissions", "/api/submissions/**").uri("lb://problem-submission-service") }
        .route("contests") { it.path("/api/contests", "/api/contests/**").uri("lb://contest-service") }
        .route("daily-challenge") { it.path("/api/daily-challenge", "/api/daily-challenge/**").uri("lb://daily-challenge-service") }
        // Administration (ADMIN only, see EdgeSecurityFilter)
        .route("admin-contests") { r ->
            r.path("/api/admin/contests", "/api/admin/contests/**")
                .filters { f -> f.rewritePath("/api/admin/(?<rest>.*)", "/admin/\${rest}") }
                .uri("lb://contest-service")
        }
        .route("admin-daily-challenge") { r ->
            r.path("/api/admin/daily-challenge", "/api/admin/daily-challenge/**")
                .filters { f -> f.rewritePath("/api/admin/daily-challenge/?(?<rest>.*)", "/admin/\${rest}") }
                .uri("lb://daily-challenge-service")
        }
        .build()
}

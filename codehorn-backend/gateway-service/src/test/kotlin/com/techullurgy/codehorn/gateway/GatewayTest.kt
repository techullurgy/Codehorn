package com.techullurgy.codehorn.gateway

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.*
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.options
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.cloud.client.DefaultServiceInstance
import org.springframework.cloud.client.ServiceInstance
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier
import org.springframework.context.annotation.Bean
import org.springframework.core.env.Environment
import org.springframework.test.web.reactive.server.WebTestClient
import reactor.core.publisher.Flux

private const val MOCK_PORT = 4857
private val SERVICES = listOf(
    "auth-service", "user-service", "problems-service", "code-execution-service", "problem-submission-service",
    "contest-service", "daily-challenge-service"
)

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["spring.cloud.consul.enabled=false", "spring.cloud.consul.discovery.enabled=false"]
)
@LoadBalancerClients(
    LoadBalancerClient("auth-service", configuration = [AnyServiceConfig::class]),
    LoadBalancerClient("user-service", configuration = [AnyServiceConfig::class]),
    LoadBalancerClient("problems-service", configuration = [AnyServiceConfig::class]),
    LoadBalancerClient("code-execution-service", configuration = [AnyServiceConfig::class]),
    LoadBalancerClient("problem-submission-service", configuration = [AnyServiceConfig::class]),
    LoadBalancerClient("contest-service", configuration = [AnyServiceConfig::class]),
    LoadBalancerClient("daily-challenge-service", configuration = [AnyServiceConfig::class])
)
class GatewayTest {

    @LocalServerPort
    private var port: Int = 0

    private lateinit var client: WebTestClient

    companion object {
        private lateinit var wireMock: WireMockServer

        @BeforeAll
        @JvmStatic
        fun start() {
            wireMock = WireMockServer(options().port(MOCK_PORT))
            wireMock.start()
            configureFor("localhost", MOCK_PORT)
        }

        @AfterAll
        @JvmStatic
        fun stop() = wireMock.stop()
    }

    @BeforeEach
    fun setUp() {
        wireMock.resetAll()
        client = WebTestClient.bindToServer().baseUrl("http://localhost:$port").build()
        // service behind the gateway: answers 200 to everything it is asked
        stubFor(any(anyUrl()).atPriority(10).willReturn(aResponse().withStatus(200).withBody("OK")))
        stubFor(post(urlEqualTo("/internal/auth/verify")).withRequestBody(containing("user-token")).willReturn(
            aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                .withBody("""{"userId":"u-1","username":"alice","role":"USER"}""")))
        stubFor(post(urlEqualTo("/internal/auth/verify")).withRequestBody(containing("admin-token")).willReturn(
            aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                .withBody("""{"userId":"a-1","username":"root","role":"ADMIN"}""")))
        stubFor(post(urlEqualTo("/internal/auth/verify")).withRequestBody(containing("bad-token")).willReturn(aResponse().withStatus(401)))
    }

    @Test
    fun `public api is routed without any token`() {
        client.get().uri("/api/problems").exchange().expectStatus().isOk.expectBody(String::class.java).isEqualTo("OK")
        client.get().uri("/api/problems/two-sum").exchange().expectStatus().isOk
        client.get().uri("/api/contests").exchange().expectStatus().isOk
        client.get().uri("/api/daily-challenge/today").exchange().expectStatus().isOk
        client.post().uri("/api/auth/login").bodyValue("{}").exchange().expectStatus().isOk
        verify(getRequestedFor(urlEqualTo("/api/problems")))
        verify(getRequestedFor(urlEqualTo("/api/contests")))
        verify(0, postRequestedFor(urlEqualTo("/internal/auth/verify")))
    }

    @Test
    fun `run and submit reach the right endpoints`() {
        client.post().uri("/api/run").bodyValue("{}").exchange().expectStatus().isOk
        client.post().uri("/api/submit").bodyValue("{}").exchange().expectStatus().isOk
        verify(postRequestedFor(urlEqualTo("/api/executions/run")))
        verify(postRequestedFor(urlEqualTo("/api/submit")))
    }

    @Test
    fun `anything below internal is not reachable from outside`() {
        client.post().uri("/api/internal/executions/full").bodyValue("{}").exchange().expectStatus().isNotFound
        client.get().uri("/api/contests/internal/x").exchange().expectStatus().isNotFound
        client.get().uri("/internal/users").exchange().expectStatus().isNotFound
        verify(0, anyRequestedFor(urlMatching("/internal/(?!auth).*")))
    }

    @Test
    fun `the language execution services and old prefixes are not routed`() {
        client.post().uri("/api/v1/python/execute").bodyValue("{}").exchange().expectStatus().isNotFound
        client.get().uri("/python-execution/x").exchange().expectStatus().isNotFound
        client.get().uri("/problems").exchange().expectStatus().isNotFound
    }

    @Test
    fun `identity headers come from the verified token only`() {
        // anonymous: a spoofed identity is dropped
        client.get().uri("/api/contests").header("X-User-Id", "victim").header("X-User-Role", "ADMIN").exchange().expectStatus().isOk
        verify(getRequestedFor(urlEqualTo("/api/contests")).withoutHeader("X-User-Id").withoutHeader("X-User-Role"))

        wireMock.resetRequests()
        client.get().uri("/api/contests/c1/leaderboard").header("Authorization", "Bearer user-token").header("X-User-Id", "victim")
            .exchange().expectStatus().isOk
        verify(getRequestedFor(urlEqualTo("/api/contests/c1/leaderboard")).withHeader("X-User-Id", equalTo("u-1")).withHeader("X-User-Role", equalTo("USER")))
    }

    @Test
    fun `event streams can authenticate with a query parameter`() {
        client.get().uri("/api/contests/c1/leaderboard/stream?access_token=user-token&x=1").exchange().expectStatus().isOk
        verify(getRequestedFor(urlEqualTo("/api/contests/c1/leaderboard/stream?x=1")).withHeader("X-User-Id", equalTo("u-1")))
    }

    @Test
    fun `a bad token is refused, never treated as anonymous`() {
        client.get().uri("/api/contests").header("Authorization", "Bearer bad-token").exchange().expectStatus().isUnauthorized
        verify(0, getRequestedFor(urlEqualTo("/api/contests")))
    }

    @Test
    fun `administration needs the admin role`() {
        val create = "/api/admin/contests"
        client.post().uri(create).bodyValue("{}").exchange().expectStatus().isUnauthorized
        client.post().uri(create).header("Authorization", "Bearer user-token").bodyValue("{}").exchange().expectStatus().isForbidden
        verify(0, postRequestedFor(urlEqualTo("/admin/contests")))

        client.post().uri(create).header("Authorization", "Bearer admin-token").bodyValue("{}").exchange().expectStatus().isOk
        verify(postRequestedFor(urlEqualTo("/admin/contests")).withHeader("X-User-Role", equalTo("ADMIN")))

        client.put().uri("/api/admin/daily-challenge/2026-01-01").header("Authorization", "Bearer admin-token").bodyValue("{}").exchange().expectStatus().isOk
        verify(putRequestedFor(urlEqualTo("/admin/2026-01-01")))
    }

    @Test
    fun `changing problems and reading hidden problem data is for admins`() {
        client.post().uri("/api/problems").bodyValue("{}").exchange().expectStatus().isUnauthorized
        client.delete().uri("/api/problems/two-sum").header("Authorization", "Bearer user-token").exchange().expectStatus().isForbidden
        client.get().uri("/api/problems/two-sum/solutions").header("Authorization", "Bearer user-token").exchange().expectStatus().isForbidden
        client.get().uri("/api/problems/two-sum/testcases").exchange().expectStatus().isUnauthorized
        client.get().uri("/api/problems/execution/full/two-sum/PYTHON").header("Authorization", "Bearer user-token").exchange().expectStatus().isForbidden
        client.post().uri("/api/problems").header("Authorization", "Bearer admin-token").bodyValue("{}").exchange().expectStatus().isOk
        client.get().uri("/api/problems/two-sum/solutions").header("Authorization", "Bearer admin-token").exchange().expectStatus().isOk
    }

    @Test
    fun `auth down is a 503 for requests with a token but not for anonymous ones`() {
        stubFor(post(urlEqualTo("/internal/auth/verify")).atPriority(1).willReturn(aResponse().withStatus(500)))
        client.get().uri("/api/contests").header("Authorization", "Bearer user-token").exchange().expectStatus().isEqualTo(503)
        client.get().uri("/api/contests").exchange().expectStatus().isOk
    }
}

/** Every service id resolves to the one WireMock server. */
private class AnyServiceConfig {
    @Bean
    fun supplier(env: Environment): ServiceInstanceListSupplier {
        val id = env.getProperty("loadbalancer.client.name") ?: "unknown"
        return object : ServiceInstanceListSupplier {
            override fun getServiceId(): String = id
            override fun get(): Flux<List<ServiceInstance>> =
                Flux.just(listOf(DefaultServiceInstance("$id-1", id, "localhost", MOCK_PORT, false)))
        }
    }
}

package com.techullurgy.codehorn.auth

import com.techullurgy.codehorn.auth.config.AuthProperties
import com.techullurgy.codehorn.auth.domain.InMemoryAccountRepository
import com.techullurgy.codehorn.auth.domain.Role
import com.techullurgy.codehorn.auth.service.*
import org.springframework.http.HttpStatus
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.*

class AuthServiceTest {
    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    }

    private val clock = MutableClock(Instant.parse("2026-01-01T00:00:00Z"))
    private val props = AuthProperties()
    private val jwt = JwtService(props.jwtSecret, Duration.ofHours(1), clock, JsonMapper.builder().build())
    // user-service is not running in this test: profile creation must never break registration.
    private val users = RestClient.builder().baseUrl("http://localhost:1").build()
    private val service = AuthService(InMemoryAccountRepository(), jwt, clock, props, users)

    private fun code(block: () -> Unit): String = assertFailsWith<AuthException> { block() }.code

    @Test
    fun `register, login and verify`() {
        val registered = service.register(RegisterRequest("alice", "Alice@Example.com", "s3cret-pass"))
        assertEquals("alice", registered.user.username)
        assertEquals(Role.USER, registered.user.role)

        val login = service.login(LoginRequest(login = "alice@example.com", password = "s3cret-pass"))
        val verified = service.verify(VerifyRequest(login.token))
        assertEquals(registered.user.id, verified.userId)
        assertEquals(Role.USER, verified.role)
        assertEquals(registered.user.id, service.login(LoginRequest(username = "ALICE", password = "s3cret-pass")).user.id)
    }

    @Test
    fun `bad credentials and duplicates are refused`() {
        service.register(RegisterRequest("bob", "bob@example.com", "s3cret-pass"))
        assertEquals("INVALID_CREDENTIALS", code { service.login(LoginRequest(login = "bob", password = "nope")) })
        assertEquals("INVALID_CREDENTIALS", code { service.login(LoginRequest(login = "ghost", password = "whatever1")) })
        assertEquals("EMAIL_TAKEN", code { service.register(RegisterRequest("bob2", "BOB@example.com", "s3cret-pass")) })
        assertEquals("USERNAME_TAKEN", code { service.register(RegisterRequest("Bob", "other@example.com", "s3cret-pass")) })
        assertEquals("WEAK_PASSWORD", code { service.register(RegisterRequest("carol", "c@example.com", "short")) })
        assertEquals("INVALID_EMAIL", code { service.register(RegisterRequest("carol", "nope", "s3cret-pass")) })
        assertEquals("INVALID_USERNAME", code { service.register(RegisterRequest("a", "c@example.com", "s3cret-pass")) })
    }

    @Test
    fun `tokens expire and cannot be forged`() {
        val token = service.register(RegisterRequest("dave", "dave@example.com", "s3cret-pass")).token
        assertNotNull(jwt.verify(token))
        val parts = token.split(".")
        assertNull(jwt.verify(parts[0] + "." + parts[1] + ".AAAA"))
        val forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"x","name":"x","role":"ADMIN","exp":9999999999}""".toByteArray())
        assertNull(jwt.verify("${parts[0]}.$forgedPayload.${parts[2]}"))
        assertNull(jwt.verify("garbage"))
        clock.now = clock.now.plusSeconds(3601)
        assertEquals("INVALID_TOKEN", code { service.verify(VerifyRequest(token)) })
    }

    @Test
    fun `the administrator exists from the start`() {
        service.run(org.springframework.boot.DefaultApplicationArguments())
        val admin = service.login(LoginRequest(login = props.adminEmail, password = props.adminPassword))
        assertEquals(Role.ADMIN, service.verify(VerifyRequest(admin.token)).role)
        service.run(org.springframework.boot.DefaultApplicationArguments()) // idempotent
        assertEquals(HttpStatus.UNAUTHORIZED, assertFailsWith<AuthException> { service.me(null) }.status)
    }
}

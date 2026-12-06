package com.techullurgy.codehorn.daily_challenge

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "spring.cloud.consul.enabled=false",
        "spring.cloud.consul.discovery.enabled=false",
        "spring.cloud.discovery.enabled=false"
    ]
)
class DailyChallengeHttpIntegrationTest {

    @TestConfiguration
    class TestClockConfig {
        @Bean @Primary
        fun testClock() = MutableClock(Instant.parse("2030-06-15T09:00:00Z"))
    }

    @Value("\${local.server.port}") private var port: Int = 0
    @Autowired private lateinit var clock: MutableClock
    @Autowired private lateinit var json: JsonMapper
    private val http = HttpClient.newHttpClient()

    private fun call(method: String, path: String, body: String? = null, vararg headers: String): Pair<Int, JsonNode?> {
        val b = HttpRequest.newBuilder(URI.create("http://localhost:$port$path")).header("Content-Type", "application/json")
        headers.toList().chunked(2).forEach { (k, v) -> b.header(k, v) }
        b.method(method, if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body))
        val res = http.send(b.build(), HttpResponse.BodyHandlers.ofString())
        return res.statusCode() to res.body().takeIf { it.isNotBlank() }?.let { json.readTree(it) }
    }

    private val admin = arrayOf("X-User-Id", "admin", "X-User-Role", "ADMIN")
    private val service = arrayOf("X-User-Role", "SERVICE")
    private fun asUser(id: String) = arrayOf("X-User-Id", id)

    @Test
    fun `daily challenge over http`() {
        // admin curates tomorrow; users cannot see it yet
        assertEquals(403, call("PUT", "/2030-06-16", """{"problemSlug":"next-up"}""", *asUser("u1")).first)
        assertEquals(200, call("PUT", "/2030-06-16", """{"problemSlug":"next-up"}""", *admin).first)
        assertEquals(404, call("GET", "/2030-06-16", null, *asUser("u1")).first)
        assertEquals(400, call("GET", "/not-a-date").first)

        // today's problem (fallback), reachable under every prefix
        val (st, today) = call("GET", "/today", null, *asUser("u1"))
        assertEquals(200, st)
        val slug = today!!["problemSlug"].asString()
        assertEquals("2030-06-15", today["date"].asString())
        assertTrue(today["fromDailyChallenge"].asBoolean())
        assertEquals(false, today["completed"].asBoolean())
        assertEquals(200, call("GET", "/daily-challenge/today").first)
        assertEquals(200, call("GET", "/api/daily-challenge/today").first)

        // the submission service reports an accepted solve
        assertEquals(403, call("POST", "/submissions", """{"userId":"u1","problemSlug":"$slug","accepted":true}""", *asUser("u1")).first)
        val (sub, subBody) = call("POST", "/submissions", """{"userId":"u1","problemSlug":"$slug","accepted":true}""", *service)
        assertEquals(200, sub)
        assertEquals("COMPLETED", subBody!!["result"].asString())
        assertEquals(1, subBody["stats"]["currentStreak"].asInt())

        // user sees completion, stats and calendar
        assertEquals(true, call("GET", "/today", null, *asUser("u1")).second!!["completed"].asBoolean())
        val stats = call("GET", "/me/stats", null, *asUser("u1")).second!!
        assertEquals(10, stats["totalPoints"].asInt())
        assertEquals(401, call("GET", "/me/stats").first)
        val cal = call("GET", "/calendar?month=2030-06", null, *asUser("u1")).second!!
        assertEquals(1, cal["days"].size())
        assertEquals(true, cal["days"][0]["completed"].asBoolean())
        assertEquals(400, call("GET", "/calendar?month=junk").first)

        // next day the curated problem is today's
        clock.set(Instant.parse("2030-06-16T00:00:01Z"))
        assertEquals("next-up", call("GET", "/today").second!!["problemSlug"].asString())
        assertEquals(1, call("GET", "/me/stats", null, *asUser("u1")).second!!["currentStreak"].asInt())
    }
}

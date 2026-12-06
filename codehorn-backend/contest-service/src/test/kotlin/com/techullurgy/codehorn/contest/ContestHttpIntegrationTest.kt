package com.techullurgy.codehorn.contest

import org.junit.jupiter.api.AfterEach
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
import java.time.Duration
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "spring.cloud.consul.enabled=false",
        "spring.cloud.consul.discovery.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "contest.stats-push-interval-millis=300"
    ]
)
class ContestHttpIntegrationTest {

    @TestConfiguration
    class TestClockConfig {
        @Bean @Primary
        fun testClock() = MutableClock(T0.minus(Duration.ofHours(2)))
    }

    @Value("\${local.server.port}") private var port: Int = 0
    @Autowired private lateinit var clock: MutableClock
    @Autowired private lateinit var json: JsonMapper

    private val http = HttpClient.newHttpClient()
    private val streams = mutableListOf<java.util.stream.Stream<String>>()

    private fun url(path: String) = URI.create("http://localhost:$port$path")

    private fun call(method: String, path: String, body: String? = null, vararg headers: String): Pair<Int, JsonNode?> {
        val b = HttpRequest.newBuilder(url(path)).header("Content-Type", "application/json")
        headers.toList().chunked(2).forEach { (k, v) -> b.header(k, v) }
        b.method(method, if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body))
        val res = http.send(b.build(), HttpResponse.BodyHandlers.ofString())
        return res.statusCode() to res.body().takeIf { it.isNotBlank() }?.let { json.readTree(it) }
    }

    private val admin = arrayOf("X-User-Id", "admin")
    private fun asUser(id: String) = arrayOf("X-User-Id", id)

    /** Minimal SSE client: collects (eventName, data) pairs on a queue. */
    private fun openStream(path: String, userId: String? = null): LinkedBlockingQueue<Pair<String, JsonNode>> {
        val queue = LinkedBlockingQueue<Pair<String, JsonNode>>()
        val request = HttpRequest.newBuilder(url(path)).header("Accept", "text/event-stream")
            .apply { if (userId != null) header("X-User-Id", userId) }.GET().build()
        val response = http.sendAsync(request, HttpResponse.BodyHandlers.ofLines()).get(10, TimeUnit.SECONDS)
        assertEquals(200, response.statusCode())
        val lines = response.body()
        streams += lines
        Thread {
            var name = ""
            try {
                lines.forEach { line ->
                    when {
                        line.startsWith("event:") -> name = line.removePrefix("event:").trim()
                        line.startsWith("data:") -> queue.add(name to json.readTree(line.removePrefix("data:").trim()))
                    }
                }
            } catch (_: Exception) { /* closed */ }
        }.apply { isDaemon = true }.start()
        return queue
    }

    private fun LinkedBlockingQueue<Pair<String, JsonNode>>.next(name: String, timeoutSeconds: Long = 10,
                                                                   until: (JsonNode) -> Boolean = { true }): JsonNode {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds)
        while (true) {
            val left = deadline - System.nanoTime()
            val ev = poll(left.coerceAtLeast(1), TimeUnit.NANOSECONDS) ?: error("No '$name' event matching in ${timeoutSeconds}s")
            if (ev.first == name && until(ev.second)) return ev.second
        }
    }

    @AfterEach
    fun closeStreams() {
        streams.forEach { runCatching { it.close() } }
        streams.clear()
    }

    @Test
    fun `contest end to end - queue, register, cutoff, live leaderboard stream`() {
        // 1) admin queues a contest with 4 problems
        val create = """{"title":"Weekly 1","description":"d","startTime":"$T0","durationMinutes":90,
            "problems":[{"problemSlug":"a","points":100},{"problemSlug":"b","points":100},
                        {"problemSlug":"c","points":100},{"problemSlug":"d","points":100}]}"""
        val (created, body) = call("POST", "/admin/contests", create, *admin)
        assertEquals(201, created)
        val id = body!!["id"].asString()
        assertEquals("REGISTRATION_OPEN", body["status"].asString())

        // also reachable through the /api prefix
        assertEquals(200, call("GET", "/api/contests/$id").first)

        // 2) users register
        assertEquals(201, call("POST", "/contests/$id/register", """{"displayName":"Alice"}""", *asUser("alice")).first)
        assertEquals(201, call("POST", "/contests/$id/register", null, *asUser("bob")).first)
        assertEquals(409, call("POST", "/contests/$id/register", null, *asUser("bob")).first)
        assertEquals(401, call("POST", "/contests/$id/register").first)

        // 3) registration closes 15 minutes before the start
        clock.set(T0.minus(Duration.ofMinutes(15)))
        val (late, lateBody) = call("POST", "/contests/$id/register", null, *asUser("carol"))
        assertEquals(409, late)
        assertEquals("REGISTRATION_CLOSED", lateBody!!["code"].asString())

        // 4) contest page counts: 2 registered, nobody attending yet
        call("GET", "/contests/$id/stats").second!!.let {
            assertEquals(2, it["registeredCount"].asInt())
            assertEquals(0, it["attendingCount"].asInt())
        }

        // contest goes live; problems become visible and flagged as contest problems
        clock.set(T0.plusSeconds(60))
        val live = call("GET", "/contests/$id", null, *asUser("alice")).second!!
        assertEquals("LIVE", live["status"].asString())
        assertEquals(4, live["problems"].size())
        assertTrue(live["problems"].all { it["fromContest"].asBoolean() && it["contestId"].asString() == id })

        // 5) alice watches the live leaderboard; she now counts as attending
        val aliceStream = openStream("/contests/$id/leaderboard/stream", "alice")
        val first = aliceStream.next("leaderboard")
        assertEquals(0, first["leaderboard"]["entries"].size())
        aliceStream.next("stats") { it["attendingCount"].asInt() == 1 }
        assertEquals(1, call("GET", "/contests/$id/stats").second!!["attendingCount"].asInt())

        // 6) a judged submission is streamed live
        clock.advance(Duration.ofMinutes(4))
        val (sub, subBody) = call(
            "POST", "/internal/contests/$id/submissions",
            """{"userId":"alice","problemSlug":"a","accepted":true}"""
        )
        assertEquals(200, sub)
        assertTrue(subBody!!["counted"].asBoolean())

        val update = aliceStream.next("leaderboard") { it["leaderboard"]["entries"].size() == 1 }
        val row = update["leaderboard"]["entries"][0]
        assertEquals("alice", row["userId"].asString())
        assertEquals("Alice", row["displayName"].asString())
        assertEquals(100, row["score"].asInt())
        assertEquals(5 * 60, row["penaltySeconds"].asInt())
        assertEquals(1, row["rank"].asInt())
        assertEquals("alice", update["me"]["userId"].asString())

        // a second viewer who is not in the leaderboard gets no personal row, and bob's submission re-ranks
        val bobStream = openStream("/contests/$id/leaderboard/stream", "bob")
        bobStream.next("stats") { it["attendingCount"].asInt() == 2 }
        clock.advance(Duration.ofMinutes(1))
        call("POST", "/internal/contests/$id/submissions", """{"userId":"bob","problemSlug":"a","accepted":true}""")
        call("POST", "/internal/contests/$id/submissions", """{"userId":"bob","problemSlug":"b","accepted":true}""")
        val bobUpdate = bobStream.next("leaderboard") { it["leaderboard"]["entries"].size() == 2 && it["me"]["score"].asInt() == 200 }
        assertEquals("bob", bobUpdate["leaderboard"]["entries"][0]["userId"].asString())
        assertEquals(1, bobUpdate["me"]["rank"].asInt())

        // snapshot endpoint agrees with the stream
        val snapshot: JsonNode = call("GET", "/contests/$id/leaderboard").second!!
        val entries: JsonNode = snapshot["entries"]
        val ids: List<String> = (0 until entries.size()).map { entries[it]["userId"].asString() }
        assertEquals(listOf("bob", "alice"), ids)

        // an unregistered user cannot score
        assertEquals(409, call("POST", "/internal/contests/$id/submissions",
            """{"userId":"mallory","problemSlug":"b","accepted":true}""").first)

        // admin view shows the problems regardless of the status
        assertEquals(4, call("GET", "/admin/contests/$id", null, *admin).second!!["problems"].size())

        // 7) when viewers disconnect, attending drops (detected on the next stats push)
        streams.forEach { it.close() }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        var attending = -1
        while (System.nanoTime() < deadline) {
            attending = call("GET", "/contests/$id/stats").second!!["attendingCount"].asInt()
            if (attending == 0) break
            Thread.sleep(250)
        }
        assertEquals(0, attending, "attending count should drop after clients disconnect")
        assertEquals(2, call("GET", "/contests/$id/stats").second!!["registeredCount"].asInt())
    }
}

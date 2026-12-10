package com.techullurgy.codehorn.fake

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertContains
import kotlin.test.assertEquals

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = ["server.port=0"])
class FakeServerTest {
    @LocalServerPort var port = 0
    private val http = HttpClient.newHttpClient()

    private fun call(method: String, path: String, body: String? = null, token: String? = null): Pair<Int, String> {
        val b = HttpRequest.newBuilder(URI("http://localhost:$port$path")).header("content-type", "application/json")
        token?.let { b.header("Authorization", "Bearer $it") }
        b.method(method, if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body))
        val r = http.send(b.build(), HttpResponse.BodyHandlers.ofString())
        return r.statusCode() to r.body()
    }

    private fun login(who: String = "demo@codehorn.dev", pw: String = "demo12345"): String {
        val (s, body) = call("POST", "/api/auth/login", """{"login":"$who","password":"$pw"}""")
        assertEquals(200, s)
        return Regex("\"token\":\"([^\"]+)\"").find(body)!!.groupValues[1]
    }

    @BeforeEach fun reset() { call("POST", "/__fake/reset") }

    private fun submit(token: String?, code: String, slug: String = "two-sum") =
        call("POST", "/api/submit", """{"problemSlug":"$slug","language":"python","code":${code.quote()}}""", token)

    private fun String.quote() = "\"" + replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
    private val good = "def twoSum(nums, target):\n    seen = {}\n    return []"

    @Test fun `problems are listed filtered and found`() {
        assertContains(call("GET", "/api/problems?difficulty=Hard").second, "median-of-two-sorted-arrays")
        assertEquals(404, call("GET", "/api/problems/nope").first)
        assertEquals(5, Regex("\"slug\"").findAll(call("GET", "/api/problems").second).count())
    }

    @Test fun `auth states`() {
        assertEquals(401, call("POST", "/api/auth/login", """{"login":"demo@codehorn.dev","password":"bad"}""").first)
        assertEquals(409, call("POST", "/api/auth/register", """{"username":"demo","email":"x@y.zz","password":"longenough1"}""").first)
        assertEquals(201, call("POST", "/api/auth/register", """{"username":"newbie","email":"new@y.zz","password":"longenough1"}""").first)
        assertEquals(401, call("GET", "/api/auth/me").first)
        assertEquals(401, call("GET", "/api/auth/me", token = "garbage").first)
    }

    @Test fun `edge rules`() {
        assertEquals(404, call("GET", "/api/internal/x").first)
        assertEquals(401, call("GET", "/api/problems/two-sum/testcases").first)
        assertEquals(403, call("GET", "/api/problems/two-sum/testcases", token = login()).first)
        assertEquals(200, call("GET", "/api/problems/two-sum/testcases", token = login("admin@codehorn.dev", "admin12345")).first)
    }

    @Test fun `submit verdicts follow the code`() {
        val t = login()
        assertContains(submit(t, good).second, "\"status\":\"Accepted\"")
        assertContains(submit(t, "def twoSum(a,b):\n    # fake:verdict=RUNTIME_ERROR\n    return a").second, "Runtime Error")
        assertContains(submit(t, "def f(:\n    return (").second, "Compilation Error")
        assertContains(submit(t, "while True:\n    pass\n    x = 1 + 1").second, "Time Limit Exceeded")
        assertContains(submit(t, "pass").second, "Wrong Answer")
        val (s, body) = submit(t, "x = 1 + 2 + 3 # fake:verdict=INTERNAL_ERROR")
        assertEquals(502, s); assertContains(body, "JUDGING_FAILED")
    }

    @Test fun `accepted solves give points and streak`() {
        val t = login()
        submit(t, good)
        val dash = call("GET", "/api/users/demo-1/dashboard", token = t).second
        assertContains(dash, "\"totalSolved\":1"); assertContains(dash, "\"points\":")
    }

    @Test fun `daily challenge completes when solved on its day`() {
        val t = login()
        val slug = Regex("\"problemSlug\":\"([^\"]+)\"").find(call("GET", "/api/daily-challenge/today", token = t).second)!!.groupValues[1]
        val (_, body) = submit(t, good, slug)
        assertContains(body, "DAILY_CHALLENGE")
        assertContains(call("GET", "/api/daily-challenge/today", token = t).second, "\"completed\":true")
        assertContains(call("GET", "/api/daily-challenge/me/stats", token = t).second, "\"completedToday\":true")
        assertEquals(400, call("GET", "/api/daily-challenge/calendar?month=bad").first)
    }

    @Test fun `contest lifecycle`() {
        val admin = login("admin@codehorn.dev", "admin12345"); val t = login()
        val start = java.time.Instant.now().plusSeconds(3600)
        val (cs, created) = call("POST", "/api/admin/contests", """{"title":"C","description":"d","startTime":"$start","durationMinutes":60,"problems":[{"problemSlug":"two-sum","points":100}]}""", admin)
        assertEquals(201, cs)
        val id = Regex("\"id\":\"([^\"]+)\"").find(created)!!.groupValues[1]
        assertEquals(409, call("POST", "/api/submissions", """{"problemSlug":"two-sum","language":"python","code":"x = 1 + 2 + 3","contestId":"$id"}""", t).first)
        assertEquals(201, call("POST", "/api/contests/$id/register", token = t).first)
        assertEquals(409, call("POST", "/api/contests/$id/register", token = t).first)
        call("POST", "/__fake/clock", """{"advanceSeconds":3700}""")
        val (ss, sub) = call("POST", "/api/submit", """{"problemSlug":"two-sum","language":"python","code":"x = 1 + 2 + 3","contestId":"$id"}""", t)
        assertEquals(200, ss); assertContains(sub, "\"kind\":\"CONTEST\"")
        assertContains(call("GET", "/api/contests/$id/leaderboard").second, "\"score\":100")
        call("POST", "/__fake/clock", """{"advanceSeconds":7200}""")
        assertContains(call("POST", "/api/submit", """{"problemSlug":"two-sum","language":"python","code":"x = 1 + 2 + 3","contestId":"$id"}""", t).second, "PAST_CONTEST")
    }

    @Test fun `async submissions move through queued judging judged`() {
        val t = login()
        call("PUT", "/__fake/settings", """{"queuedMillis":60000,"judgingMillis":60000}""")
        val (s, body) = call("POST", "/api/submissions", """{"problemSlug":"two-sum","language":"python","code":"x = 1 + 2 + 3"}""", t)
        assertEquals(202, s); assertContains(body, "QUEUED")
        val id = Regex("\"id\":\"([^\"]+)\"").find(body)!!.groupValues[1]
        call("POST", "/__fake/clock", """{"advanceSeconds":70}""")
        assertContains(call("GET", "/api/submissions/$id", token = t).second, "JUDGING")
        call("POST", "/__fake/clock", """{"advanceSeconds":70}""")
        assertContains(call("GET", "/api/submissions/$id", token = t).second, "JUDGED")
    }

    @Test fun `faults and scenarios`() {
        call("POST", "/__fake/faults", """{"path":"/api/problems/**","method":"GET","status":503}""")
        assertEquals(503, call("GET", "/api/problems").first)
        call("DELETE", "/__fake/faults")
        call("POST", "/__fake/scenarios/empty")
        assertEquals("[]", call("GET", "/api/problems").second)
    }

    @Test fun `seeded contests and the contest rules of the real service`() {
        val list = call("GET", "/api/contests").second
        assertContains(list, "weekly-1"); assertContains(list, "warmup-1")
        assertEquals(3, Regex("\"rank\"").findAll(call("GET", "/api/contests/warmup-1/leaderboard").second).count())
        val admin = login("admin@codehorn.dev", "admin12345"); val t = login()
        val soon = java.time.Instant.now().plusSeconds(600)
        val problems = """[{"problemSlug":"two-sum","points":10}]"""
        val (s1, b1) = call("POST", "/api/admin/contests", """{"title":"X","startTime":"$soon","durationMinutes":30,"problems":$problems}""", admin)
        assertEquals(400, s1); assertContains(b1, "START_TOO_SOON")
        val start = java.time.Instant.now().plusSeconds(1800)
        val id = Regex("\"id\":\"([^\"]+)\"").find(call("POST", "/api/admin/contests", """{"title":"X","startTime":"$start","durationMinutes":30,"problems":$problems}""", admin).second)!!.groupValues[1]
        assertEquals(400, call("POST", "/api/admin/contests", """{"title":"X","startTime":"$start","durationMinutes":30,"problems":[]}""", admin).first)
        call("POST", "/__fake/clock", """{"advanceSeconds":1000}""")
        val (s2, b2) = call("POST", "/api/contests/$id/register", token = t)
        assertEquals(409, s2); assertContains(b2, "REGISTRATION_CLOSED")
        call("POST", "/__fake/clock", """{"advanceSeconds":900}""")
        val (s3, b3) = call("DELETE", "/api/admin/contests/$id", token = admin)
        assertEquals(409, s3); assertContains(b3, "CONTEST_STARTED")
    }
}

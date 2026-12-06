package com.techullurgy.codehorn.problem_submission

import com.techullurgy.codehorn.common.models.Language
import com.techullurgy.codehorn.contest.CodehornContestServiceApplication
import com.techullurgy.codehorn.daily_challenge.CodehornDailyChallengeServiceApplication
import com.techullurgy.codehorn.problem_submission.domain.CaseResult
import com.techullurgy.codehorn.problem_submission.domain.CaseVerdict
import com.techullurgy.codehorn.problem_submission.judge.CodeJudge
import com.techullurgy.codehorn.problem_submission.judge.JudgeOutcome
import com.techullurgy.codehorn.problem_submission.judge.JudgeRequest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Executor
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** One clock for all three services so "live contest" and "today" can be controlled. */
object SharedClock : Clock() {
    @Volatile var now: Instant = Instant.parse("2030-01-01T08:00:00Z")
    override fun getZone(): ZoneId = ZoneId.of("UTC")
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now
}

@Configuration
class SharedClockConfig {
    @Bean @Primary fun sharedClock(): Clock = SharedClock
}

/** Judges by looking at the code: "WRONG" -> wrong answer, "BROKEN" -> compile error, anything else passes. */
class ScriptedJudge : CodeJudge {
    override fun judge(request: JudgeRequest): JudgeOutcome = when {
        "BROKEN" in request.userCode -> JudgeOutcome.CompilationError("syntax error")
        "WRONG" in request.userCode -> JudgeOutcome.Executed(
            listOf(CaseResult("1", CaseVerdict.ACCEPTED), CaseResult("2", CaseVerdict.WRONG_ANSWER))
        )
        else -> JudgeOutcome.Executed(listOf(CaseResult("1", CaseVerdict.ACCEPTED), CaseResult("2", CaseVerdict.ACCEPTED)))
    }
}

@SpringBootTest(
    classes = [CodehornProblemSubmissionServiceApplication::class, SubmissionWiringIntegrationTest.TestBeans::class],
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "spring.cloud.consul.enabled=false",
        "spring.cloud.consul.discovery.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.main.allow-bean-definition-overriding=true",
        "submission.load-balanced=false",
        "submission.report-retry-delay-millis=0"
    ]
)
class SubmissionWiringIntegrationTest {

    @TestConfiguration
    class TestBeans {
        @Bean @Primary fun judge(): CodeJudge = ScriptedJudge()
        @Bean @Primary fun catalog(): com.techullurgy.codehorn.problem_submission.catalog.ProblemCatalog = FakeCatalog()
        @Bean @Primary fun activity(): com.techullurgy.codehorn.problem_submission.reporting.UserActivityReporter = FakeActivity()
        /** Judge on the calling thread so results are ready when the POST returns. */
        @Bean("submissionExecutor") fun directExecutor(): Executor = Executor { it.run() }
        @Bean @Primary fun sharedClock(): Clock = SharedClock
    }

    companion object {
        private val offline = arrayOf(
            "--spring.cloud.consul.enabled=false",
            "--spring.cloud.consul.discovery.enabled=false",
            "--spring.cloud.discovery.enabled=false",
            "--server.port=0"
        )
        private val contestApp: ConfigurableApplicationContext by lazy {
            SpringApplicationBuilder(CodehornContestServiceApplication::class.java, SharedClockConfig::class.java).run(*offline)
        }
        private val dailyApp: ConfigurableApplicationContext by lazy {
            SpringApplicationBuilder(CodehornDailyChallengeServiceApplication::class.java, SharedClockConfig::class.java).run(*offline)
        }
        private fun port(c: ConfigurableApplicationContext) = c.environment.getProperty("local.server.port")

        @JvmStatic
        @DynamicPropertySource
        fun urls(registry: DynamicPropertyRegistry) {
            registry.add("submission.contest-service-url") { "http://localhost:${port(contestApp)}" }
            registry.add("submission.daily-challenge-service-url") { "http://localhost:${port(dailyApp)}" }
        }
    }

    @Value("\${local.server.port}") private var submissionPort: Int = 0
    @Autowired private lateinit var json: JsonMapper
    private val http = HttpClient.newHttpClient()

    private fun call(port: Any?, method: String, path: String, body: String? = null, vararg headers: String): Pair<Int, JsonNode?> {
        val b = HttpRequest.newBuilder(URI.create("http://localhost:$port$path")).header("Content-Type", "application/json")
        headers.toList().chunked(2).forEach { (k, v) -> b.header(k, v) }
        b.method(method, if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body))
        val res = http.send(b.build(), HttpResponse.BodyHandlers.ofString())
        return res.statusCode() to res.body().takeIf { it.isNotBlank() }?.let { json.readTree(it) }
    }

    private fun contest(method: String, path: String, body: String? = null, vararg h: String) = call(port(contestApp), method, path, body, *h)
    private fun daily(method: String, path: String, body: String? = null, vararg h: String) = call(port(dailyApp), method, path, body, *h)
    private fun submissions(method: String, path: String, body: String? = null, vararg h: String) = call(submissionPort, method, path, body, *h)

    private val admin = arrayOf("X-User-Id", "admin")
    private fun asUser(id: String) = arrayOf("X-User-Id", id)

    private fun body(slug: String, code: String, contestId: String?): String {
        val c = contestId?.let { ""","contestId":"$it"""" } ?: ""
        return """{"problemSlug":"$slug","language":"PYTHON","code":"$code"$c}"""
    }

    /** Submits and returns the finished submission (judged on the calling thread in this test). */
    private fun submit(user: String, slug: String, code: String, contestId: String? = null): JsonNode {
        val (status, created) = submissions("POST", "", body(slug, code, contestId), *asUser(user))
        assertEquals(202, status)
        return submissions("GET", "/${created!!["id"].asString()}", null, *asUser(user)).second!!
    }

    private fun refused(user: String, slug: String, contestId: String): Pair<Int, String> {
        val (status, error) = submissions("POST", "", body(slug, "print(1)", contestId), *asUser(user))
        return status to error!!["code"].asString()
    }

    @Test
    fun `the submission service decides the kind and routes to the right service`() {
        val t0 = Instant.parse("2030-01-01T10:00:00Z")
        SharedClock.now = t0.minus(Duration.ofHours(2))

        // a contest with 3 problems; alice registers, mallory does not
        val create = """{"title":"Weekly","startTime":"$t0","durationMinutes":90,
            "problems":[{"problemSlug":"a","points":100},{"problemSlug":"b","points":100},{"problemSlug":"c","points":100}]}"""
        val contestId = contest("POST", "/admin/contests", create, *admin).second!!["id"].asString()
        assertEquals(201, contest("POST", "/contests/$contestId/register", """{"displayName":"Alice"}""", *asUser("alice")).first)

        // --- contest not started: refused before anything is judged ---
        assertEquals(409 to "CONTEST_NOT_LIVE", refused("alice", "a", contestId))
        assertEquals(404 to "CONTEST_NOT_FOUND", refused("alice", "a", "does-not-exist"))

        SharedClock.now = t0.plusSeconds(120) // contest is live

        // --- CONTEST: accepted, goes to the leaderboard; nothing goes to the daily challenge ---
        val accepted = submit("alice", "a", "print(1)", contestId)
        assertEquals("CONTEST", accepted["kind"].asString())
        assertEquals(contestId, accepted["contestId"].asString())
        assertEquals("JUDGED", accepted["status"].asString())
        assertEquals("ACCEPTED", accepted["verdict"].asString())
        assertEquals("REPORTED", accepted["report"]["status"].asString())
        assertEquals("RECORDED", accepted["report"]["detail"].asString())

        val alice1 = contest("GET", "/contests/$contestId/leaderboard").second!!["entries"][0]
        assertEquals("alice", alice1["userId"].asString())
        assertEquals("Alice", alice1["displayName"].asString())
        assertEquals(100, alice1["score"].asInt())
        assertEquals(120, alice1["penaltySeconds"].asInt()) // the time of the submission, not of judging

        // --- CONTEST: wrong answer is a wrong attempt ---
        val wrong = submit("alice", "b", "WRONG", contestId)
        assertEquals("WRONG_ANSWER", wrong["verdict"].asString())
        assertEquals("REPORTED", wrong["report"]["status"].asString())
        val bProgress = contest("GET", "/contests/$contestId/leaderboard").second!!["entries"][0]["problems"]["b"]
        assertEquals(1, bProgress["wrongAttempts"].asInt())
        assertEquals(false, bProgress["solved"].asBoolean())

        // --- CONTEST: compile error is shown to the user but not counted ---
        val broken = submit("alice", "c", "BROKEN", contestId)
        assertEquals("COMPILE_ERROR", broken["verdict"].asString())
        assertEquals("syntax error", broken["compilationError"].asString())
        assertEquals("SKIPPED", broken["report"]["status"].asString())
        assertEquals(0, contest("GET", "/contests/$contestId/leaderboard").second!!["entries"][0]["problems"]["c"]["wrongAttempts"].asInt())

        // --- contest rules are enforced up front ---
        assertEquals(409 to "NOT_REGISTERED", refused("mallory", "a", contestId))
        assertEquals(400 to "PROBLEM_NOT_IN_CONTEST", refused("alice", "zzz", contestId))
        assertEquals(1, contest("GET", "/contests/$contestId/leaderboard").second!!["totalParticipants"].asInt())

        // --- a contest problem submitted without the contest flag is a NORMAL submission ---
        val outside = submit("alice", "a", "print(1)")
        assertEquals("NORMAL", outside["kind"].asString())
        assertEquals("NOT_APPLICABLE", outside["report"]["status"].asString())

        // --- PAST_CONTEST: once the contest ended it is practice: judged, never scored, anyone can do it ---
        SharedClock.now = t0.plus(Duration.ofMinutes(100))
        val past = submit("mallory", "a", "print(1)", contestId)
        assertEquals("PAST_CONTEST", past["kind"].asString())
        assertEquals("ACCEPTED", past["verdict"].asString())
        assertEquals("NOT_APPLICABLE", past["report"]["status"].asString())
        assertEquals(1, contest("GET", "/contests/$contestId/leaderboard").second!!["totalParticipants"].asInt())

        // --- DAILY_CHALLENGE: today's problem counts for the streak ---
        val todaysSlug = daily("GET", "/today", null, *asUser("dave")).second!!["problemSlug"].asString()
        val solved = submit("dave", todaysSlug, "print(1)")
        assertEquals("DAILY_CHALLENGE", solved["kind"].asString())
        assertEquals("COMPLETED", solved["report"]["detail"].asString())
        val stats = daily("GET", "/me/stats", null, *asUser("dave")).second!!
        assertEquals(1, stats["currentStreak"].asInt())
        assertEquals(10, stats["totalPoints"].asInt())
        assertEquals(true, daily("GET", "/today", null, *asUser("dave")).second!!["completed"].asBoolean())

        // ...once only
        assertEquals("ALREADY_COMPLETED", submit("dave", todaysSlug, "print(1)")["report"]["detail"].asString())
        assertEquals(10, daily("GET", "/me/stats", null, *asUser("dave")).second!!["totalPoints"].asInt())

        // a failed attempt at the daily challenge reports nothing
        val dailyFail = submit("erin", todaysSlug, "WRONG")
        assertEquals("DAILY_CHALLENGE", dailyFail["kind"].asString())
        assertEquals("NOT_APPLICABLE", dailyFail["report"]["status"].asString())
        assertEquals(0, daily("GET", "/me/stats", null, *asUser("erin")).second!!["totalCompleted"].asInt())

        // --- NORMAL: everything else is judged and nothing else happens ---
        val normal = submit("dave", "some-other-problem", "print(1)")
        assertEquals("NORMAL", normal["kind"].asString())
        assertEquals("ACCEPTED", normal["verdict"].asString())
        assertEquals(10, daily("GET", "/me/stats", null, *asUser("dave")).second!!["totalPoints"].asInt())

        // --- history and privacy ---
        assertEquals(4, submissions("GET", "", null, *asUser("alice")).second!!.size())
        val id = accepted["id"].asString()
        assertEquals(404, submissions("GET", "/$id", null, *asUser("dave")).first)
        assertEquals(401, submissions("GET", "/$id").first)
    }
}

package com.techullurgy.codehorn.fake

import org.springframework.web.bind.annotation.*
import java.time.Instant

data class ClockRequest(val now: Instant? = null, val freeze: Boolean = false, val advanceSeconds: Long? = null)
data class IssueTokenRequest(val userId: String = "", val ttlSeconds: Long = 3600)

/** `/__fake/...`: not part of the real contract. Lets a test put the fake into any state. */
@RestController
@RequestMapping("/__fake")
class ControlController(
    private val users: Users, private val accounts: Accounts, private val problems: Problems, private val daily: Daily,
    private val contests: Contests, private val submissions: Submissions, private val clock: FakeClock,
    private val settings: SettingsHolder, private val faults: Faults
) {
    @PostMapping("/reset")
    fun reset(): Map<String, Any> {
        // Accounts last: it creates the profiles of the seeded users.
        listOf<Resettable>(faults, settings, clock, submissions, users, problems, contests, daily, accounts).forEach { it.reset() }
        return mapOf("reset" to true)
    }

    @GetMapping("/state")
    fun state() = mapOf(
        "now" to clock.now(), "settings" to settings.get(), "faults" to faults.rules,
        "problems" to problems.all().map { it.slug }, "accounts" to accounts.all().map { mapOf("id" to it.id, "username" to it.username, "email" to it.email, "role" to it.role) },
        "contests" to contests.list(null).map { mapOf("id" to it.id, "title" to it.title, "status" to it.status) }
    )

    @GetMapping("/settings") fun settings() = settings.get()
    @PutMapping("/settings") fun putSettings(@RequestBody s: FakeSettings): FakeSettings { settings.current = s; return s }

    @PostMapping("/clock")
    fun clock(@RequestBody r: ClockRequest): Map<String, Any> {
        r.now?.let { clock.set(it, r.freeze) }
        r.advanceSeconds?.let { clock.advance(it) }
        return mapOf("now" to clock.now())
    }

    @GetMapping("/faults") fun faults() = faults.rules
    @PostMapping("/faults") fun addFault(@RequestBody rule: FaultRule) = faults.add(rule)
    @DeleteMapping("/faults/{id}") fun removeFault(@PathVariable id: String) = mapOf("removed" to faults.remove(id))
    @DeleteMapping("/faults") fun clearFaults() = mapOf("cleared" to faults.rules.also { faults.reset() }.size)

    @PostMapping("/tokens")
    fun token(@RequestBody r: IssueTokenRequest) = accounts.issue(r.userId, r.ttlSeconds)

    /** Scenarios: `empty` (no problems), `seeded` (the default). */
    @PostMapping("/scenarios/{name}")
    fun scenario(@PathVariable name: String): Map<String, Any> {
        reset()
        when (name) {
            "seeded" -> {}
            "empty" -> { problems.clear(); contests.reset() }
            else -> throw notFound("UNKNOWN_SCENARIO", "Unknown scenario '$name' (seeded, empty)")
        }
        return mapOf("scenario" to name)
    }
}

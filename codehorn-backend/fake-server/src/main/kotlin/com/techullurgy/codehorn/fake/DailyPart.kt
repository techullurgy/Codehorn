package com.techullurgy.codehorn.fake

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.*
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.concurrent.ConcurrentHashMap

enum class ChallengeSource { ADMIN, AUTO }
data class DailyChallengeDto(
    val date: LocalDate, val problemSlug: String, val fromDailyChallenge: Boolean = true, val completed: Boolean?, val pointsAwarded: Int?,
    val active: Boolean, val resetsAt: Instant?, val secondsUntilReset: Long?, val source: ChallengeSource
)
data class CalendarDayDto(val date: LocalDate, val problemSlug: String, val completed: Boolean?)
data class CalendarDto(val month: String, val daysInMonth: Int, val days: List<CalendarDayDto>, val completedDays: Int?, val monthlyBadgeEarned: Boolean?)
data class DailyChallengeStatsDto(val currentStreak: Int, val longestStreak: Int, val totalCompleted: Int, val totalPoints: Int, val completedToday: Boolean)
data class ScheduleRequest(val problemSlug: String = "")

@Component
class Daily(private val clock: FakeClock, private val problems: Problems, private val users: Users) : Resettable {
    private data class Entry(val slug: String, val source: ChallengeSource)
    private val scheduled = ConcurrentHashMap<LocalDate, Entry>()
    private val done = ConcurrentHashMap<String, MutableSet<LocalDate>>()
    private val pool = listOf("two-sum", "valid-parentheses", "longest-substring-without-repeating-characters", "container-with-most-water", "median-of-two-sorted-arrays")
    private val points = 10

    override fun reset() { scheduled.clear(); done.clear() }

    private fun entry(date: LocalDate): Entry? {
        scheduled[date]?.let { return it }
        val available = pool.filter { problems.find(it) != null }.ifEmpty { problems.all().map { it.slug } }
        if (available.isEmpty()) return null
        val start = LocalDate.of(2026, 1, 1)
        return Entry(available[Math.floorMod(java.time.temporal.ChronoUnit.DAYS.between(start, date), available.size.toLong()).toInt()], ChallengeSource.AUTO)
    }

    fun isToday(slug: String) = entry(clock.today())?.slug == slug

    fun complete(userId: String, slug: String, at: Instant) {
        val day = at.atZone(ZoneOffset.UTC).toLocalDate()
        if (entry(day)?.slug != slug) return
        if (done.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }.add(day)) users.addPoints(userId, points)
    }

    private fun dto(date: LocalDate, userId: String?): DailyChallengeDto {
        val e = entry(date) ?: throw notFound("DAILY_CHALLENGE_NOT_FOUND", "No daily challenge for $date")
        val active = date == clock.today()
        val reset = date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
        val completed = userId?.let { done[it]?.contains(date) == true }
        return DailyChallengeDto(date, e.slug, true, completed, if (completed == true) points else null, active,
            if (active) reset else null, if (active) Duration.between(clock.now(), reset).seconds else null, e.source)
    }

    fun today(userId: String?) = dto(clock.today(), userId)
    fun byDate(date: LocalDate, userId: String?) = dto(date, userId)

    fun calendar(month: YearMonth, userId: String?): CalendarDto {
        val days = (1..month.lengthOfMonth()).mapNotNull { d ->
            val date = month.atDay(d); val e = entry(date) ?: return@mapNotNull null
            CalendarDayDto(date, e.slug, userId?.let { done[it]?.contains(date) == true })
        }
        val completed = userId?.let { u -> days.count { done[u]?.contains(it.date) == true } }
        return CalendarDto(month.toString(), month.lengthOfMonth(), days, completed, completed?.let { it == month.lengthOfMonth() })
    }

    fun stats(userId: String): DailyChallengeStatsDto {
        val set = done[userId]?.toSortedSet().orEmpty()
        var best = 0; var run = 0; var prev: LocalDate? = null
        for (d in set) { run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1; best = maxOf(best, run); prev = d }
        val today = clock.today()
        val current = if (prev != null && (prev == today || prev.plusDays(1) == today)) run else 0
        return DailyChallengeStatsDto(current, best, set.size, set.size * points, today in set)
    }

    fun adminGet(date: LocalDate): DailyChallengeDto = dto(date, null).copy(completed = null)

    fun schedule(date: LocalDate, slug: String): DailyChallengeDto {
        if (date <= clock.today() && scheduled[date] != null || date < clock.today()) throw conflict("ALREADY_RELEASED", "The challenge for $date is already released")
        problems.find(slug) ?: throw notFound("PROBLEM_NOT_FOUND", "Problem '$slug' not found")
        if (scheduled.any { it.key != date && it.value.slug == slug }) throw conflict("PROBLEM_ALREADY_USED", "Problem '$slug' is already a daily challenge")
        scheduled[date] = Entry(problems.find(slug)!!.slug, ChallengeSource.ADMIN)
        return adminGet(date)
    }

    fun unschedule(date: LocalDate): Boolean {
        if (date <= clock.today()) throw conflict("ALREADY_RELEASED", "The challenge for $date is already released")
        return scheduled.remove(date) != null
    }
}

private fun parseDate(s: String): LocalDate = try { LocalDate.parse(s) } catch (e: DateTimeParseException) { throw badRequest("INVALID_DATE", "Date must look like yyyy-MM-dd") }

@RestController
@RequestMapping("/api/daily-challenge")
class DailyController(private val daily: Daily) {
    @GetMapping("/today") fun today(req: HttpServletRequest) = daily.today(req.principal()?.userId)

    @GetMapping("/calendar")
    fun calendar(@RequestParam(required = false) month: String?, req: HttpServletRequest): CalendarDto {
        val m = try { month?.let { YearMonth.parse(it) } } catch (e: DateTimeParseException) { throw badRequest("INVALID_MONTH", "Month must look like yyyy-MM") }
        return daily.calendar(m ?: YearMonth.now(java.time.ZoneOffset.UTC), req.principal()?.userId)
    }

    @GetMapping("/me/stats") fun stats(req: HttpServletRequest) = daily.stats(req.requireUser().userId)
    @GetMapping("/{date}") fun byDate(@PathVariable date: String, req: HttpServletRequest) = daily.byDate(parseDate(date), req.principal()?.userId)
}

@RestController
@RequestMapping("/api/admin/daily-challenge")
class AdminDailyController(private val daily: Daily) {
    @GetMapping("/{date}") fun get(@PathVariable date: String) = daily.adminGet(parseDate(date))
    @PutMapping("/{date}") fun put(@PathVariable date: String, @RequestBody r: ScheduleRequest) = daily.schedule(parseDate(date), r.problemSlug)
    @DeleteMapping("/{date}")
    fun delete(@PathVariable date: String): ResponseEntity<Void> = if (daily.unschedule(parseDate(date))) ResponseEntity.noContent().build() else ResponseEntity.notFound().build()
}

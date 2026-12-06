package com.techullurgy.codehorn.daily_challenge.controllers

import com.techullurgy.codehorn.daily_challenge.dto.*
import com.techullurgy.codehorn.daily_challenge.service.DailyChallengeService
import com.techullurgy.codehorn.daily_challenge.web.BadRequestException
import com.techullurgy.codehorn.daily_challenge.web.Caller
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeParseException

/**
 * Reachable at `/`, `/daily-challenge` and `/api/daily-challenge` (the gateway strips the leading
 * `/daily-challenge` segment, so the public URL is e.g. `/daily-challenge/today`).
 */
@RestController
@RequestMapping("", "/daily-challenge", "/api/daily-challenge")
class DailyChallengeController(private val service: DailyChallengeService) {

    @GetMapping("/today")
    fun today(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?
    ): DailyChallengeDto = service.today(Caller.of(userId, role))

    @GetMapping("/calendar")
    fun calendar(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        /** yyyy-MM, defaults to the current UTC month. */
        @RequestParam(required = false) month: String?
    ): CalendarDto {
        val ym = try {
            month?.let(YearMonth::parse) ?: YearMonth.now(java.time.ZoneOffset.UTC)
        } catch (_: DateTimeParseException) {
            throw BadRequestException("INVALID_MONTH", "month must be yyyy-MM")
        }
        return service.calendar(ym, Caller.of(userId, role))
    }

    @GetMapping("/me/stats")
    fun myStats(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?
    ): DailyChallengeStatsDto = service.stats(Caller.of(userId, role))

    @GetMapping("/{date}")
    fun byDate(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @PathVariable date: String
    ): DailyChallengeDto = service.forDate(parse(date), Caller.of(userId, role))

    // --- admin: curate upcoming days ---

    @PutMapping("/{date}")
    fun schedule(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @PathVariable date: String,
        @RequestBody request: ScheduleRequest
    ): DailyChallengeDto = service.schedule(Caller.of(userId, role), parse(date), request)

    @DeleteMapping("/{date}")
    fun unschedule(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @PathVariable date: String
    ): ResponseEntity<Void> {
        service.unschedule(Caller.of(userId, role), parse(date))
        return ResponseEntity.noContent().build()
    }

    // --- internal: submission services report judged submissions here ---

    @PostMapping("/submissions")
    fun submission(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @RequestHeader("X-User-Role", required = false) role: String?,
        @RequestBody request: DailySubmissionRequest
    ): DailySubmissionResponse = service.recordSubmission(Caller.of(userId, role), request)

    private fun parse(date: String): LocalDate = try {
        LocalDate.parse(date)
    } catch (_: DateTimeParseException) {
        throw BadRequestException("INVALID_DATE", "date must be yyyy-MM-dd")
    }
}

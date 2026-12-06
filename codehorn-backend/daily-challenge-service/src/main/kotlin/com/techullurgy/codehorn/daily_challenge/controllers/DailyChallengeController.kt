package com.techullurgy.codehorn.daily_challenge.controllers

import com.techullurgy.codehorn.daily_challenge.dto.*
import com.techullurgy.codehorn.daily_challenge.service.DailyChallengeService
import com.techullurgy.codehorn.daily_challenge.web.BadRequestException
import com.techullurgy.codehorn.daily_challenge.web.Caller
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

private fun parseDate(date: String): LocalDate = try {
    LocalDate.parse(date)
} catch (_: DateTimeParseException) {
    throw BadRequestException("INVALID_DATE", "date must be yyyy-MM-dd")
}

/**
 * Public daily challenge APIs. Reachable at `/`, `/daily-challenge` and `/api/daily-challenge` (the gateway strips the
 * leading `/daily-challenge` segment, so the public URL is e.g. `/daily-challenge/today`).
 */
@RestController
@RequestMapping("", "/daily-challenge", "/api/daily-challenge")
class DailyChallengeController(private val service: DailyChallengeService) {

    @GetMapping("/today")
    fun today(@RequestHeader("X-User-Id", required = false) userId: String?): DailyChallengeDto =
        service.today(Caller.of(userId))

    @GetMapping("/calendar")
    fun calendar(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        /** yyyy-MM, defaults to the current UTC month. */
        @RequestParam(required = false) month: String?
    ): CalendarDto {
        val ym = try {
            month?.let(YearMonth::parse) ?: YearMonth.now(ZoneOffset.UTC)
        } catch (_: DateTimeParseException) {
            throw BadRequestException("INVALID_MONTH", "month must be yyyy-MM")
        }
        return service.calendar(ym, Caller.of(userId))
    }

    @GetMapping("/me/stats")
    fun myStats(@RequestHeader("X-User-Id", required = false) userId: String?): DailyChallengeStatsDto =
        service.stats(Caller.of(userId))

    @GetMapping("/{date}")
    fun byDate(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable date: String
    ): DailyChallengeDto = service.forDate(parseDate(date), Caller.of(userId))
}

/** Admin APIs: curate upcoming days. Authorization is auth-service's job: it must only let admins through the `/admin` prefix. */
@RestController
@RequestMapping("/admin", "/api/admin")
class DailyChallengeAdminController(private val service: DailyChallengeService) {

    /** Includes scheduled days that are not released yet. */
    @GetMapping("/{date}")
    fun get(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable date: String
    ): DailyChallengeDto = service.forDateAsAdmin(parseDate(date), Caller.of(userId))

    @PutMapping("/{date}")
    fun schedule(
        @RequestHeader("X-User-Id", required = false) userId: String?,
        @PathVariable date: String,
        @RequestBody request: ScheduleRequest
    ): DailyChallengeDto = service.schedule(Caller.of(userId), parseDate(date), request)

    @DeleteMapping("/{date}")
    fun unschedule(@PathVariable date: String): ResponseEntity<Void> {
        service.unschedule(parseDate(date))
        return ResponseEntity.noContent().build()
    }
}

/** Service-to-service API for problem-submission-service. Must NOT be routed by the gateway. */
@RestController
@RequestMapping("/internal", "/api/internal")
class DailyChallengeInternalController(private val service: DailyChallengeService) {

    /** A judged submission for today's daily challenge. */
    @PostMapping("/submissions")
    fun submission(@RequestBody request: DailySubmissionRequest): DailySubmissionResponse =
        service.recordSubmission(request)
}

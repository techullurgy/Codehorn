package com.techullurgy.codehorn.daily_challenge.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@ConfigurationProperties(prefix = "daily-challenge")
data class DailyChallengeProperties(
    /** Points awarded for completing a daily challenge on its day. Tunable. */
    val pointsPerChallenge: Int = 10,
    /**
     * Problems used to auto-assign a day nobody scheduled, so the daily challenge never goes empty.
     * Defaults to the problems seeded in problems-service.
     */
    val fallbackPool: List<String> = listOf(
        "two-sum",
        "valid-parentheses",
        "longest-substring-without-repeating-characters",
        "container-with-most-water",
        "median-of-two-sorted-arrays"
    )
)

@Configuration
class ClockConfig {
    /** All "days" are UTC days. */
    @Bean
    fun clock(): Clock = Clock.systemUTC()
}

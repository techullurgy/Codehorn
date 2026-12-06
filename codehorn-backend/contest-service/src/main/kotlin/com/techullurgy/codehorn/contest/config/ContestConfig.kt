package com.techullurgy.codehorn.contest.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@ConfigurationProperties(prefix = "contest")
data class ContestProperties(
    /** Registration closes this many minutes before the contest starts. */
    val registrationCutoffMinutes: Long = 15,
    /** Minimum / maximum number of problems in a contest (usually 4). */
    val minProblems: Int = 1,
    val maxProblems: Int = 10,
    /** Time penalty added per wrong attempt on a problem that was eventually solved. */
    val wrongAttemptPenaltySeconds: Long = 300,
    /** Rows included in a streamed / default leaderboard snapshot. */
    val leaderboardTopN: Int = 100,
    /** How often live stats (registered / attending / status) are pushed to stream subscribers. */
    val statsPushIntervalMillis: Long = 10_000
)

@Configuration
class ClockConfig {
    @Bean
    fun clock(): Clock = Clock.systemUTC()
}

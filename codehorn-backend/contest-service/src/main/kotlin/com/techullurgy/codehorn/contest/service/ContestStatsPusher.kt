package com.techullurgy.codehorn.contest.service

import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/** Periodically pushes registered / attending / status to everyone watching a contest. */
@Component
class ContestStatsPusher(
    private val hub: ContestStreamHub,
    private val leaderboard: LeaderboardService
) {
    @Scheduled(fixedRateString = "\${contest.stats-push-interval-millis:10000}")
    fun push() {
        hub.contestsWithSubscribers().forEach { leaderboard.pushStats(it) }
    }
}

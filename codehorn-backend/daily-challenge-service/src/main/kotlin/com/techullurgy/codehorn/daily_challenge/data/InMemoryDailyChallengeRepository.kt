package com.techullurgy.codehorn.daily_challenge.data

import com.techullurgy.codehorn.daily_challenge.domain.model.Completion
import com.techullurgy.codehorn.daily_challenge.domain.model.DailyChallenge
import com.techullurgy.codehorn.daily_challenge.domain.repository.DailyChallengeRepository
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

@Repository
class InMemoryDailyChallengeRepository : DailyChallengeRepository {
    private val challenges = ConcurrentHashMap<LocalDate, DailyChallenge>()
    private val completions = ConcurrentHashMap<String, ConcurrentHashMap<LocalDate, Completion>>()

    override fun findByDate(date: LocalDate): DailyChallenge? = challenges[date]

    override fun save(challenge: DailyChallenge): DailyChallenge {
        challenges[challenge.date] = challenge
        return challenge
    }

    override fun saveIfAbsent(challenge: DailyChallenge): DailyChallenge =
        challenges.putIfAbsent(challenge.date, challenge) ?: challenge

    override fun delete(date: LocalDate): Boolean = challenges.remove(date) != null

    override fun findBetween(from: LocalDate, to: LocalDate): List<DailyChallenge> =
        challenges.values.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.sortedBy { it.date }

    override fun dateOfProblem(slug: String): LocalDate? =
        challenges.values.firstOrNull { it.problemSlug == slug }?.date

    override fun addCompletion(completion: Completion): Boolean =
        completions.computeIfAbsent(completion.userId) { ConcurrentHashMap() }
            .putIfAbsent(completion.date, completion) == null

    override fun findCompletion(userId: String, date: LocalDate): Completion? = completions[userId]?.get(date)

    override fun completionsOf(userId: String): List<Completion> =
        completions[userId]?.values?.sortedBy { it.date } ?: emptyList()
}

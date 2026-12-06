package com.techullurgy.codehorn.daily_challenge.domain.repository

import com.techullurgy.codehorn.daily_challenge.domain.model.Completion
import com.techullurgy.codehorn.daily_challenge.domain.model.DailyChallenge
import java.time.LocalDate

interface DailyChallengeRepository {
    fun findByDate(date: LocalDate): DailyChallenge?
    fun save(challenge: DailyChallenge): DailyChallenge
    fun delete(date: LocalDate): Boolean
    fun findBetween(from: LocalDate, to: LocalDate): List<DailyChallenge>
    fun dateOfProblem(slug: String): LocalDate?

    /** Atomically assigns [challenge] only if the date has none. Returns the challenge that ends up assigned. */
    fun saveIfAbsent(challenge: DailyChallenge): DailyChallenge

    /** Returns false (and changes nothing) if the user already completed that date. */
    fun addCompletion(completion: Completion): Boolean
    fun findCompletion(userId: String, date: LocalDate): Completion?
    fun completionsOf(userId: String): List<Completion>
}

package com.techullurgy.codehorn.contest.data

import com.techullurgy.codehorn.contest.domain.model.Contest
import com.techullurgy.codehorn.contest.domain.model.Registration
import com.techullurgy.codehorn.contest.domain.repository.ContestRepository
import org.springframework.stereotype.Repository
import java.util.concurrent.ConcurrentHashMap

@Repository
class InMemoryContestRepository : ContestRepository {
    private val contests = ConcurrentHashMap<String, Contest>()
    private val registrations = ConcurrentHashMap<String, ConcurrentHashMap<String, Registration>>()

    override fun save(contest: Contest): Contest {
        contests[contest.id] = contest
        return contest
    }

    override fun findById(id: String): Contest? = contests[id]

    override fun findAll(): List<Contest> = contests.values.toList()

    override fun addRegistration(registration: Registration): Boolean {
        val forContest = registrations.computeIfAbsent(registration.contestId) { ConcurrentHashMap() }
        return forContest.putIfAbsent(registration.userId, registration) == null
    }

    override fun removeRegistration(contestId: String, userId: String): Boolean =
        registrations[contestId]?.remove(userId) != null

    override fun findRegistration(contestId: String, userId: String): Registration? =
        registrations[contestId]?.get(userId)

    override fun registrations(contestId: String): List<Registration> =
        registrations[contestId]?.values?.toList() ?: emptyList()

    override fun registrationCount(contestId: String): Int = registrations[contestId]?.size ?: 0
}

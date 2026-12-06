package com.techullurgy.codehorn.contest.domain.repository

import com.techullurgy.codehorn.contest.domain.model.Contest
import com.techullurgy.codehorn.contest.domain.model.Registration

interface ContestRepository {
    fun save(contest: Contest): Contest
    fun findById(id: String): Contest?
    fun findAll(): List<Contest>

    /** Returns false (and changes nothing) if the user was already registered. */
    fun addRegistration(registration: Registration): Boolean
    fun removeRegistration(contestId: String, userId: String): Boolean
    fun findRegistration(contestId: String, userId: String): Registration?
    fun registrations(contestId: String): List<Registration>
    fun registrationCount(contestId: String): Int
}

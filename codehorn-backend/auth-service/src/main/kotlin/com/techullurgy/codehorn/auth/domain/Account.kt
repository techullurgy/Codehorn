package com.techullurgy.codehorn.auth.domain

import java.time.Instant

enum class Role { USER, ADMIN }

data class Account(
    val id: String,
    val username: String,
    val email: String,
    val passwordHash: String,
    val role: Role,
    val createdAt: Instant
)

interface AccountRepository {
    fun save(account: Account): Account
    fun findById(id: String): Account?
    /** Case-insensitive match on the e-mail or the username. */
    fun findByLogin(login: String): Account?
    fun existsByEmail(email: String): Boolean
    fun existsByUsername(username: String): Boolean
}

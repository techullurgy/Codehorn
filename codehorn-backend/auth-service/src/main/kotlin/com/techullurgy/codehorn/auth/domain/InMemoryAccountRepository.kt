package com.techullurgy.codehorn.auth.domain

import org.springframework.stereotype.Repository
import java.util.concurrent.ConcurrentHashMap

@Repository
class InMemoryAccountRepository : AccountRepository {
    private val accounts = ConcurrentHashMap<String, Account>()

    @Synchronized
    override fun save(account: Account): Account {
        accounts[account.id] = account
        return account
    }

    override fun findById(id: String): Account? = accounts[id]

    override fun findByLogin(login: String): Account? =
        accounts.values.firstOrNull { it.email.equals(login, true) || it.username.equals(login, true) }

    override fun existsByEmail(email: String) = accounts.values.any { it.email.equals(email, true) }
    override fun existsByUsername(username: String) = accounts.values.any { it.username.equals(username, true) }
}

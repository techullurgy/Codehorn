package com.techullurgy.codehorn.fake

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class Account(val id: String, val username: String, val email: String, val password: String, val role: Role)

data class RegisterRequest(val username: String = "", val email: String = "", val password: String = "")
data class LoginRequest(val login: String? = null, val email: String? = null, val username: String? = null, val password: String = "")
data class AccountDto(val id: String, val username: String, val email: String, val role: Role)
data class AuthResponse(val token: String, val tokenType: String, val expiresAt: Long, val user: AccountDto)

const val ADMIN_EMAIL = "admin@codehorn.dev"
const val ADMIN_PASSWORD = "admin12345"
const val DEMO_EMAIL = "demo@codehorn.dev"
const val DEMO_PASSWORD = "demo12345"
const val TOKEN_TTL_SECONDS = 24 * 3600L

/** Accounts and tokens. A token is an opaque string; it stops working when the fake clock passes its expiry. */
@Component
class Accounts(private val clock: FakeClock, private val users: Users) : Resettable {
    private val byId = ConcurrentHashMap<String, Account>()
    private val tokens = ConcurrentHashMap<String, Pair<String, Long>>() // token -> (userId, expiresAt epoch seconds)

    init { reset() }

    override fun reset() {
        byId.clear(); tokens.clear()
        // Fixed ids so tests can refer to them.
        create(Account("admin-1", "admin", ADMIN_EMAIL, ADMIN_PASSWORD, Role.ADMIN))
        create(Account("demo-1", "demo", DEMO_EMAIL, DEMO_PASSWORD, Role.USER))
    }

    private fun create(a: Account): Account { byId[a.id] = a; users.ensureProfile(a.id, a.username, a.email); return a }

    fun find(id: String) = byId[id]

    @Synchronized
    fun register(r: RegisterRequest): AuthResponse {
        val username = r.username.trim()
        val email = r.email.trim().lowercase()
        if (!USERNAME.matches(username)) throw badRequest("INVALID_USERNAME", "username must be 3-32 letters, digits, '.', '_' or '-'")
        if (!EMAIL.matches(email)) throw badRequest("INVALID_EMAIL", "email is not valid")
        if (r.password.length < 8) throw badRequest("WEAK_PASSWORD", "password must be at least 8 characters")
        if (byId.values.any { it.email == email }) throw conflict("EMAIL_TAKEN", "An account with this email exists")
        if (byId.values.any { it.username.equals(username, ignoreCase = true) }) throw conflict("USERNAME_TAKEN", "This username is taken")
        return respond(create(Account(UUID.randomUUID().toString(), username, email, r.password, Role.USER)))
    }

    fun login(r: LoginRequest): AuthResponse {
        val login = (r.login ?: r.email ?: r.username)?.trim().orEmpty()
        val account = byId.values.firstOrNull { it.email == login.lowercase() || it.username.equals(login, ignoreCase = true) }
        // Same answer for "no such user" and "wrong password".
        if (account == null || account.password != r.password) throw ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Wrong login or password")
        return respond(account)
    }

    /** The caller a token stands for, or null if the token is unknown or expired. */
    fun verify(token: String): Principal? {
        val (userId, expiresAt) = tokens[token] ?: return null
        if (expiresAt <= clock.now().epochSecond) return null
        val a = byId[userId] ?: return null
        return Principal(a.id, a.username, a.role)
    }

    fun dto(a: Account) = AccountDto(a.id, a.username, a.email, a.role)

    private fun respond(a: Account): AuthResponse {
        val token = "fake.${UUID.randomUUID()}"
        val expiresAt = clock.now().epochSecond + TOKEN_TTL_SECONDS
        tokens[token] = a.id to expiresAt
        return AuthResponse(token, "Bearer", expiresAt, dto(a))
    }

    /** For the control API: a token for any account, with an explicit lifetime. */
    fun issue(userId: String, ttlSeconds: Long): AuthResponse {
        val a = byId[userId] ?: throw notFound("USER_NOT_FOUND", "No account $userId")
        val token = "fake.${UUID.randomUUID()}"
        val expiresAt = clock.now().epochSecond + ttlSeconds
        tokens[token] = a.id to expiresAt
        return AuthResponse(token, "Bearer", expiresAt, dto(a))
    }

    fun all() = byId.values.toList()

    companion object {
        private val USERNAME = Regex("[A-Za-z0-9_.-]{3,32}")
        private val EMAIL = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")
    }
}

@RestController
@RequestMapping("/api/auth")
class AuthController(private val accounts: Accounts) {
    @PostMapping("/register")
    fun register(@RequestBody request: RegisterRequest): ResponseEntity<AuthResponse> =
        ResponseEntity.status(HttpStatus.CREATED).body(accounts.register(request))

    @PostMapping("/login")
    fun login(@RequestBody request: LoginRequest): AuthResponse = accounts.login(request)

    @GetMapping("/me")
    fun me(request: HttpServletRequest): AccountDto {
        val p = request.requireUser()
        return accounts.dto(accounts.find(p.userId) ?: throw unauthenticated())
    }
}

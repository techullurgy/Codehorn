package com.techullurgy.codehorn.auth.service

import com.techullurgy.codehorn.auth.config.AuthProperties
import com.techullurgy.codehorn.auth.domain.Account
import com.techullurgy.codehorn.auth.domain.AccountRepository
import com.techullurgy.codehorn.auth.domain.Role
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import java.time.Clock
import java.util.UUID

class AuthException(val status: HttpStatus, val code: String, message: String) : RuntimeException(message)

data class RegisterRequest(val username: String = "", val email: String = "", val password: String = "")
data class LoginRequest(val login: String? = null, val email: String? = null, val username: String? = null, val password: String = "")
data class AccountDto(val id: String, val username: String, val email: String, val role: Role)
data class AuthResponse(val token: String, val tokenType: String, val expiresAt: Long, val user: AccountDto)
data class VerifyRequest(val token: String = "")
data class VerifyResponse(val userId: String, val username: String, val role: Role)

/** Registration, login and token verification. Nothing else in the platform decides who someone is. */
@Service
class AuthService(
    private val repository: AccountRepository,
    private val jwt: JwtService,
    private val clock: Clock,
    private val props: AuthProperties,
    @Qualifier("userServiceRestClient") private val users: RestClient
) : ApplicationRunner {
    private val log = LoggerFactory.getLogger(javaClass)

    fun register(request: RegisterRequest): AuthResponse {
        val username = request.username.trim()
        val email = request.email.trim().lowercase()
        if (!USERNAME.matches(username)) throw bad("INVALID_USERNAME", "username must be 3-32 letters, digits, '.', '_' or '-'")
        if (!EMAIL.matches(email)) throw bad("INVALID_EMAIL", "email is not valid")
        if (request.password.length < 8) throw bad("WEAK_PASSWORD", "password must be at least 8 characters")
        val account = create(username, email, request.password, Role.USER)
        return respond(account)
    }

    fun login(request: LoginRequest): AuthResponse {
        val login = (request.login ?: request.email ?: request.username)?.trim().orEmpty()
        val account = repository.findByLogin(login)
        // Same answer for "no such user" and "wrong password".
        if (account == null || !PasswordHasher.matches(request.password, account.passwordHash)) {
            throw AuthException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Wrong login or password")
        }
        return respond(account)
    }

    fun me(userId: String?): AccountDto {
        val account = userId?.let(repository::findById)
            ?: throw AuthException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Login required")
        return account.dto()
    }

    /** Used by the gateway for every request that carries a token. */
    fun verify(request: VerifyRequest): VerifyResponse {
        val claims = jwt.verify(request.token) ?: throw AuthException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Token is invalid or expired")
        // A token of a deleted account is no good, and the role in the store wins over the one in the token.
        val account = repository.findById(claims.userId) ?: throw AuthException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Unknown account")
        return VerifyResponse(account.id, account.username, account.role)
    }

    /** Creates the administrator on start. */
    override fun run(args: ApplicationArguments) {
        if (repository.findByLogin(props.adminEmail) == null && repository.findByLogin(props.adminUsername) == null) {
            create(props.adminUsername, props.adminEmail.lowercase(), props.adminPassword, Role.ADMIN)
            log.info("Administrator '{}' created", props.adminUsername)
        }
        if (props.adminPassword == AuthProperties().adminPassword || props.jwtSecret == AuthProperties().jwtSecret) {
            log.warn("Default admin password / JWT secret in use: set AUTH_ADMIN_PASSWORD and AUTH_JWT_SECRET for production")
        }
    }

    @Synchronized
    private fun create(username: String, email: String, password: String, role: Role): Account {
        if (repository.existsByEmail(email)) throw AuthException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email exists")
        if (repository.existsByUsername(username)) throw AuthException(HttpStatus.CONFLICT, "USERNAME_TAKEN", "This username is taken")
        val account = repository.save(
            Account(UUID.randomUUID().toString(), username, email, PasswordHasher.hash(password), role, clock.instant())
        )
        createProfile(account)
        return account
    }

    /** The profile lives in user-service. Best effort: the account is valid even if that service is down right now. */
    private fun createProfile(account: Account) {
        try {
            users.post().uri("/internal/users")
                .body(mapOf("userId" to account.id, "username" to account.username, "email" to account.email))
                .retrieve().toBodilessEntity()
        } catch (e: Exception) {
            log.warn("Could not create the profile of {} in user-service: {}", account.username, e.message)
        }
    }

    private fun respond(account: Account): AuthResponse {
        val (token, claims) = jwt.issue(account.id, account.username, account.role)
        return AuthResponse(token, "Bearer", claims.expiresAtEpochSeconds, account.dto())
    }

    private fun Account.dto() = AccountDto(id, username, email, role)
    private fun bad(code: String, message: String) = AuthException(HttpStatus.BAD_REQUEST, code, message)

    companion object {
        private val USERNAME = Regex("[A-Za-z0-9_.-]{3,32}")
        private val EMAIL = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")
    }
}

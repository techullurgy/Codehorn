package com.techullurgy.codehorn.auth.service

import com.techullurgy.codehorn.auth.domain.Role
import tools.jackson.databind.ObjectMapper
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** PBKDF2 password hashes, stored as `iterations:salt:hash`. */
object PasswordHasher {
    private const val ITERATIONS = 120_000
    private val random = SecureRandom()
    private val b64 = Base64.getEncoder()
    private val unb64 = Base64.getDecoder()

    fun hash(password: String): String {
        val salt = ByteArray(16).also(random::nextBytes)
        return "$ITERATIONS:${b64.encodeToString(salt)}:${b64.encodeToString(derive(password, salt, ITERATIONS))}"
    }

    fun matches(password: String, stored: String): Boolean {
        val parts = stored.split(":")
        if (parts.size != 3) return false
        val actual = derive(password, unb64.decode(parts[1]), parts[0].toInt())
        return MessageDigest.isEqual(actual, unb64.decode(parts[2]))
    }

    private fun derive(password: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, iterations, 256)).encoded
}

data class TokenClaims(val userId: String, val username: String, val role: Role, val expiresAtEpochSeconds: Long)

/** Minimal HS256 JWT: issue and verify. Only auth-service ever sees the key; everybody else asks auth-service. */
class JwtService(secret: String, private val ttl: Duration, private val clock: Clock, private val mapper: ObjectMapper) {
    private val key = SecretKeySpec(secret.toByteArray(), "HmacSHA256")
    private val enc = Base64.getUrlEncoder().withoutPadding()
    private val dec = Base64.getUrlDecoder()

    fun issue(userId: String, username: String, role: Role): Pair<String, TokenClaims> {
        val exp = clock.instant().plus(ttl).epochSecond
        val header = enc.encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = enc.encodeToString(
            mapper.writeValueAsBytes(mapOf("sub" to userId, "name" to username, "role" to role.name, "exp" to exp, "iat" to clock.instant().epochSecond))
        )
        val signed = "$header.$payload"
        return "$signed.${sign(signed)}" to TokenClaims(userId, username, role, exp)
    }

    /** The claims of a genuine, unexpired token, otherwise null. */
    fun verify(token: String): TokenClaims? = try {
        val parts = token.split(".")
        if (parts.size != 3) null
        else if (!MessageDigest.isEqual(sign("${parts[0]}.${parts[1]}").toByteArray(), parts[2].toByteArray())) null
        else {
            val node = mapper.readTree(dec.decode(parts[1]))
            val exp = node.get("exp").asLong()
            if (exp <= clock.instant().epochSecond) null
            else TokenClaims(node.get("sub").asString(), node.get("name").asString(), Role.valueOf(node.get("role").asString()), exp)
        }
    } catch (_: Exception) {
        null
    }

    private fun sign(data: String): String =
        enc.encodeToString(Mac.getInstance("HmacSHA256").apply { init(key) }.doFinal(data.toByteArray()))
}

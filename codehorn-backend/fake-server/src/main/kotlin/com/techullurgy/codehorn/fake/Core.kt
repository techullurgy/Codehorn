package com.techullurgy.codehorn.fake

import com.fasterxml.jackson.annotation.JsonInclude
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList

enum class Role { USER, ADMIN }
enum class Difficulty { Easy, Medium, Hard }
enum class Language { C, CPP, JAVA, PYTHON, JAVASCRIPT }
enum class SubmissionStatus { QUEUED, JUDGING, JUDGED }
enum class SubmissionKind { DAILY_CHALLENGE, CONTEST, PAST_CONTEST, NORMAL }
enum class Verdict { ACCEPTED, WRONG_ANSWER, COMPILE_ERROR, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, INTERNAL_ERROR }
enum class CaseVerdict { ACCEPTED, WRONG_ANSWER, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, NOT_EXECUTED }
enum class ReportStatus { NOT_APPLICABLE, SKIPPED, REPORTED, REJECTED, FAILED }
enum class ContestStatus { REGISTRATION_OPEN, REGISTRATION_CLOSED, LIVE, ENDED, CANCELLED }

/** Who is calling, as the gateway would have worked it out from the token. Null for anonymous callers. */
data class Principal(val userId: String, val username: String, val role: Role)

/** `{code, message, error, details, id}` is what the services answer with; the gateway edge answers `{code, message}`. */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ErrorBody(
    val code: String,
    val message: String,
    val error: String = message,
    val details: String = message,
    val id: String? = null
)

class ApiException(val status: HttpStatus, val code: String, message: String, val id: String? = null) : RuntimeException(message)

fun badRequest(code: String, message: String) = ApiException(HttpStatus.BAD_REQUEST, code, message)
fun notFound(code: String, message: String) = ApiException(HttpStatus.NOT_FOUND, code, message)
fun conflict(code: String, message: String) = ApiException(HttpStatus.CONFLICT, code, message)
fun unauthenticated(message: String = "Login required") = ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", message)
fun forbidden(code: String, message: String) = ApiException(HttpStatus.FORBIDDEN, code, message)

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(ApiException::class)
    fun api(e: ApiException): ResponseEntity<ErrorBody> =
        ResponseEntity.status(e.status).body(ErrorBody(e.code, e.message ?: e.code, id = e.id))

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun unreadable(e: HttpMessageNotReadableException): ResponseEntity<ErrorBody> =
        ResponseEntity.badRequest().body(ErrorBody("INVALID_REQUEST", "The request body is not valid: ${e.mostSpecificCause.message?.lineSequence()?.first()}"))

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun mismatch(e: MethodArgumentTypeMismatchException): ResponseEntity<ErrorBody> =
        ResponseEntity.badRequest().body(ErrorBody("INVALID_REQUEST", "'${e.name}' has an invalid value"))

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun method(e: HttpRequestMethodNotSupportedException): ResponseEntity<ErrorBody> =
        ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(ErrorBody("METHOD_NOT_ALLOWED", e.message ?: "method not allowed"))
}

/** Parts of the fake that hold state and go back to the seed on `POST /__fake/reset`. */
interface Resettable {
    fun reset()
}

/**
 * The clock of the fake. Every "now" and "today" (UTC) in the fake comes from here, so a test can freeze it or move it
 * to make a token expire, a day end, or a contest start.
 */
@Component
class FakeClock : Resettable {
    @Volatile private var offsetSeconds = 0L
    @Volatile private var frozen: Instant? = null

    fun now(): Instant = frozen ?: Instant.now().plusSeconds(offsetSeconds)
    fun today(): LocalDate = now().atZone(ZoneOffset.UTC).toLocalDate()

    fun advance(seconds: Long) {
        frozen = frozen?.plusSeconds(seconds)
        if (frozen == null) offsetSeconds += seconds
    }

    fun set(instant: Instant, freeze: Boolean) {
        if (freeze) frozen = instant else { frozen = null; offsetSeconds = instant.epochSecond - Instant.now().epochSecond }
    }

    override fun reset() { offsetSeconds = 0; frozen = null }
}

/** Knobs of the fake, changed through `PUT /__fake/settings`. */
data class FakeSettings(
    /** How long `POST /api/submit` takes before it answers (it really waits). Above [syncWaitMillis] it answers 504 STILL_JUDGING. */
    var judgeLatencyMillis: Long = 0,
    /** The real backend waits this long for a verdict before answering 504. */
    var syncWaitMillis: Long = 170_000,
    /** For `POST /api/submissions`: how long a submission stays QUEUED, then JUDGING, before it is JUDGED. */
    var queuedMillis: Long = 300,
    var judgingMillis: Long = 700,
    /** Languages the judge has drivers for. The real one has none for C. */
    var supportedLanguages: Set<Language> = setOf(Language.JAVASCRIPT, Language.PYTHON, Language.CPP, Language.JAVA),
    var maxCodeLength: Int = 64 * 1024,
    var maxCustomTestcases: Int = 20,
    /** Every run and submission gets this verdict whatever the code says (for example to make every submission fail). */
    var forceVerdict: Verdict? = null
)

@Component
class SettingsHolder : Resettable {
    @Volatile var current = FakeSettings()
    fun get() = current
    override fun reset() { current = FakeSettings() }
}

/** A planned failure: requests matching [method] and [path] get [status] and [body] instead of the real answer. */
data class FaultRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    /** Ant pattern, e.g. `/api/problems/...`. */
    val path: String,
    val method: String? = null,
    val status: Int = 500,
    val body: String? = null,
    val delayMillis: Long = 0,
    /** How many requests it applies to; null means until removed. */
    var remaining: Int? = null
)

@Component
class Faults : Resettable {
    val rules = CopyOnWriteArrayList<FaultRule>()
    fun add(rule: FaultRule) = rule.also { rules.add(it) }
    fun remove(id: String) = rules.removeIf { it.id == id }
    override fun reset() = rules.clear()
}

fun HttpServletRequest.principal(): Principal? = getAttribute(PRINCIPAL_ATTRIBUTE) as? Principal
fun HttpServletRequest.requireUser(): Principal = principal() ?: throw unauthenticated()
const val PRINCIPAL_ATTRIBUTE = "codehorn.principal"

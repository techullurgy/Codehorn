package com.techullurgy.codehorn.problem_submission.web

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

open class SubmissionException(val status: HttpStatus, val code: String, message: String) : RuntimeException(message)

class NotFoundException(code: String, message: String) : SubmissionException(HttpStatus.NOT_FOUND, code, message)
class BadRequestException(code: String, message: String) : SubmissionException(HttpStatus.BAD_REQUEST, code, message)
class ConflictException(code: String, message: String) : SubmissionException(HttpStatus.CONFLICT, code, message)
class ServiceUnavailableException(code: String, message: String) : SubmissionException(HttpStatus.SERVICE_UNAVAILABLE, code, message)
class UnauthorizedException(message: String) : SubmissionException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", message)

/** `error` and `details` are what the frontend reads. */
data class ErrorResponse(val code: String, val message: String, val error: String = message, val details: String = message, val id: String? = null)

@RestControllerAdvice
class SubmissionExceptionHandler {
    @ExceptionHandler(SubmissionException::class)
    fun handle(e: SubmissionException): ResponseEntity<ErrorResponse> =
        ResponseEntity.status(e.status).body(ErrorResponse(e.code, e.message ?: e.code))
}

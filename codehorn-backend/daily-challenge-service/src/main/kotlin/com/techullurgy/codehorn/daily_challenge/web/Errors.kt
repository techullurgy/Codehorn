package com.techullurgy.codehorn.daily_challenge.web

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

open class DailyChallengeException(val status: HttpStatus, val code: String, message: String) : RuntimeException(message)

class NotFoundException(code: String, message: String) : DailyChallengeException(HttpStatus.NOT_FOUND, code, message)
class BadRequestException(code: String, message: String) : DailyChallengeException(HttpStatus.BAD_REQUEST, code, message)
class ConflictException(code: String, message: String) : DailyChallengeException(HttpStatus.CONFLICT, code, message)
class ForbiddenException(code: String, message: String) : DailyChallengeException(HttpStatus.FORBIDDEN, code, message)
class UnauthorizedException(message: String) : DailyChallengeException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", message)

data class ErrorResponse(val code: String, val message: String)

@RestControllerAdvice
class DailyChallengeExceptionHandler {
    @ExceptionHandler(DailyChallengeException::class)
    fun handle(e: DailyChallengeException): ResponseEntity<ErrorResponse> =
        ResponseEntity.status(e.status).body(ErrorResponse(e.code, e.message ?: e.code))
}

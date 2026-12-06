package com.techullurgy.codehorn.contest.web

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

open class ContestException(val status: HttpStatus, val code: String, message: String) : RuntimeException(message)

class NotFoundException(code: String, message: String) : ContestException(HttpStatus.NOT_FOUND, code, message)
class BadRequestException(code: String, message: String) : ContestException(HttpStatus.BAD_REQUEST, code, message)
class ConflictException(code: String, message: String) : ContestException(HttpStatus.CONFLICT, code, message)
class ForbiddenException(code: String, message: String) : ContestException(HttpStatus.FORBIDDEN, code, message)
class UnauthorizedException(message: String) : ContestException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", message)

data class ErrorResponse(val code: String, val message: String)

@RestControllerAdvice
class ContestExceptionHandler {
    @ExceptionHandler(ContestException::class)
    fun handle(e: ContestException): ResponseEntity<ErrorResponse> =
        ResponseEntity.status(e.status).body(ErrorResponse(e.code, e.message ?: e.code))
}

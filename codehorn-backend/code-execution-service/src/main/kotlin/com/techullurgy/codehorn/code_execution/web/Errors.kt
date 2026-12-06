package com.techullurgy.codehorn.code_execution.web

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

class ExecutionException(val status: HttpStatus, val code: String, message: String) : RuntimeException(message)

/** `error` and `details` are what the frontend reads. */
data class ErrorResponse(val code: String, val message: String, val error: String = message, val details: String = message)

@RestControllerAdvice
class ExecutionExceptionHandler {
    @ExceptionHandler(ExecutionException::class)
    fun handle(e: ExecutionException): ResponseEntity<ErrorResponse> =
        ResponseEntity.status(e.status).body(ErrorResponse(e.code, e.message ?: e.code))
}

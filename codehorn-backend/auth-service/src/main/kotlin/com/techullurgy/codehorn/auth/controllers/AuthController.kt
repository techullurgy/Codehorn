package com.techullurgy.codehorn.auth.controllers

import com.techullurgy.codehorn.auth.config.AuthProperties
import com.techullurgy.codehorn.auth.service.*
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import tools.jackson.databind.ObjectMapper
import java.time.Clock

@Configuration
class JwtConfig {
    @Bean
    fun jwtService(props: AuthProperties, clock: Clock, mapper: ObjectMapper) = JwtService(props.jwtSecret, props.tokenTtl, clock, mapper)
}

data class ErrorBody(val code: String, val message: String)

/** Public. Reachable at `/api/auth/...` through the gateway. */
@RestController
@RequestMapping("/auth", "/api/auth")
class AuthController(private val service: AuthService) {
    @PostMapping("/register")
    fun register(@RequestBody request: RegisterRequest): ResponseEntity<AuthResponse> =
        ResponseEntity.status(HttpStatus.CREATED).body(service.register(request))

    @PostMapping("/login")
    fun login(@RequestBody request: LoginRequest): AuthResponse = service.login(request)

    /** Who am I. The gateway puts the verified user id into `X-User-Id`. */
    @GetMapping("/me")
    fun me(@RequestHeader("X-User-Id", required = false) userId: String?): AccountDto = service.me(userId)
}

/** For the gateway only (`/internal` is never routed). */
@RestController
@RequestMapping("/internal/auth")
class InternalAuthController(private val service: AuthService) {
    @PostMapping("/verify")
    fun verify(@RequestBody request: VerifyRequest): VerifyResponse = service.verify(request)
}

@RestControllerAdvice
class AuthExceptionHandler {
    @ExceptionHandler(AuthException::class)
    fun handle(e: AuthException): ResponseEntity<ErrorBody> = ResponseEntity.status(e.status).body(ErrorBody(e.code, e.message ?: e.code))
}

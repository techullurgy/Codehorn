package com.techullurgy.codehorn.auth.config

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.cloud.client.loadbalancer.LoadBalanced
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.web.client.RestClient
import java.time.Clock
import java.time.Duration

@ConfigurationProperties(prefix = "auth")
data class AuthProperties(
    /** HMAC key tokens are signed with. SET A REAL ONE in production (AUTH_JWT_SECRET). */
    val jwtSecret: String = "codehorn-dev-secret-change-me-codehorn-dev-secret",
    val tokenTtl: Duration = Duration.ofHours(24),
    /** The administrator that exists from the first start. Change the password in production. */
    val adminUsername: String = "admin",
    val adminEmail: String = "admin@codehorn.dev",
    val adminPassword: String = "admin12345",
    /** user-service, where a profile is created for every new account. */
    val userServiceUrl: String = "http://user-service",
    val loadBalanced: Boolean = true
)

@Configuration
class AuthConfig {
    @Bean
    fun clock(): Clock = Clock.systemUTC()

    @Bean
    @LoadBalanced
    @ConditionalOnProperty("auth.load-balanced", matchIfMissing = true)
    fun loadBalancedRestClientBuilder(): RestClient.Builder = RestClient.builder()

    @Bean
    @ConditionalOnProperty("auth.load-balanced", havingValue = "false")
    fun plainRestClientBuilder(): RestClient.Builder = RestClient.builder()

    @Bean("userServiceRestClient")
    fun userServiceRestClient(builder: RestClient.Builder, props: AuthProperties): RestClient =
        builder.clone().baseUrl(props.userServiceUrl)
            .requestFactory(SimpleClientHttpRequestFactory().apply { setConnectTimeout(2_000); setReadTimeout(5_000) })
            .build()
}

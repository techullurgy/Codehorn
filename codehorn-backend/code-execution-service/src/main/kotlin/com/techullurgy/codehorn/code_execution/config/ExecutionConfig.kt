package com.techullurgy.codehorn.code_execution.config

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.cloud.client.loadbalancer.LoadBalanced
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.web.client.RestClient

@ConfigurationProperties(prefix = "execution")
data class ExecutionProperties(
    /** problems-service. The defaults are Consul service ids, resolved by the load balancer. */
    val problemsUrl: String = "http://problems-service",
    /** Base URL of every language execution service, keyed by lowercase language. */
    val languageUrls: Map<String, String> = mapOf(
        "c" to "http://c-execution-service",
        "cpp" to "http://cpp-execution-service",
        "java" to "http://java-execution-service",
        "python" to "http://python-execution-service",
        "javascript" to "http://javascript-execution-service"
    ),
    /** Turn off to use plain absolute URLs (local runs, tests). */
    val loadBalanced: Boolean = true,
    /** Compiling and running every testcase in containers takes a while. */
    val executionTimeoutMillis: Int = 180_000,
    val problemsTimeoutMillis: Int = 10_000
)

@Configuration
class ExecutionConfig {
    @Bean
    @LoadBalanced
    @ConditionalOnProperty("execution.load-balanced", matchIfMissing = true)
    fun loadBalancedRestClientBuilder(): RestClient.Builder = RestClient.builder()

    @Bean
    @ConditionalOnProperty("execution.load-balanced", havingValue = "false")
    fun plainRestClientBuilder(): RestClient.Builder = RestClient.builder()

    @Bean("problemsRestClient")
    fun problemsRestClient(builder: RestClient.Builder, props: ExecutionProperties): RestClient =
        client(builder, props.problemsUrl, props.problemsTimeoutMillis)

    /** One client per language, keyed by lowercase language. */
    @Bean("languageRestClients")
    fun languageRestClients(builder: RestClient.Builder, props: ExecutionProperties): Map<String, RestClient> =
        props.languageUrls.mapValues { (_, url) -> client(builder, url, props.executionTimeoutMillis) }

    private fun client(builder: RestClient.Builder, baseUrl: String, readTimeoutMillis: Int): RestClient =
        builder.clone()
            .baseUrl(baseUrl)
            .requestFactory(SimpleClientHttpRequestFactory().apply {
                setConnectTimeout(3_000)
                setReadTimeout(readTimeoutMillis)
            })
            .build()
}

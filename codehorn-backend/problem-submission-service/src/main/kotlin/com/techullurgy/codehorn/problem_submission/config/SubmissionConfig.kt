package com.techullurgy.codehorn.problem_submission.config

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.cloud.client.loadbalancer.LoadBalanced
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.web.client.RestClient
import java.time.Clock
import java.util.concurrent.Executor
import java.util.concurrent.Executors

@ConfigurationProperties(prefix = "submission")
data class SubmissionProperties(
    /** Base URLs. The defaults are Consul service ids, resolved by the load balancer. */
    val codeExecutionUrl: String = "http://code-execution-service",
    val contestServiceUrl: String = "http://contest-service",
    val dailyChallengeServiceUrl: String = "http://daily-challenge-service",
    val problemsServiceUrl: String = "http://problems-service",
    val userServiceUrl: String = "http://user-service",
    /** Turn off to use plain absolute URLs (local runs, tests). */
    val loadBalanced: Boolean = true,
    /** How many submissions are judged at the same time. */
    val workerThreads: Int = 4,
    val maxCodeLength: Int = 64 * 1024,
    /** Reporting to contest / daily challenge: attempts for connection errors and 5xx. */
    val reportAttempts: Int = 3,
    val reportRetryDelayMillis: Long = 200,
    val reportTimeoutMillis: Int = 10_000,
    val judgeTimeoutMillis: Int = 120_000,
    /** How long `POST /api/submit` waits for the verdict before answering 504 (the submission keeps being judged). */
    val syncWaitMillis: Long = 170_000
)

@Configuration
class SubmissionConfig {
    @Bean
    fun clock(): Clock = Clock.systemUTC()

    @Bean("submissionExecutor")
    fun submissionExecutor(props: SubmissionProperties): Executor =
        Executors.newFixedThreadPool(props.workerThreads.coerceAtLeast(1)) { r ->
            Thread(r, "submission-judge").apply { isDaemon = true }
        }

    @Bean
    @LoadBalanced
    @ConditionalOnProperty("submission.load-balanced", matchIfMissing = true)
    fun loadBalancedRestClientBuilder(): RestClient.Builder = RestClient.builder()

    @Bean
    @ConditionalOnProperty("submission.load-balanced", havingValue = "false")
    fun plainRestClientBuilder(): RestClient.Builder = RestClient.builder()

    @Bean("judgeRestClient")
    fun judgeRestClient(builder: RestClient.Builder, props: SubmissionProperties): RestClient =
        client(builder, props.codeExecutionUrl, props.judgeTimeoutMillis)

    @Bean("contestRestClient")
    fun contestRestClient(builder: RestClient.Builder, props: SubmissionProperties): RestClient =
        client(builder, props.contestServiceUrl, props.reportTimeoutMillis)

    @Bean("dailyChallengeRestClient")
    fun dailyChallengeRestClient(builder: RestClient.Builder, props: SubmissionProperties): RestClient =
        client(builder, props.dailyChallengeServiceUrl, props.reportTimeoutMillis)

    @Bean("problemsRestClient")
    fun problemsRestClient(builder: RestClient.Builder, props: SubmissionProperties): RestClient =
        client(builder, props.problemsServiceUrl, props.reportTimeoutMillis)

    @Bean("userRestClient")
    fun userRestClient(builder: RestClient.Builder, props: SubmissionProperties): RestClient =
        client(builder, props.userServiceUrl, props.reportTimeoutMillis)

    private fun client(builder: RestClient.Builder, baseUrl: String, readTimeoutMillis: Int): RestClient =
        builder.clone()
            .baseUrl(baseUrl)
            .requestFactory(SimpleClientHttpRequestFactory().apply {
                setConnectTimeout(3_000)
                setReadTimeout(readTimeoutMillis)
            })
            .build()
}

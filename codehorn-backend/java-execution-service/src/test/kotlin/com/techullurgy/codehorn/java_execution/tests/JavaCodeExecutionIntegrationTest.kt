package com.techullurgy.codehorn.java_execution.tests

import com.techullurgy.codehorn.common.code.execution.parsers.CodehornTestcaseParserStrategy
import com.techullurgy.codehorn.common.code.execution.services.CodeEvaluationService
import com.techullurgy.codehorn.common.models.*
import com.techullurgy.codehorn.java_execution.services.JavaCodeEvaluator
import com.techullurgy.codehorn.java_execution.services.JavaCodeEvaluatorFactory
import com.techullurgy.codehorn.java_execution.test_utils.TestEnvProvider
import com.techullurgy.codehorn.java_execution.test_utils.TestFileContent
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.utility.DockerImageName
import kotlin.system.measureTimeMillis
import com.techullurgy.codehorn.common.models.ExecutionResult
import com.techullurgy.codehorn.common.models.ExecutionVerdict
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Testcontainers
class JavaCodeExecutionIntegrationTest {

    companion object {

        @JvmStatic
        @Container
        private val dindContainer = GenericContainer(
            DockerImageName.parse("docker:29.10.2-dind")
        )
            .withPrivilegedMode(true)
            .withEnv("DOCKER_TLS_CERTDIR", "")
            .withExposedPorts(2375)
            .waitingFor(Wait.forLogMessage(".*API listen on \\[::\\]:2375.*\\n", 1))

        @JvmStatic
        @BeforeAll
        fun beforeAll() {
            val dockerPull = dindContainer.execInContainer(
                "docker", "pull", JavaCodeEvaluator.BASE_IMAGE
            )

            assertEquals(0, dockerPull.exitCode, "Pre pull failed: ${dockerPull.stderr}")
        }
    }

    private lateinit var codeEvaluationService: CodeEvaluationService

    private lateinit var parsedTestcaseProvider: (List<List<String>>) -> List<ParsedTestcase>

    @BeforeEach
    fun setup() {
        val dockerHostPort = dindContainer.getMappedPort(2375)
        val dockerHost = "tcp://${dindContainer.host}:$dockerHostPort"

        codeEvaluationService = CodeEvaluationService(
            codeEvaluatorFactory = JavaCodeEvaluatorFactory(
                envProvider = TestEnvProvider(
                    envMap = mapOf(
                        "APP_DOCKER_HOST" to dockerHost,
                    )
                )
            ),
        )

        val testcaseParserStrategy = CodehornTestcaseParserStrategy()

        parsedTestcaseProvider = {
            it.mapIndexed { index, inputs ->
                ProblemTestcase(
                    id = "${index+1}",
                    inputNames = listOf("x", "y"),
                    inputs = inputs,
                    masks = listOf(
                        TestcaseType(
                            dataType = TestcaseDataType.INT,
                            collectionType = TestcaseCollectionType.SINGLE
                        ),
                        TestcaseType(
                            dataType = TestcaseDataType.INT,
                            collectionType = TestcaseCollectionType.SINGLE
                        ),
                    ).map { it.mask }
                )
            }.map { pb ->
                ParsedTestcase(
                    id = pb.id,
                    testcase = testcaseParserStrategy.parse(pb)
                )
            }
        }
    }

    private fun verdictOf(results: Set<ExecutionResult>, testcaseId: String): ExecutionResult.Verdict =
        assertIs<ExecutionResult.Verdict>(
            results.firstOrNull { it is ExecutionResult.Verdict && it.testcaseId == testcaseId }
                ?: results.firstOrNull { it is ExecutionResult.NonExecutedVerdict && it.testcaseId == testcaseId },
            "testcase $testcaseId should have produced a verdict, got: $results"
        )

    @Test
    fun allTestcaseShouldBeAccepted() {
        val totalTimeTaken = measureTimeMillis {
            val testcases = listOf(
                listOf("29", "54"),
                listOf("89", "-182"),
                listOf("92783", "78884"),
            )
            val parsedTestcases = parsedTestcaseProvider(testcases)

            val fileContent = TestFileContent.AddTwoNumbers.buildWithUserCode(
                """   
                    class Solution {
                        public int addTwoNumbers(int x, int y) {
                            System.out.println("Answer is " + (x+y));
                            return x + y;
                        }
                    }
                """.trimIndent()
            )

            runBlocking {
                val results = codeEvaluationService.evaluateFor(
                    evaluationId = "test1",
                    fileContent = fileContent,
                    testcases = parsedTestcases
                )

                assertEquals(testcases.size, results.size)
                testcases.indices.forEach { i ->
                    val result = verdictOf(results, "${i + 1}")
                    assertEquals(ExecutionVerdict.Accepted, result.verdict, "testcase ${i + 1}")
                    assertEquals(result.expected.trim(), result.actual.trim(), "testcase ${i + 1}")
                }
                assertEquals(
                    listOf("83", "-93", "171667"),
                    testcases.indices.map { verdictOf(results, "${it + 1}").expected.trim() }
                )
            }
        }

        println("===== TOTAL TIME TAKEN : [$totalTimeTaken] milliseconds ======")
    }

    @Test
    fun compilationError() {
        val totalTimeTaken = measureTimeMillis {
            val testcases = listOf(
                listOf("29", "54"),
                listOf("89", "-182"),
                listOf("92783", "78884"),
            )
            val parsedTestcases = parsedTestcaseProvider(testcases)

            val fileContent = TestFileContent.AddTwoNumbers.buildWithUserCode(
                """   
                    class Solution {
                        public int addTwoNumbers(int x, int y) {
                            System.out.println("Answer is " + (x+y))
                            return x + y;
                        }
                    }
                """.trimIndent()
            )

            runBlocking {
                val results = codeEvaluationService.evaluateFor(
                    evaluationId = "test2",
                    fileContent = fileContent,
                    testcases = parsedTestcases
                )

                assertEquals(1, results.size)
                val error = assertIs<ExecutionResult.CompilationError>(results.single())
                assertEquals("test2", error.executionId)
                assertTrue(error.error.isNotBlank(), "compiler/syntax error output should not be blank")
            }
        }

        println("===== TOTAL TIME TAKEN : [$totalTimeTaken] milliseconds ======")
    }

    @Test
    fun runtimeError() {
        val totalTimeTaken = measureTimeMillis {
            val testcases = listOf(
                listOf("29", "54"),
                listOf("89", "-182"),
                listOf("92783", "78884"),
            )
            val parsedTestcases = parsedTestcaseProvider(testcases)

            val fileContent = TestFileContent.AddTwoNumbers.buildWithUserCode(
                """
                    class Solution {
                        public int addTwoNumbers(int x, int y) {
                            System.out.println("Answer is " + (x+y));
                            if(x == 89) {
                                int unused = x / 0; // Divide by Zero
                            }
                            return x + y;
                        }
                    }
                """.trimIndent()
            )

            runBlocking {
                val results = codeEvaluationService.evaluateFor(
                    evaluationId = "test3",
                    fileContent = fileContent,
                    testcases = parsedTestcases
                )

                assertEquals(testcases.size, results.size)
                assertEquals(ExecutionVerdict.Accepted, verdictOf(results, "1").verdict)
                assertIs<ExecutionVerdict.RuntimeError>(verdictOf(results, "2").verdict)
                assertEquals(ExecutionVerdict.Accepted, verdictOf(results, "3").verdict)
            }
        }

        println("===== TOTAL TIME TAKEN : [$totalTimeTaken] milliseconds ======")
    }

    @Test
    fun wrongAnswer() {
        val testcases = listOf(
            listOf("29", "54"),
            listOf("89", "-182"),
            listOf("92783", "78884"),
        )
        val fileContent = TestFileContent.AddTwoNumbers.buildWithUserCode(
            """
                    class Solution {
                        public int addTwoNumbers(int x, int y) {
                            return x + y + (x == 89 ? 1 : 0);
                        }
                    }
            """.trimIndent()
        )

        runBlocking {
            val results = codeEvaluationService.evaluateFor(
                evaluationId = "test5",
                fileContent = fileContent,
                testcases = parsedTestcaseProvider(testcases)
            )

            assertEquals(testcases.size, results.size)
            assertEquals(ExecutionVerdict.Accepted, verdictOf(results, "1").verdict)
            assertEquals(ExecutionVerdict.WrongAnswer, verdictOf(results, "2").verdict)
            assertEquals("-93", verdictOf(results, "2").expected.trim())
            assertEquals("-92", verdictOf(results, "2").actual.trim())
            assertEquals(ExecutionVerdict.Accepted, verdictOf(results, "3").verdict)
        }
    }

    @Test
    fun timeLimitExceeded() {
        val totalTimeTaken = measureTimeMillis {
            val testcases = listOf(
                listOf("29", "54"),
                listOf("89", "-182"),
                listOf("92783", "78884"),
            )
            val parsedTestcases = parsedTestcaseProvider(testcases)

            val fileContent = TestFileContent.AddTwoNumbers.buildWithUserCode(
                """
                    class Solution {
                        public int addTwoNumbers(int x, int y) {
                            System.out.println("Answer is " + (x+y));
                            if(x == 89) {
                                while(true) {}
                            }
                            return x + y;
                        }
                    }
                """.trimIndent()
            )

            runBlocking {
                val results = codeEvaluationService.evaluateFor(
                    evaluationId = "test4",
                    fileContent = fileContent,
                    testcases = parsedTestcases
                )

                assertEquals(testcases.size, results.size)
                assertEquals(ExecutionVerdict.Accepted, verdictOf(results, "1").verdict)
                assertEquals(ExecutionVerdict.TimeLimitExceeded, verdictOf(results, "2").verdict)
                assertEquals(ExecutionVerdict.Accepted, verdictOf(results, "3").verdict)
            }
        }

        println("===== TOTAL TIME TAKEN : [$totalTimeTaken] milliseconds ======")
    }
}
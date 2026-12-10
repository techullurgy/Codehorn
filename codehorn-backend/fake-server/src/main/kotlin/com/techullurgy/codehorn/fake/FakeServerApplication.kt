package com.techullurgy.codehorn.fake

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

/**
 * Fake Codehorn: the whole backend (gateway, auth, users, problems, judging, submissions, daily challenge, contests)
 * as one process with in-memory state, speaking the same HTTP contracts as the real gateway.
 *
 * Nothing is executed: the verdict of a run or submission comes from the code itself, see [FakeJudge]. Everything the
 * real system can answer, including failures, can be produced on purpose, see the control API in [ControlController].
 */
@SpringBootApplication
class FakeServerApplication

fun main(args: Array<String>) {
    runApplication<FakeServerApplication>(*args)
}

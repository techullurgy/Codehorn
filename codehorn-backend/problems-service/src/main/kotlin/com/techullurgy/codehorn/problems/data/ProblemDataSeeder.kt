package com.techullurgy.codehorn.problems.data

import org.springframework.boot.CommandLineRunner
import org.springframework.stereotype.Component

@org.springframework.context.annotation.Profile("mongo")
@Component
class ProblemDataSeeder(
    private val mongoRepo: SpringDataMongoProblemRepository,
    private val inMemoryRepo: InMemoryProblemRepository
) : CommandLineRunner {

    override fun run(vararg args: String) {
        runCatching {
            val seedProblems = inMemoryRepo.findAll(null, null, null)
            if (mongoRepo.count() == 0L) {
                mongoRepo.saveAll(seedProblems)
                println("ProblemDataSeeder: Successfully seeded ${seedProblems.size} problems into MongoDB.")
            } else {
                // Problems stored before judging existed have no execution data: add it, touch nothing else.
                val upgraded = seedProblems.mapNotNull { seed ->
                    val stored = mongoRepo.findById(seed.id).orElse(null)
                    if (stored != null && stored.execution == null && seed.execution != null) {
                        stored.copy(execution = seed.execution)
                    } else null
                }
                if (upgraded.isNotEmpty()) {
                    mongoRepo.saveAll(upgraded)
                    println("ProblemDataSeeder: Added execution data to ${upgraded.size} stored problems.")
                }
            }
        }.onFailure { ex ->
            println("ProblemDataSeeder: MongoDB not connected or error during seeding: ${ex.message}")
        }
    }
}

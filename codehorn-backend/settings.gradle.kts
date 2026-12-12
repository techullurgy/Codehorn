rootProject.name = "Codehorn"

// Which modules this build loads.
//
// By default every module is included. An optional, git-ignored `settings.local.properties` next to this file
// narrows that, so a build for one target configures only what it needs:
//
//     modules=fake-server
//     modules=problems-service,code-execution-service
//
// Modules that a chosen module needs (`project(":x")` dependencies, test ones included) are added automatically.
// Unknown names fail the build with the list of valid ones. No file, or no `modules` key, means everything.
val allModules = listOf(
    "gateway-service",
    "auth-service",
    "user-service",
    "problems-service",
    "problem-submission-service",
    "contest-service",
    "daily-challenge-service",
    "code-submission-service",
    "code-execution-service",
    "c-execution-service",
    "cpp-execution-service",
    "java-execution-service",
    "python-execution-service",
    "javascript-execution-service",
    "common-code-execution",
    "common",
    // One process that answers every request the client makes, with in-memory state. For frontend and client tests.
    "fake-server",
)

// Module -> modules its build.gradle.kts depends on.
val needs = mapOf(
    "common-code-execution" to listOf("common"),
    "python-execution-service" to listOf("common", "common-code-execution"),
    "javascript-execution-service" to listOf("common", "common-code-execution"),
    "java-execution-service" to listOf("common", "common-code-execution"),
    "c-execution-service" to listOf("common", "common-code-execution"),
    "cpp-execution-service" to listOf("common", "common-code-execution"),
    "code-execution-service" to listOf("common", "common-code-execution", "problems-service"),
    "problem-submission-service" to listOf("common", "contest-service", "daily-challenge-service"),
    "user-service" to listOf("common"),
    "problems-service" to listOf("common"),
)

val localSettings = java.util.Properties().apply {
    val file = rootDir.resolve("settings.local.properties")
    if (file.isFile) file.reader().use { load(it) }
}

val requested = localSettings.getProperty("modules")
    ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
    ?: allModules

val unknown = requested - allModules.toSet()
require(unknown.isEmpty()) { "settings.local.properties: unknown modules $unknown. Valid: $allModules" }

val selected = linkedSetOf<String>()
fun select(module: String) {
    if (selected.add(module)) needs[module].orEmpty().forEach(::select)
}
requested.forEach(::select)

allModules.filter { it in selected }.forEach { include(it) }

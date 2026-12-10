rootProject.name = "Codehorn"

include("gateway-service")
include("auth-service")
include("user-service")
include("problems-service")
include("problem-submission-service")
include("contest-service")
include("daily-challenge-service")
include("code-submission-service")
include("code-execution-service")
include("c-execution-service")
include("cpp-execution-service")
include("java-execution-service")
include("python-execution-service")
include("javascript-execution-service")

include("common-code-execution")
include("common")
// One process that answers every request the client makes, with in-memory state. For frontend and client tests.
include("fake-server")

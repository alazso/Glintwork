// Answers every paper-api request of every project with the version named by NEWEST_PAPER.
val newestPaper: String = System.getenv("NEWEST_PAPER")?.takeIf { it.isNotBlank() }
    ?: throw GradleException("NEWEST_PAPER names no paper-api version")

allprojects {
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "io.papermc.paper" && requested.name == "paper-api") {
                useVersion(newestPaper)
                because("the weekly build against the newest Paper")
            }
        }
    }
}

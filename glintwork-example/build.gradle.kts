plugins {
    id("so.alaz.taffy.java")
}

description = "An example plugin that uses the Glintwork API. It is never published."

// -Pglintwork.example.published=true builds against the API of this version on repo.alaz.so.
val published = providers.gradleProperty("glintwork.example.published").map(String::toBoolean).getOrElse(false)

dependencies {
    compileOnly(alaz.paper.api)
    if (published) {
        compileOnly("so.alaz.glintwork:glintwork-api:${project.version}")
    } else {
        compileOnly(project(":glintwork-api"))
    }
}

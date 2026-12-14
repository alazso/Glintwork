plugins {
    id("so.alaz.taffy.paper-api")
}

description = "The public API of Glintwork."

dependencies {
    compileOnly(alaz.paper.api)
}

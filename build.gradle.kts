plugins {
    id("so.alaz.taffy.paper-plugin")
}

description = "Custom enchantments for Paper servers, with CrazyEnchantments items read in place."

dependencies {
    compileOnly(alaz.paper.api)
    implementation(project(":glintwork-api"))
    implementation(alaz.taffy.platform)

    testImplementation(alaz.junit.jupiter)
    testRuntimeOnly(alaz.junit.platform.launcher)
}

coverage {
    exclusions.add("**/GlintworkPlugin.class")
}

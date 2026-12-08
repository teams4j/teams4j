plugins {
    id("teams4j.java-conventions")
    id("teams4j.publish-conventions")
}

description = "Jackson binding for the Adaptive Cards model"

dependencies {
    api(project(":teams4j-cards"))
    // No BOM: an exported platform would raise every consumer's Jackson to ours.
    api(libs.jackson.databind)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj)
    testImplementation(project(":teams4j-teams-profile"))
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Must sit in the module that owns DocumentedCardsTest: Gradle does not forward -D to the test JVM.
tasks.test {
    systemProperty("teams4j.golden.update", providers.gradleProperty("goldenUpdate").getOrElse("false"))
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom.description.set(project.description)
}

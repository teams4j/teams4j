plugins {
    id("teams4j.java-conventions")
    id("teams4j.publish-conventions")
    id("teams4j.no-runtime-dependency-conventions")
}

description = "Microsoft Teams Workflows webhook client (rate limiting, retries, pluggable HTTP transport)"

dependencies {
    api(project(":teams4j-cards"))
    api(project(":teams4j-teams-profile"))
    api(project(":teams4j-http"))

    compileOnly(platform(libs.jackson.bom))
    compileOnly(libs.jackson.annotations)

    testImplementation(project(":teams4j-cards-jackson2"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj)
    testImplementation(libs.wiremock)
    testRuntimeOnly(libs.junit.platform.launcher)
}

forbiddenRuntimeDependencies {
    groups.set(setOf("com.fasterxml.jackson"))
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom.description.set(project.description)
}

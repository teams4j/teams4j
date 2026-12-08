plugins {
    id("teams4j.kotlin-conventions")
    id("teams4j.publish-conventions")
}

description = "Ktor routing for the teams4j bot endpoint"

val ktorLine = providers.gradleProperty("ktorLine").getOrElse("baseline")

dependencies {
    api(project(":teams4j-bot-kotlin"))
    api(libs.ktor.server.core)

    // kotlinx binding only: a green suite proves this path runs without Jackson.
    testImplementation(project(":teams4j-cards-kotlinx"))
    testImplementation(testFixtures(project(":teams4j-bot")))
    testImplementation(libs.ktor.server.test.host)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj)
    testRuntimeOnly(libs.junit.platform.launcher)
    when (ktorLine) {
        "baseline" -> {}
        "latest" -> testImplementation(platform("io.ktor:ktor-bom:latest.release"))
        else -> error("ktorLine must be baseline or latest, got '$ktorLine'")
    }
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom.description.set(project.description)
}

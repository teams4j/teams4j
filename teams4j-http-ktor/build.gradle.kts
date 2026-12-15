plugins {
    id("teams4j.kotlin-conventions")
    id("teams4j.publish-conventions")
}

description = "Ktor client transport for the teams4j clients"

val ktorLine = providers.gradleProperty("ktorLine").getOrElse("baseline")

dependencies {
    api(project(":teams4j-http"))
    api(libs.ktor.client.core)

    testImplementation(libs.ktor.client.mock)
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

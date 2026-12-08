plugins {
    id("teams4j.java-conventions")
    id("teams4j.publish-conventions")
    id("teams4j.no-runtime-dependency-conventions")
    `java-test-fixtures`
}

description = "Microsoft Teams bot support: the Activity model, Bot Connector client and inbound token verification"

dependencies {
    api(project(":teams4j-cards"))
    api(project(":teams4j-teams-profile"))
    api(project(":teams4j-http"))

    testImplementation(project(":teams4j-cards-jackson2"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj)
    testImplementation(libs.wiremock)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Test fixtures stay out of the published component.
val javaComponent = components["java"] as AdhocComponentWithVariants
javaComponent.withVariantsFromConfiguration(configurations["testFixturesApiElements"]) { skip() }
javaComponent.withVariantsFromConfiguration(configurations["testFixturesRuntimeElements"]) { skip() }

forbiddenRuntimeDependencies {
    groups.set(setOf("com.fasterxml.jackson", "org.jetbrains.kotlin", "org.jetbrains.kotlinx"))
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom.description.set(project.description)
}

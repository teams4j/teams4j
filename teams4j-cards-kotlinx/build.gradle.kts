plugins {
    id("teams4j.kotlin-conventions")
    id("teams4j.publish-conventions")
}

description = "kotlinx.serialization binding for the Adaptive Cards model"

sourceSets {
    main {
        kotlin.srcDir("src/generated/kotlin")
    }
    // Shared, not copied: the agreement test must read the very same samples as the Jackson binding.
    test {
        resources.srcDir("../teams4j-cards-jackson2/src/test/resources")
    }
}

dependencies {
    api(project(":teams4j-cards"))
    api(libs.kotlinx.serialization.json)

    testImplementation(project(":teams4j-cards-jackson2"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj)
    testRuntimeOnly(libs.junit.platform.launcher)
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom.description.set(project.description)
}

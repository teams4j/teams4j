plugins {
    id("teams4j.java-conventions")
    id("teams4j.publish-conventions")
    id("teams4j.no-runtime-dependency-conventions")
}

description = "Adaptive Cards object model and builder DSL for the JVM (no Teams dependency)"

sourceSets {
    main {
        java.srcDir("src/generated/java")
    }
}

dependencies {
    // compileOnly: no Jackson may reach a consumer's classpath.
    compileOnly(platform(libs.jackson.bom))
    compileOnly(libs.jackson.annotations)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj)
    testRuntimeOnly(libs.junit.platform.launcher)
}

forbiddenRuntimeDependencies {
    groups.set(setOf("com.fasterxml.jackson"))
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom.description.set(project.description)
}

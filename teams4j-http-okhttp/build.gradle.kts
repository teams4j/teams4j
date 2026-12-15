plugins {
    id("teams4j.java-conventions")
    id("teams4j.publish-conventions")
}

description = "OkHttp transport for the teams4j clients"

val okhttpLine = providers.gradleProperty("okhttpLine").getOrElse("baseline")

dependencies {
    api(project(":teams4j-http"))
    // A lower bound: the application's OkHttp wins.
    api(libs.okhttp)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj)
    testRuntimeOnly(libs.junit.platform.launcher)
    when (okhttpLine) {
        "baseline" -> {}
        "latest" -> testImplementation(platform("com.squareup.okhttp3:okhttp-bom:latest.release"))
        else -> error("okhttpLine must be baseline or latest, got '$okhttpLine'")
    }
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom.description.set(project.description)
}

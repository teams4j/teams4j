plugins {
    `java-platform`
    id("teams4j.publish-conventions")
}

description = "teams4j BOM — aligns versions of all teams4j modules"

dependencies {
    constraints {
        api(project(":teams4j-cards"))
        api(project(":teams4j-cards-kotlin"))
        api(project(":teams4j-cards-jackson2"))
        api(project(":teams4j-cards-jackson3"))
        api(project(":teams4j-cards-kotlinx"))
        api(project(":teams4j-teams-profile"))
        api(project(":teams4j-http"))
        api(project(":teams4j-http-okhttp"))
        api(project(":teams4j-http-ktor"))
        api(project(":teams4j-webhook"))
        api(project(":teams4j-webhook-kotlin"))
        api(project(":teams4j-webhook-spring-boot3-starter"))
        api(project(":teams4j-webhook-spring-boot4-starter"))
        api(project(":teams4j-logging-core"))
        api(project(":teams4j-logback"))
        api(project(":teams4j-log4j2"))
        api(project(":teams4j-bot"))
        api(project(":teams4j-bot-kotlin"))
        api(project(":teams4j-bot-spring-boot3-starter"))
        api(project(":teams4j-bot-spring-boot4-starter"))
        api(project(":teams4j-bot-ktor"))
    }
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom.description.set(project.description)
}

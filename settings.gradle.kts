rootProject.name = "teams4j"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include(":teams4j-cards")

include(":teams4j-cards-kotlin")

include(":teams4j-cards-jackson2")
include(":teams4j-cards-jackson3")
include(":teams4j-cards-kotlinx")

include(":teams4j-teams-profile")

include(":teams4j-http")
include(":teams4j-http-okhttp")
include(":teams4j-http-ktor")

include(":teams4j-webhook")
include(":teams4j-webhook-kotlin")
include(":teams4j-webhook-spring-boot3-starter")
include(":teams4j-webhook-spring-boot4-starter")

include(":teams4j-logging-core")
include(":teams4j-logback")
include(":teams4j-log4j2")

include(":teams4j-bot")
include(":teams4j-bot-kotlin")
include(":teams4j-bot-spring-boot3-starter")
include(":teams4j-bot-spring-boot4-starter")
include(":teams4j-bot-ktor")

include(":teams4j-bom")

include(":codegen")
include(":teams4j-fuzz")

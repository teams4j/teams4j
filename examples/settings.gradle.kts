rootProject.name = "teams4j-examples"

pluginManagement {
    repositories {
        gradlePluginPortal()
    }
    plugins {
        kotlin("jvm") version (extra["kotlinVersion"] as String)
    }
}

dependencyResolutionManagement {
    repositories {
        // Published artifacts only, never the source tree: that is what the examples verify.
        mavenLocal()
        mavenCentral()
    }
}

include(":java-plain")
include(":kotlin-coroutines")
include(":spring-boot")
include(":logback")
include(":log4j2")
include(":bot-spring-boot")
include(":bot-ktor")
include(":playground-e2e")

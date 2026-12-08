plugins {
    java
    kotlin("jvm") apply false
}

subprojects {
    apply(plugin = "java")

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(17))
    }

    dependencies {
        add("implementation", platform("io.github.teams4j:teams4j-bom:${property("teams4jVersion")}"))
    }
}

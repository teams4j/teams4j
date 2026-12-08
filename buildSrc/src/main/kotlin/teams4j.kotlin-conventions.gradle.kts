import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("teams4j.java-conventions")
    kotlin("jvm")
    id("dev.detekt")
    id("org.jetbrains.dokka")
}

// Must match teams4j.java-conventions.
val javaRelease = 17
val javaToolchain = 21

// Mirrors kotlinBaseline in gradle/libs.versions.toml by hand.
val kotlinBaseline = KotlinVersion.KOTLIN_2_3
val kotlinBaselineStdlib = "2.3.21"

kotlin {
    coreLibrariesVersion = kotlinBaselineStdlib
    compilerOptions {
        explicitApi()
        allWarningsAsErrors.set(true)
    }

    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

@OptIn(ExperimentalAbiValidation::class)
tasks.named("check") {
    dependsOn(kotlin.abiValidation.checkTaskProvider)
}

tasks.named<KotlinCompile>("compileKotlin") {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(javaRelease.toString()))
        languageVersion.set(kotlinBaseline)
        apiVersion.set(kotlinBaseline)
        // Without this the 21 JDK's APIs are on the compile classpath even at target 17.
        freeCompilerArgs.add("-Xjdk-release=$javaRelease")
    }
}

tasks.named<KotlinCompile>("compileTestKotlin") {
    compilerOptions.jvmTarget.set(JvmTarget.fromTarget(javaToolchain.toString()))
}

// Writes the same file as `sourcesJar`; with both enabled a rebuild is not reproducible.
tasks.named("kotlinSourcesJar") {
    enabled = false
}

tasks.named<Jar>("sourcesJar") {
    includeEmptyDirs = false
}

val kotlinLibs = extensions.getByType<VersionCatalogsExtension>().named("libs")

configure<com.diffplug.gradle.spotless.SpotlessExtension> {
    kotlin {
        target("src/main/kotlin/**/*.kt", "src/test/kotlin/**/*.kt")
        ktlint(kotlinLibs.findVersion("ktlint").orElseThrow().requiredVersion)
        trimTrailingWhitespace()
        endWithNewline()
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.layout.projectDirectory.file("config/detekt.yml"))
}

tasks.withType<dev.detekt.gradle.Detekt>().configureEach {
    // setSource, not exclude(): patterns match relative to each source root, and src/generated/kotlin is one.
    setSource(
        when (name) {
            "detektMain" -> files("src/main/kotlin")
            "detektTest" -> files("src/test/kotlin")
            else -> files("src/main/kotlin", "src/test/kotlin")
        },
    )
    jvmTarget.set(javaRelease.toString())
    reports {
        html.required.set(false)
        checkstyle.required.set(false)
        sarif.required.set(false)
        markdown.required.set(false)
    }
}
tasks.withType<dev.detekt.gradle.DetektCreateBaselineTask>().configureEach {
    jvmTarget.set(javaRelease.toString())
}

tasks.named("check") {
    dependsOn(tasks.withType<dev.detekt.gradle.Detekt>())
}

dokka {
    dokkaSourceSets.configureEach {
        documentedVisibilities.set(setOf(org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier.Public))
        sourceLink {
            localDirectory.set(projectDir)
            remoteUrl("https://github.com/teams4j/teams4j/tree/main/${project.name}")
            remoteLineSuffix.set("#L")
        }
    }
}

tasks.named<Jar>("javadocJar") {
    from(tasks.named("dokkaGeneratePublicationHtml"))
}

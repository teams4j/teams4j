import com.diffplug.gradle.spotless.SpotlessExtension
import net.ltgt.gradle.errorprone.errorprone

plugins {
    `java-library`
    id("com.diffplug.spotless")
    id("net.ltgt.errorprone")
    jacoco
}

// Kept in step with gradle/libs.versions.toml by hand.
val javaRelease = 17
val javaToolchain = 21

// -PtestJdk=25 runs the tests on a newer JDK. Not lower: the tests use Java 21 switch patterns.
val testJdk = providers.gradleProperty("testJdk").map(String::toInt).getOrElse(javaToolchain)
check(testJdk >= javaToolchain) { "testJdk must be $javaToolchain or newer, got $testJdk" }

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaToolchain))
    }
    withSourcesJar()
    withJavadocJar()
}

// Precompiled script plugins get no `libs.` accessors.
val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
val jspecify = libs.findLibrary("jspecify").orElseThrow()

jacoco {
    toolVersion = libs.findVersion("jacoco").orElseThrow().requiredVersion
}

// Only teams4j's classes: probes deepen every frame, and the nesting-limit tests measure stack depth.
tasks.withType<Test>().configureEach {
    extensions.configure<JacocoTaskExtension> { includes = listOf("io.github.teams4j.*") }
}

dependencies {
    "compileOnly"(jspecify)
    "testCompileOnly"(jspecify)
    "errorprone"(libs.findLibrary("errorprone-core").orElseThrow())
    "errorprone"(libs.findLibrary("nullaway").orElseThrow())

    // compileOnly so javac and javadoc can resolve the model's Jackson annotations (`classfile` lint).
    "compileOnly"(platform(libs.findLibrary("jackson-bom").orElseThrow()))
    "compileOnly"(libs.findLibrary("jackson-annotations").orElseThrow())
    "testCompileOnly"(platform(libs.findLibrary("jackson-bom").orElseThrow()))
    "testCompileOnly"(libs.findLibrary("jackson-annotations").orElseThrow())
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-serial,-processing", "-parameters", "-Werror"))
}

tasks.named<JavaCompile>("compileJava") {
    options.release.set(javaRelease)
}
tasks.named<JavaCompile>("compileTestJava") {
    options.release.set(javaToolchain)
}

tasks.withType<JavaCompile>().configureEach {
    options.errorprone {
        disableWarningsInGeneratedCode.set(true)
        excludedPaths.set(".*/(src/generated/java|codegen/src)/.*")
        error("NullAway")
        option("NullAway:AnnotatedPackages", "io.github.teams4j")
        option("NullAway:JSpecifyMode", "true")
        // The retry tests spell a doubling sequence in ms on purpose.
        disable("CanonicalDuration")
    }
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        addStringOption("Xdoclint:none", "-quiet")
    }
}

// -PjacksonLine=latest: dynamic on purpose, test classpath only.
val jacksonLine = providers.gradleProperty("jacksonLine").getOrElse("baseline")
when (jacksonLine) {
    "baseline" -> {}
    "latest" -> dependencies {
        "testImplementation"(platform("com.fasterxml.jackson:jackson-bom:latest.release"))
        "testImplementation"(platform("tools.jackson:jackson-bom:latest.release"))
    }
    else -> error("jacksonLine must be baseline or latest, got '$jacksonLine'")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(testJdk)) })
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// No removeUnusedImports(): it resolves a formatter classpath at execution time and fails the first run.
configure<SpotlessExtension> {
    java {
        target("src/main/java/**/*.java", "src/test/java/**/*.java", "src/fuzz/java/**/*.java")
        palantirJavaFormat(libs.findVersion("palantirJavaFormat").orElseThrow().requiredVersion)
        importOrder("java", "javax", "", "io.github.teams4j")
        trimTrailingWhitespace()
        leadingTabsToSpaces(4)
        endWithNewline()
    }
    kotlinGradle {
        target("*.gradle.kts")
        trimTrailingWhitespace()
        endWithNewline()
    }
}

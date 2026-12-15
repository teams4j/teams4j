import org.jreleaser.model.Active
import org.jreleaser.model.api.deploy.maven.MavenCentralMavenDeployer.Stage

plugins {
    // For `clean`: the JReleaser plugin orders its tasks against it.
    base
    alias(libs.plugins.git.version)
    alias(libs.plugins.jreleaser)
    `jacoco-report-aggregation`
}

// The Boot 4 starters compile the Boot 3 starters' sources, so they are left out.
dependencies {
    listOf(
        "cards", "cards-kotlin", "cards-jackson2", "cards-jackson3", "cards-kotlinx", "teams-profile", "http", "http-okhttp", "http-ktor",
        "webhook", "webhook-kotlin", "webhook-spring-boot3-starter", "logging-core", "logback", "log4j2",
        "bot", "bot-kotlin", "bot-spring-boot3-starter", "bot-ktor",
    ).forEach { jacocoAggregation(project(":teams4j-$it")) }
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

reporting {
    reports {
        register<JacocoCoverageReport>("testCodeCoverageReport") {
            testSuiteName = "test"
        }
    }
}

// Version from the nearest `vX.Y.Z` tag; off the tag or dirty, the next patch's SNAPSHOT.
@Suppress("UNCHECKED_CAST")
val versionDetails = extra["versionDetails"] as groovy.lang.Closure<com.palantir.gradle.gitversion.VersionDetails>
val git = versionDetails()
val releaseTag = Regex("""v(\d+)\.(\d+)\.(\d+)""")
val commitHash = Regex("""[0-9a-f]{7,40}""")
val lastTag = git.lastTag
val derivedVersion = when {
    lastTag == null || commitHash.matches(lastTag) -> "0.1.0-SNAPSHOT"
    !releaseTag.matches(lastTag) -> error(
        "The nearest tag is '$lastTag', which is not a release tag (vX.Y.Z). Only release tags may " +
            "exist in this repository: the version is derived from the nearest one."
    )
    else -> {
        val (major, minor, patch) = releaseTag.matchEntire(lastTag)!!.groupValues.drop(1).map(String::toInt)
        if (git.isCleanTag) "$major.$minor.$patch" else "$major.$minor.${patch + 1}-SNAPSHOT"
    }
}
allprojects { version = derivedVersion }

// Replaces the plugin's action, which the configuration cache refuses.
tasks.named("printVersion") {
    actions.clear()
    // A local: a lambda that reaches for the script is not serialisable.
    val v = derivedVersion
    doLast { println(v) }
}

// Central counts every file against its limits: it needs md5/sha1 only, and the SBOMs ship in the GitHub release zip.
val pruneStagingForCentral = tasks.register<Delete>("pruneStagingForCentral") {
    group = "publishing"
    description = "Deletes the files Central does not need from the staging directory."
    val staging = layout.buildDirectory.dir("staging-deploy")
    delete(staging.map { it.asFileTree.matching { include("**/*.asc.md5", "**/*.asc.sha1", "**/*.sha256", "**/*.sha512", "**/*-cyclonedx.json*") } })
    mustRunAfter(subprojects.map { it.tasks.matching { t -> t.name == "publishAllPublicationsToStagingRepository" } })
}

tasks.named("jreleaserDeploy") { dependsOn(pruneStagingForCentral) }

jreleaser {
    project {
        description.set("Adaptive Cards and Microsoft Teams for the JVM")
        copyright.set("2026 teams4j contributors")
        license.set("Apache-2.0")
        inceptionYear.set("2026")
        authors.set(listOf("teams4j contributors"))
        links { homepage.set("https://github.com/teams4j/teams4j") }
    }

    // Gradle's signing plugin signs instead.
    signing { active.set(Active.NEVER) }

    release {
        github {
            repoOwner.set("teams4j")
            name.set("teams4j")
            skipTag.set(true)
            skipRelease.set(true)
            changelog {
                formatted.set(Active.ALWAYS)
                preset.set("conventional-commits")
                skipMergeCommits.set(true)
                hide {
                    categories.set(listOf("merge"))
                    contributors.set(listOf("[bot]", "GitHub"))
                }
            }
        }
    }

    deploy {
        maven {
            mavenCentral {
                create("sonatype") {
                    active.set(Active.ALWAYS)
                    url.set("https://central.sonatype.com/api/v1/publisher")
                    stagingRepository("build/staging-deploy")
                    applyMavenCentralRules.set(true)
                    // applyMavenCentralRules also turns on the deployer's own signing; Gradle already signed.
                    sign.set(false)
                    // On, it puts back every sha256/sha512 that the prune deletes; Gradle already wrote md5/sha1.
                    checksums.set(false)
                    // UPLOAD leaves publishing a manual step in the Portal: it cannot be undone.
                    stage.set(
                        providers.gradleProperty("releaseStage").orElse("UPLOAD")
                            .map { Stage.valueOf(it.uppercase()) }
                    )
                }
            }
        }
    }
}

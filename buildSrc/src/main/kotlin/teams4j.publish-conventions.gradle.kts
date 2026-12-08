plugins {
    `maven-publish`
    signing
}

val repoUrl = "https://github.com/teams4j/teams4j"

plugins.withId("java-library") {
    publishing.publications.register<MavenPublication>("maven") {
        from(components["java"])
    }
}
plugins.withId("java-platform") {
    publishing.publications.register<MavenPublication>("maven") {
        from(components["javaPlatform"])
    }
}

// Everything that varies between builds is off, so the SBOM is reproducible.
plugins.withId("java-library") {
    apply(plugin = "org.cyclonedx.bom")
    val sbom = tasks.named<org.cyclonedx.gradle.CyclonedxDirectTask>("cyclonedxDirectBom") {
        includeConfigs = listOf("runtimeClasspath")
        includeBomSerialNumber = false
        includeBuildSystem = false
        // Stated, or the plugin reads the git remote, which differs per clone.
        externalReferences = listOf(
            org.cyclonedx.model.ExternalReference().apply {
                type = org.cyclonedx.model.ExternalReference.Type.VCS
                url = "$repoUrl.git"
            }
        )
        xmlOutput.unsetConvention()
        jsonOutput = layout.buildDirectory.file("reports/cyclonedx-direct/${project.name}-${project.version}-cyclonedx.json")
        // The plugin has no switch for the timestamp, the one field left that changes per run.
        val json = jsonOutput
        doLast {
            val file = json.get().asFile
            file.writeText(file.readText().replace(Regex("""\n\s*"timestamp"\s*:\s*"[^"]*","""), ""))
        }
    }
    publishing.publications.named<MavenPublication>("maven") {
        artifact(sbom.flatMap { it.jsonOutput }) {
            classifier = "cyclonedx"
            extension = "json"
        }
    }
}

// Each module's build file sets pom.description itself.
val artifactName = project.name

publishing.publications.withType<MavenPublication>().configureEach {
    pom {
        name.set(artifactName)
        url.set(repoUrl)
        inceptionYear.set("2026")
        licenses {
            license {
                name.set("The Apache License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
            }
        }
        developers {
            developer {
                id.set("teams4j")
                name.set("teams4j contributors")
                url.set("https://github.com/teams4j")
            }
        }
        scm {
            url.set(repoUrl)
            connection.set("scm:git:$repoUrl.git")
            developerConnection.set("scm:git:ssh://git@github.com/teams4j/teams4j.git")
        }
    }
}

signing {
    val key = providers.environmentVariable("SIGNING_KEY").orNull
    val gpgKeyName = providers.gradleProperty("signing.gnupg.keyName").orNull
    isRequired = key != null || gpgKeyName != null
    when {
        key != null -> useInMemoryPgpKeys(key, providers.environmentVariable("SIGNING_PASSWORD").orNull)
        gpgKeyName != null -> useGpgCmd()
    }
    if (isRequired) {
        sign(publishing.publications)
    }
}

// Staging is exempt: the release workflow signs what is in it.
tasks.withType<PublishToMavenRepository>().configureEach {
    if (name.endsWith("ToStagingRepository")) return@configureEach
    // Locals, so the action captures values rather than the script (configuration cache).
    val releaseVersion = !project.version.toString().endsWith("SNAPSHOT")
    val signingConfigured = project.extensions.getByType<SigningExtension>().isRequired
    doFirst {
        if (releaseVersion && !signingConfigured) {
            throw GradleException("a release version is published only signed: configure signing.gnupg.keyName or SIGNING_KEY")
        }
    }
}

// Java modules only: japicmp reads bytecode, where a Kotlin `internal` is public.
val apiBaseline = providers.gradleProperty("apiBaseline").orNull

if (apiBaseline != null) {
    plugins.withId("java-library") {
        if (pluginManager.hasPlugin("org.jetbrains.kotlin.jvm")) return@withId
        // A module new or renamed since the baseline sets this in its gradle.properties.
        if (findProperty("teams4j.noApiBaseline") == "true") return@withId

        apply(plugin = "me.champeau.gradle.japicmp")

        // Fetched by URL: as a dependency, Gradle substitutes the project and compares the module with itself.
        val baselineRepo = providers.gradleProperty("apiBaselineRepo")
            .getOrElse("https://repo1.maven.org/maven2")
        val groupPath = project.group.toString().replace('.', '/')
        val baselineUrl = "$baselineRepo/$groupPath/${project.name}/$apiBaseline/${project.name}-$apiBaseline.jar"
        val baselineJar = layout.buildDirectory.file("api-baseline/${project.name}-$apiBaseline.jar")

        val fetchApiBaseline = tasks.register("fetchApiBaseline") {
            group = "verification"
            description = "Fetches the $apiBaseline jar to compare the ABI against."
            val target = baselineJar
            inputs.property("url", baselineUrl)
            outputs.file(target)
            doLast {
                val file = target.get().asFile
                file.parentFile.mkdirs()
                java.net.URI(baselineUrl).toURL().openStream().use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }

        val apiCompatibility = tasks.register<me.champeau.gradle.japicmp.JapicmpTask>("apiCompatibility") {
            group = "verification"
            description = "Compares this module's ABI with $apiBaseline."
            dependsOn(fetchApiBaseline)
            oldClasspath.from(baselineJar)
            newClasspath.from(tasks.named<Jar>("jar"))
            onlyBinaryIncompatibleModified.set(true)
            failOnModification.set(true)
            ignoreMissingClasses.set(true)
            classExcludes.addAll("*AutoConfiguration", "*Controller")
            txtOutputFile.set(layout.buildDirectory.file("reports/japicmp/${project.name}.txt"))
        }
        tasks.named("check") { dependsOn(apiCompatibility) }
    }
}

publishing.repositories.maven {
    name = "staging"
    url = rootProject.layout.buildDirectory.dir("staging-deploy").get().asFile.toURI()
}

publishing.repositories.maven {
    name = "GitHubPackages"
    url = uri("https://maven.pkg.github.com/teams4j/teams4j")
    credentials {
        username = providers.gradleProperty("gpr.user")
            .orElse(providers.environmentVariable("GITHUB_ACTOR"))
            .getOrElse("teams4j")
        password = providers.gradleProperty("gpr.key")
            .orElse(providers.environmentVariable("GITHUB_TOKEN"))
            .getOrElse("")
    }
}

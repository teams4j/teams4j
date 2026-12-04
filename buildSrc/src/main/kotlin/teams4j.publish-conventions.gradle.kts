plugins {
    `maven-publish`
    signing
}

val repoUrl = "https://github.com/teams4j/teams4j"

// Register one publication, matching whichever of java-library or java-platform is applied.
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

// A CycloneDX SBOM of what the module brings at run time, published as <artifact>-<version>-cyclonedx.json.
// Everything that varies between two builds of one commit is off, so the file is reproducible.
plugins.withId("java-library") {
    apply(plugin = "org.cyclonedx.bom")
    val sbom = tasks.named<org.cyclonedx.gradle.CyclonedxDirectTask>("cyclonedxDirectBom") {
        includeConfigs = listOf("runtimeClasspath")
        includeBomSerialNumber = false
        includeBuildSystem = false
        // Stated, or the plugin reads the git remote, which is ssh on one clone and https on the next.
        externalReferences = listOf(
            org.cyclonedx.model.ExternalReference().apply {
                type = org.cyclonedx.model.ExternalReference.Type.VCS
                url = "$repoUrl.git"
            }
        )
        xmlOutput.unsetConvention()
        jsonOutput = layout.buildDirectory.file("reports/cyclonedx-direct/${project.name}-${project.version}-cyclonedx.json")
        // The plugin has no switch for the one field left that changes on every run.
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

// Central Portal requires name, description, url, licence, developer and scm. The description
// differs per module, so each module's build file sets pom.description itself.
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

// The release workflow builds unsigned and signs the staged files in a job of its own, so the build
// never holds the key. `signing.gnupg.keyName` (the local gpg agent) or SIGNING_KEY signs here instead.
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

// A release must not reach a repository unsigned because the key happened to be missing. The staging
// directory is not one: the release workflow signs what is in it.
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

// Binary-compatibility gate for the published Java modules.
//
// The Kotlin plugin's ABI validation (kotlin-conventions) covers the Kotlin modules by dumping
// their ABI to a committed file. It does nothing where the Kotlin plugin is absent, which is most
// of this library, so the Java modules are compared the way the Java ecosystem does it:
// against the previously released artifact.
//
// Not on the Kotlin modules: japicmp reads bytecode, where an `internal` declaration is public, so
// removing one failed the gate against 0.2.0 (2026-10-24). The Kotlin plugin is applied before this
// one in every module (kotlin-conventions comes first), so the check below sees it.
//
// Dormant until there is a release to compare against -- `-PapiBaseline=<last release>` locally,
// and in CI (`ci.yml`, the build job). Verified before it was committed by pointing it at the
// 0.1.0-SNAPSHOT in the local repository, so this is wiring that has run, not wiring that compiles.
val apiBaseline = providers.gradleProperty("apiBaseline").orNull

if (apiBaseline != null) {
    plugins.withId("java-library") {
        if (pluginManager.hasPlugin("org.jetbrains.kotlin.jvm")) return@withId
        // A module new or renamed since the baseline sets this in its gradle.properties.
        if (findProperty("teams4j.noApiBaseline") == "true") return@withId

        apply(plugin = "me.champeau.gradle.japicmp")

        // The baseline jar is fetched by URL, NOT declared as a dependency. Declared as one, its
        // coordinate names something this build itself produces, and Gradle substitutes the project
        // for it -- japicmp then compares the module with itself and every check passes, including
        // the ones that must not. Found by deleting a public method and watching the gate stay
        // green; neither useGlobalDependencySubstitutionRules nor an inverse substitution rule
        // stopped it. A URL is outside dependency resolution, so there is nothing to substitute.
        //
        // The repository is overridable so the gate itself can be tested against a file:// layout
        // before any release exists; TLS to Central is the integrity story, the same one every
        // dependency in this build already relies on.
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
            // Only breakage fails. A method added is a minor release, not a finding.
            onlyBinaryIncompatibleModified.set(true)
            failOnModification.set(true)
            // The old jar alone is fetched; its dependencies are irrelevant to what changed here.
            ignoreMissingClasses.set(true)
            // Auto-configuration @Bean methods and controller handlers are wiring Spring calls, not API.
            classExcludes.addAll("*AutoConfiguration", "*Controller")
            txtOutputFile.set(layout.buildDirectory.file("reports/japicmp/${project.name}.txt"))
        }
        tasks.named("check") { dependsOn(apiCompatibility) }
    }
}

// A release publishes to a directory, which JReleaser then uploads as one deployment, so Central
// sees every module arrive together or not at all. The directory is on the root project so
// every module stages into the same place.
publishing.repositories.maven {
    name = "staging"
    url = rootProject.layout.buildDirectory.dir("staging-deploy").get().asFile.toURI()
}

// GitHub Packages, a mirror of what goes to Central: the same signed artifacts, published directly
// after the Portal step (`publishAllPublicationsToGitHubPackagesRepository`). Reading from it needs
// a token too, so Central stays the address the docs give. Credentials are looked up only when a
// task publishes here; a build without them is unaffected.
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

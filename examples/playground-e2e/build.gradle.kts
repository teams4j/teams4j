val bootVersion = property("bootVersion") as String
val bootLine = bootVersion.substringBefore('.')

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:$bootVersion"))
    testImplementation(project(":bot-spring-boot"))
    testImplementation("io.github.teams4j:teams4j-bot-spring-boot$bootLine-starter")
    testImplementation("org.springframework.boot:spring-boot-starter-web")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    onlyIf("opt-in with -PplaygroundE2e") { project.hasProperty("playgroundE2e") }
    testLogging {
        showStandardStreams = true
        events("passed", "failed", "skipped")
    }
}

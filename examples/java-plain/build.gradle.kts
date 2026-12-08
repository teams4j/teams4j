plugins {
    application
}

dependencies {
    implementation("io.github.teams4j:teams4j-webhook")
    // `implementation`, not `runtimeOnly`: javac warns on Jackson annotations it cannot resolve.
    implementation("io.github.teams4j:teams4j-cards-jackson2")
}

application {
    mainClass.set("example.DeployNotification")
}

tasks.named<JavaExec>("run") {
    environment("TEAMS_WEBHOOK_URL", providers.environmentVariable("TEAMS_WEBHOOK_URL").getOrElse(""))
}

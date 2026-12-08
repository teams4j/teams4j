plugins {
    application
}

val bootVersion = property("bootVersion") as String
val bootLine = bootVersion.substringBefore('.')

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:$bootVersion"))
    implementation("io.github.teams4j:teams4j-webhook-spring-boot$bootLine-starter")
    implementation("org.springframework.boot:spring-boot-starter")
}

application {
    mainClass.set("example.boot.DeployNotificationApplication")
}

tasks.named<JavaExec>("run") {
    environment("TEAMS_WEBHOOK_URL", providers.environmentVariable("TEAMS_WEBHOOK_URL").getOrElse(""))
    environment(
        "TEAMS_WEBHOOK_ALLOW_PLAIN_HTTP",
        providers.environmentVariable("TEAMS_WEBHOOK_ALLOW_PLAIN_HTTP").getOrElse("false"))
}

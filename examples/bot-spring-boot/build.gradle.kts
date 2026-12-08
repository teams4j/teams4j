plugins {
    application
}

val bootVersion = property("bootVersion") as String
val bootLine = bootVersion.substringBefore('.')

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:$bootVersion"))
    implementation("io.github.teams4j:teams4j-bot-spring-boot$bootLine-starter")
    implementation("org.springframework.boot:spring-boot-starter-web")
}

application {
    mainClass.set("example.bot.EchoBotApplication")
}

tasks.named<JavaExec>("run") {
    for (name in listOf("TEAMS_BOT_APP_ID", "TEAMS_BOT_APP_SECRET", "TEAMS_BOT_TENANT_ID", "TEAMS_BOT_ALLOW_ANONYMOUS")) {
        environment(name, providers.environmentVariable(name).getOrElse(""))
    }
}

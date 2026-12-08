plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
}

dependencies {
    implementation(libs.spotless.gradle)
    implementation(libs.kotlin.gradle)
    implementation(libs.errorprone.gradle)
    implementation(libs.detekt.gradle)
    implementation(libs.dokka.gradle)
    implementation(libs.japicmp.gradle)
    implementation(libs.cyclonedx.gradle)
    // The Jackson every root plugin runs on: JReleaser's line or newer (Dokka alone pulls in 2.15).
    implementation(platform("com.fasterxml.jackson:jackson-bom:${libs.versions.jacksonBuild.get()}"))
}

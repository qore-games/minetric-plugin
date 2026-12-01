// The plugin itself, whatever the platform: the client of Minetric's API (its version in `protocol.v1`), the event
// queue and its spool, the config and its migrations, sessions and AFK time, welcome gifts, the commands. Platforms
// give it a `Platform` (core/platform) and forward their events.
plugins {
    id("minetric.java-conventions")
}

description = "Minetric plugin core: platform-neutral"

dependencies {
    api(project(":api"))
    implementation(libs.gson)
    implementation(libs.snakeyaml)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

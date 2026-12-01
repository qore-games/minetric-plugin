import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

// A platform module: its plugin jar (`Minetric-<Platform>-<version>.jar`), with the core, the API and their
// libraries inside, the libraries moved under com.minetric.lib so they never meet the server's own copies; its
// descriptor (plugin.yml, bungee.yml, velocity-plugin.json) carries the version.
plugins {
    id("minetric.java-conventions")
    id("com.gradleup.shadow")
}

val platformName = project.name.replaceFirstChar { it.uppercase() }

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filesMatching(listOf("plugin.yml", "bungee.yml", "velocity-plugin.json")) { expand(props) }
}

tasks.named<ShadowJar>("shadowJar") {
    archiveBaseName = "Minetric-$platformName"
    archiveClassifier = ""
    destinationDirectory = rootProject.layout.buildDirectory.dir("libs")
    relocate("com.google.gson", "com.minetric.lib.gson")
    relocate("org.yaml.snakeyaml", "com.minetric.lib.snakeyaml")
    exclude("META-INF/maven/**", "META-INF/versions/**/module-info.class", "module-info.class")
    mergeServiceFiles()
}

tasks.named("assemble") { dependsOn("shadowJar") }
// The plain jar is of no use to a server: only the shaded one is built
tasks.named<Jar>("jar") { archiveClassifier = "plain" }

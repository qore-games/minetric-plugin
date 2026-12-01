// Spigot, Paper, Purpur and Folia, 1.21 to 26.x, in one jar (docs/compatibility.md), Java 21 as they need:
//  - `main` (Spigot API 1.21): the plugin, and `compat/SpigotCompat` for what plain Spigot does its way (the login
//    event's host, the Bukkit scheduler);
//  - `paper` (Paper API 1.21): `PaperCompat`, picked at runtime on Paper and Folia: their chat event, the address a
//    player typed, the client's brand, and the region schedulers Folia requires.
// `compatCheck` compiles both again against later APIs, up to 26.3.
plugins {
    id("minetric.platform-conventions")
    id("minetric.compat")
}

val paper: SourceSet = sourceSets.create("paper")

minetric {
    release = 21
}

dependencies {
    implementation(project(":core"))
    compileOnly(libs.spigot.api)
    // PlaceholderAPI's %minetric_…% values (`papi/`), when the server has it
    "compatExtra"(libs.placeholderapi)
    "paperCompileOnly"(libs.paper.api)
    "paperCompileOnly"(sourceSets.main.get().output)
    "paperCompileOnly"(project(":core"))
}

tasks.shadowJar {
    from(paper.output)
}

compat {
    target("spigot-1.21.11") { dependency = "org.spigotmc:spigot-api:1.21.11-R0.1-SNAPSHOT"; release = 21 }
    target("spigot-26.3") { dependency = "org.spigotmc:spigot-api:26.3-R0.1-SNAPSHOT"; release = 25 }
    target("paper-1.21.11") { dependency = "io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT"; release = 21; sourceSet = "paper" }
    target("paper-26.3") { dependency = "io.papermc.paper:paper-api:26.3.build.272-stable"; release = 25; sourceSet = "paper" }
}

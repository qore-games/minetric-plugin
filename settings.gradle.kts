rootProject.name = "minetric-plugin"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    // Downloads the JDKs a module's toolchain asks for when the machine lacks them (CI, a contributor's laptop)
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/") { name = "spigot" }
        maven("https://repo.papermc.io/repository/maven-public/") { name = "papermc" }
        maven("https://repo.extendedclip.com/releases/") {
            name = "placeholderapi"
            content { includeGroup("me.clip") }
        }
    }
}

// The public API other plugins compile against, then the platform-neutral core, then one module per platform
include("api", "core")
include("platforms:bukkit", "platforms:bungee", "platforms:velocity")

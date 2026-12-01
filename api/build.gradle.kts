// What other plugins compile against (`compileOnly("com.minetric:minetric-api:<version>")`): interfaces and values
// only, Java 17, no dependency. Semantic versioning: a minor version only adds (docs/versioning.md).
plugins {
    id("minetric.java-conventions")
    `maven-publish`
}

description = "Minetric's API for other plugins: sales, milestones, markers, players' attribution and welcome gifts"

java { withJavadocJar() }

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "minetric-api"
            from(components["java"])
            pom {
                name = "Minetric API"
                description = project.description
                url = "https://github.com/qore-games/minetric-plugin"
                licenses { license { name = "MIT"; url = "https://opensource.org/licenses/MIT" } }
            }
        }
    }
}

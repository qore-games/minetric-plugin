// BungeeCord and Waterfall (Java 17, BungeeCord API 1.21-R0.4): joins with the address players typed, sessions on the
// backends that don't run Minetric, /minetric. `compatCheck` compiles it against the newer API too.
plugins {
    id("minetric.platform-conventions")
    id("minetric.compat")
}

dependencies {
    implementation(project(":core"))
    compileOnly(libs.bungeecord.api)
}

compat {
    target("bungeecord-26.1") { dependency = "net.md-5:bungeecord-api:26.1-R0.1-SNAPSHOT"; release = 21 }
    target("waterfall-1.21") { dependency = "io.github.waterfallmc:waterfall-api:1.21-R0.4-SNAPSHOT"; release = 21 }
}

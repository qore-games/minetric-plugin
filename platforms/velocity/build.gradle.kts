// Velocity 3.x and 4.x (Java 17, Velocity API 3.4.0): the methods Minetric calls are the same in both lines, so one
// jar runs on both; `compatCheck` compiles it against 4.3.1 to keep it so.
plugins {
    id("minetric.platform-conventions")
    id("minetric.compat")
}

dependencies {
    implementation(project(":core"))
    compileOnly(libs.velocity.api)
}

compat {
    target("velocity-4.3.1") { dependency = "com.velocitypowered:velocity-api:4.3.1"; release = 25 }
}

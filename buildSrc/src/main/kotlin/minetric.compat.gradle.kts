// The compatibility matrix (MinetricExtensions.kt `CompatExtension`, docs/compatibility.md): `compatCheck` compiles
// the module's code again against every listed server API version; `check` runs it.
plugins {
    id("minetric.java-conventions")
}

val compat = extensions.create<CompatExtension>("compat")
// Plugins the module hooks into when the server has them (PlaceholderAPI): compiled against by every target too
val compatExtra = configurations.create("compatExtra") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
configurations.named("compileOnly") { extendsFrom(compatExtra) }
val javaToolchains = extensions.getByType<JavaToolchainService>()
val sourceSets = extensions.getByType<SourceSetContainer>()
val compatCheck = tasks.register("compatCheck") {
    description = "Compiles this module against every server API version it supports"
    group = "verification"
}
tasks.named("check") { dependsOn(compatCheck) }

compat.targets.all {
    val target = this
    val taskName = "compat" + target.name.split('-', '.', '_').joinToString("") { it.replaceFirstChar(Char::uppercase) }
    val api = configurations.create("${taskName}Api") {
        isCanBeConsumed = false
        isTransitive = true
    }
    dependencies.addProvider(api.name, target.dependency)
    val task = tasks.register<JavaCompile>(taskName) {
        description = "Compiles against ${target.name}"
        group = "verification"
        val set = sourceSets.getByName(target.sourceSet.getOrElse("main"))
        source = set.java
        // The code's own dependencies (core, API, libraries; a version adapter also sees the module's main classes),
        // then the API version checked, in place of the one the module is built against
        classpath = files(api, compatExtra, configurations.getByName("runtimeClasspath"), sourceSets.getByName("main").output.takeIf { set.name != "main" } ?: files())
        options.encoding = "UTF-8"
        options.release = target.release
        options.compilerArgs.addAll(listOf("-Xlint:-options", "-Xlint:-classfile", "-proc:none"))
        javaCompiler = javaToolchains.compilerFor { languageVersion = JavaLanguageVersion.of(maxOf(21, target.release.get())) }
        destinationDirectory = layout.buildDirectory.dir("compat/${target.name}")
    }
    compatCheck.configure { dependsOn(task) }
}

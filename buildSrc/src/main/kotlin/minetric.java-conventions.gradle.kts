// Every module: Java compiled by JDK 21 for the release the module targets (17 unless said), UTF-8, warnings on,
// JUnit 5; a module targeting an older Java than 21 also runs its tests on that Java, so nothing newer slips in
// through a library.
plugins {
    `java-library`
}

val minetric = extensions.create<MinetricJavaExtension>("minetric")
minetric.release.convention(17)

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = minetric.release
    // `-Xlint:-classfile`: server APIs refer to annotation libraries they leave out
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Xlint:-serial", "-Xlint:-classfile"))
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

val javaToolchains = extensions.getByType<JavaToolchainService>()
val release = minetric.release
val testOnRelease = tasks.register<Test>("testOnRelease") {
    description = "Runs the tests on the Java the module targets, when older than 21 (the core and the proxies: 17)"
    group = "verification"
    val test = tasks.test.get()
    testClassesDirs = test.testClassesDirs
    classpath = test.classpath
    javaLauncher = javaToolchains.launcherFor { languageVersion = release.map { JavaLanguageVersion.of(it) } }
    // A local copy: the closure must not hold the script itself (configuration cache)
    val older = release.map { it < 21 }
    onlyIf { older.get() }
}
tasks.named("check") { dependsOn(testOnRelease) }

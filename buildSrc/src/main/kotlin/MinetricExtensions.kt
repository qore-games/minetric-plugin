import org.gradle.api.Action
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.provider.Property

/** The Java a module's bytecode targets (`minetric { release = 21 }`): 17 unless said, Velocity's own floor */
abstract class MinetricJavaExtension {
    abstract val release: Property<Int>
}

/**
 * The compatibility matrix (docs/compatibility.md): a module's sources compiled again against other versions of its
 * server API, each with the Java that version needs. A method the code calls that a supported version lacks, or that
 * a newer one removed, fails `compatCheck`. A target names its API dependency and, when the code is not in `main`,
 * the source set (a version adapter's).
 */
abstract class CompatTarget(val name: String) {
    abstract val dependency: Property<String>
    abstract val release: Property<Int>
    abstract val sourceSet: Property<String>
}

abstract class CompatExtension {
    abstract val targets: NamedDomainObjectContainer<CompatTarget>

    fun target(name: String, configure: Action<CompatTarget>) {
        targets.register(name, configure)
    }
}

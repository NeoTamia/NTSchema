import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Fails when the Kotlin runtime would reach the consumers of a module that declares it `compileOnly`.
 *
 * `<prefix>-kotlin-provided` promises that the environment provides the Kotlin runtime. That promise
 * is a declaration, not a guarantee: `compileOnly` is easy to lose to an `implementation(...)` added
 * later, `compileOnlyApi` reaches the POM and the module metadata without ever appearing on
 * `runtimeClasspath`, and a dependency of the module can drag the stdlib in transitively.
 *
 * The readers live in [KotlinRuntimeLeaks]: `apiElements` and `runtimeElements` catch a wrong
 * declaration, the generated POM and module metadata catch whatever the publication emits, and the
 * resolved `runtimeClasspath` catches what the module's own declarations never mention.
 *
 * Everything is read from task inputs, so the task never touches the project at execution time and
 * stays configuration-cache compatible.
 */
abstract class CheckNoKotlinRuntimeTask : DefaultTask() {
    /** Coordinates of the checked module, e.g. `re.neotamia.schema.core:NTSchema-core`. */
    @get:Input
    abstract val moduleCoordinates: Property<String>

    /** Id of the convention applied by this module, e.g. `ntschema-kotlin-provided`. */
    @get:Input
    abstract val providedPluginId: Property<String>

    /** Id of the convention that does ship the runtime, e.g. `ntschema-kotlin`. */
    @get:Input
    abstract val runtimePluginId: Property<String>

    /** `org.jetbrains.kotlin` declarations of `apiElements`, BOMs already filtered out. */
    @get:Input
    abstract val apiElementsDependencies: ListProperty<String>

    /** `org.jetbrains.kotlin` declarations of `runtimeElements`, BOMs already filtered out. */
    @get:Input
    abstract val runtimeElementsDependencies: ListProperty<String>

    /** Dependency paths of `runtimeClasspath` that end on the Kotlin stdlib. */
    @get:Input
    abstract val runtimeClasspathLeaks: ListProperty<String>

    /** POM and module metadata of the module, only present when it applies a publication plugin. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val metadataFiles: ConfigurableFileCollection

    init {
        group = "verification"
        description = "Fails when the Kotlin runtime would be published by this module."
    }

    @TaskAction
    fun check() {
        val leaks =
            buildList {
                apiElementsDependencies
                    .get()
                    .sorted()
                    .forEach { add("apiElements -> $it (compile scope in the POM)") }
                runtimeElementsDependencies.get().sorted().forEach { add("runtimeElements -> $it") }
                runtimeClasspathLeaks.get().sorted().forEach { add("runtimeClasspath -> $it") }
                metadataFiles.files.sortedBy { it.name }.forEach { file ->
                    when {
                        file.name == "module.json" || file.name.endsWith(".module") -> {
                            addAll(KotlinRuntimeLeaks.moduleMetadataLeaks(file))
                        }

                        file.name.endsWith(".pom") || file.name.endsWith(".xml") -> {
                            addAll(KotlinRuntimeLeaks.pomLeaks(file))
                        }
                    }
                }
            }.distinct()

        if (leaks.isEmpty()) return

        throw GradleException(
            buildString {
                appendLine("${moduleCoordinates.get()} would expose the Kotlin runtime to its consumers:")
                leaks.forEach { appendLine("  - $it") }
                appendLine()
                appendLine("This module applies `${providedPluginId.get()}`, so the Kotlin runtime is `compileOnly`:")
                appendLine("the environment is supposed to provide it. Keep it out of `api`, `compileOnlyApi`,")
                appendLine("`implementation` and `runtimeOnly`; a `testImplementation` is fine.")
                appendLine()
                appendLine("Excluding a dependency that brings the stdlib in transitively is not always enough: a BOM")
                appendLine("(`kotlin-bom`, `platform(kotlin(\"bom\"))`) reintroduces the very module that was excluded.")
                appendLine("Declare that dependency `compileOnly` when this module only needs it at compile time, or")
                appendLine("apply `${runtimePluginId.get()}` when this module is meant to ship the runtime.")
            }
        )
    }
}

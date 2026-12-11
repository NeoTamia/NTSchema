import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.register

/**
 * Fails when the main source set of a module contains Kotlin sources.
 *
 * Backs the "no Kotlin here" contracts: a `-java` module (where `compileJava` would silently
 * ignore a `.kt` file) and a `-kotlin-tests` module (where production Kotlin would need a stdlib
 * that the convention deliberately keeps off the main classpath).
 *
 * The sources are declared as task inputs, so Gradle tracks them like any other input: adding or
 * removing a `.kt` file re-runs the task, even when the configuration cache is reused. Reading the
 * file system while Gradle configures the project - as an autodetection would - is not tracked by
 * the configuration cache and breaks as soon as a cached configuration is replayed.
 */
abstract class NoKotlinInMainTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val kotlinMainSources: ConfigurableFileCollection

    @get:Internal
    abstract val baseDir: DirectoryProperty

    init {
        group = "verification"
        description = "Fails when the main source set contains Kotlin sources."
    }

    @TaskAction
    fun verify() {
        val root = baseDir.get().asFile.toPath()
        val offending = kotlinMainSources.files.map { root.relativize(it.toPath()).toString() }.sorted()
        if (offending.isNotEmpty()) {
            throw GradleException(
                buildString {
                    appendLine(
                        "Module '${path.substringBeforeLast(':')}' must not contain Kotlin in its main source set, " +
                            "but found:"
                    )
                    offending.forEach { appendLine("  - $it") }
                    appendLine(
                        "Move this code into a module using the '-kotlin' convention. A module with Kotlin in " +
                            "'main' needs the Kotlin stdlib on its compile and runtime classpath, which this " +
                            "convention deliberately does not provide."
                    )
                }
            )
        }
    }
}

/**
 * Registers the [NoKotlinInMainTask] above and wires it into `check`.
 *
 * Registered from the conventions rather than from every module so that the rule is part of the
 * contract instead of something each project has to remember.
 */
fun Project.registerNoKotlinInMainCheck() {
    val checkNoKotlinInMain = tasks.register<NoKotlinInMainTask>("checkNoKotlinInMain") {
        baseDir.set(layout.projectDirectory)
        kotlinMainSources.from(
            layout.projectDirectory
                .dir("src/main")
                .asFileTree
                .matching { include("**/*.kt", "**/*.kts") }
        )
    }

    tasks.named("check") {
        dependsOn(checkNoKotlinInMain)
    }
}

import org.gradle.api.artifacts.ModuleDependency
import org.gradle.api.artifacts.component.ComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.attributes.Category
import org.gradle.api.publish.maven.tasks.AbstractPublishToMaven
import org.gradle.api.publish.maven.tasks.GenerateMavenPom
import org.gradle.api.publish.tasks.GenerateModuleMetadata

plugins {
    // Same order as `ntschema-kotlin`: the Kotlin plugin has to be applied before the Java
    // convention, otherwise `withSourcesJar()` runs before the Kotlin source sets exist and the
    // sources JAR gets `main/`-prefixed paths without resources.
    kotlin("jvm")
    id("ntschema-java")
}

// Kotlin for a module whose consumers provide the stdlib themselves: the extensions of a Java
// library, or a Kotlin library for a loader that already ships Kotlin (Fabric, NeoForge, ...).
//
// `compileOnly` keeps the stdlib out of `apiElements` and `runtimeElements`, so it never reaches the
// POM nor the module metadata and the consumer resolves its own version. That is the whole point of
// the convention, and also its risk: a stray `implementation(kotlin("stdlib"))`, a dependency built
// against Kotlin, or a `kotlin-reflect` would publish the runtime again. `checkNoKotlinRuntime` below
// verifies the declarations, the generated metadata and the resolved graph. Do not use this
// convention for an application or a standalone library, where nothing provides the stdlib:
// consumers then fail with `NoClassDefFoundError: kotlin/jvm/internal/Intrinsics`. Apply
// `ntschema-kotlin` instead.
dependencies {
    compileOnly(kotlin("stdlib"))

    // The tests do run the extensions, so the stdlib is a real test dependency.
    testImplementation(kotlin("stdlib"))
    testImplementation(kotlin("test"))
}

private val kotlinStdlibPrefix = "kotlin-stdlib"

// Reads the declarations of the two publication configurations: what they expose is what ends up in
// the POM and the module metadata. The whole `org.jetbrains.kotlin` group counts, not only the
// stdlib: a `kotlin-reflect` added later pulls the runtime in exactly the same way. A BOM is skipped,
// it only aligns versions and carries no runtime. The version may be absent (the Kotlin plugin aligns
// it), hence the conditional suffix.
fun kotlinDeclarations(configuration: String): List<String> =
    configurations
        .getByName(configuration)
        .allDependencies
        .filter { dependency ->
            val category = (dependency as? ModuleDependency)
                ?.attributes
                ?.getAttribute(Category.CATEGORY_ATTRIBUTE)
                ?.name
            KotlinRuntimeLeaks.isRuntimeArtifact(dependency.group, dependency.name, category)
        }.map { "${it.group}:${it.name}" + (it.version?.let { version -> ":$version" } ?: "") }

// The resolved graph is the only place a transitive leak appears: a project that applies
// `ntschema-kotlin`, or a library built against Kotlin, brings the stdlib in without any change to
// this module's own declarations. The paths are computed from the provider and passed as plain
// strings, so resolution stays lazy and the task stays configuration-cache compatible.
fun describe(component: ComponentIdentifier): String =
    when (component) {
        is ProjectComponentIdentifier -> "project ${component.projectPath}"
        is ModuleComponentIdentifier -> "${component.group}:${component.module}:${component.version}"
        else -> component.displayName
    }

fun kotlinRuntimePaths(root: ResolvedComponentResult): List<String> {
    val leaks = linkedSetOf<String>()
    val visited = mutableSetOf<ComponentIdentifier>().apply { add(root.id) }

    fun walk(component: ResolvedComponentResult, path: List<String>) {
        component.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { dependency ->
            val selected = dependency.selected
            val id = selected.id
            val next = path + describe(id)
            if (id is ModuleComponentIdentifier && id.group == KotlinRuntimeLeaks.KOTLIN_GROUP && id.module.startsWith(kotlinStdlibPrefix)) {
                leaks += next.joinToString(" -> ")
            } else if (visited.add(id)) {
                walk(selected, next)
            }
        }
    }

    walk(root, listOf(describe(root.id)))
    return leaks.toList()
}

val stdlibPathsOnRuntimeClasspath =
    configurations
        .named("runtimeClasspath")
        .flatMap { it.incoming.resolutionResult.rootComponent }
        .map { root -> kotlinRuntimePaths(root) }

val checkNoKotlinRuntime = tasks.register<CheckNoKotlinRuntimeTask>("checkNoKotlinRuntime") {
    providedPluginId.set("ntschema-kotlin-provided")
    runtimePluginId.set("ntschema-kotlin")
    runtimeClasspathLeaks.set(stdlibPathsOnRuntimeClasspath)

    // The POM and the module metadata are inputs, so they are generated before this task runs
    // whenever the module applies `ntschema-publish`. Reading them keeps the check honest: it sees
    // what the publication really emits. A task collection is a live file collection, so a
    // publication declared after this plugin is still picked up.
    metadataFiles.from(
        tasks.withType<GenerateMavenPom>(),
        tasks.withType<GenerateModuleMetadata>()
    )
}

// Two layers of publication gating, and both are needed.
//
// The first one protects this module whatever the rest of the build does: a module that applies
// `maven-publish` by hand, without `<prefix>-publish`, still gets its own check before publishing.
tasks.withType<AbstractPublishToMaven>().configureEach {
    dependsOn(checkNoKotlinRuntime)
}

// The second one is build-wide and lives in `<prefix>-publish`: it makes every publication wait for
// the aggregator of the root build script, so a leaking module blocks the others too. It is not
// enough on its own, and this task is not either: a build publishes when the two agree.
tasks.named("check") {
    dependsOn(checkNoKotlinRuntime)
}

project.afterEvaluate {
    checkNoKotlinRuntime.configure {
        moduleCoordinates.set(
            "${project.group}:${mavenArtifactId(TEMPLATE_NAME, project.path, project.name)}"
        )
        apiElementsDependencies.set(kotlinDeclarations("apiElements"))
        runtimeElementsDependencies.set(kotlinDeclarations("runtimeElements"))
    }
}

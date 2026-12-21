import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

plugins {
    // Plain Java library: the core must run everywhere without a single dependency at run time
    // (constitution I, FR-030), so it applies neither a Kotlin nor a Shadow convention.
    id("ntschema-java")
    id("ntschema-publish")
    alias(libs.plugins.openRewrite)
}

// Uniform group of the plan: the convention derives `re.neotamia.schema.core` from the project path.
group = "re.neotamia.schema"

extra["localJarRepo"] = true

dependencies {
    // Test only: the reference validator of SC-002 and the JSON reader of the fixtures never reach the
    // runtime classpath. The JUnit BOM takes precedence over the one of the convention through version
    // resolution.
    testImplementation(platform(libs.junitBom))
    testImplementation(libs.junitJupiter)
    testRuntimeOnly(libs.junitPlatformLauncher)
    testImplementation(libs.networkntJsonSchemaValidator)
    testImplementation(libs.jacksonDatabind)

    // The recipes that modernise the sources; test only as well, they never reach the runtime
    // classpath.
    rewrite(libs.openRewriteMigrateJavaRecipe)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.javadoc {
    (options as StandardJavadocDocletOptions).apply {
        addBooleanOption("Xdoclint:all", true)
        addBooleanOption("Werror", true)
        // `internal` is not an API: it is documented as such and stays out of the published Javadoc.
        exclude("re/neotamia/schema/internal/**")
    }
}

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "re.neotamia.schema")
    }
}

// Gap E2: `targetExclude(...)` replaces the value of the convention (Spotless 8.x), so the tests come
// back into the formatting.
spotless {
    java {
        targetExclude()
    }
}

// The modernisation no formatter and no inspection can decide alone: `rewriteDryRun` writes what
// `UpgradeToJava21` would rewrite — a cast replaced by a pattern variable, `get(0)` by `getFirst()`,
// an `instanceof` chain by a `switch` — and `check` fails while that patch is not applied.
// `rewriteRun` applies it, before `spotlessApply` for the layout. `CommonStaticAnalysis` stays out on
// purpose: its `NeedBraces` puts a brace around every one-line `if` the formatter keeps on one line.
rewrite {
    activeRecipe("org.openrewrite.java.migrate.UpgradeToJava21")
    failOnDryRunResults = true
}

tasks.named("check") {
    dependsOn(tasks.named("rewriteDryRun"))
}

// The OpenRewrite task reads the project while it runs, which the configuration cache cannot replay.
tasks.named("rewriteDryRun") {
    notCompatibleWithConfigurationCache("The OpenRewrite plugin reads the project at execution time")
}

// The goldens are compared byte for byte; regenerating one with `-Dntschema.golden.update=true` must
// still fail, so the property only reaches the tests when the caller provides it.
val goldenUpdate = providers.systemProperty("ntschema.golden.update")
tasks.withType<Test>().configureEach {
    if (goldenUpdate.isPresent) {
        systemProperty("ntschema.golden.update", goldenUpdate.get())
    }
}

/**
 * Every external module of the resolved runtime graph, sorted and rendered as `group:module:version`.
 *
 * The project itself is not a dependency of its own runtime classpath, and the test dependencies of
 * the build never appear there: anything found here would be shipped to the consumers of the library.
 */
fun externalRuntimeComponents(root: ResolvedComponentResult): List<String> {
    val found = sortedSetOf<String>()
    val visited = mutableSetOf<ResolvedComponentResult>()
    val pending = ArrayDeque<ResolvedComponentResult>()
    pending.add(root)
    while (pending.isNotEmpty()) {
        val component = pending.removeFirst()
        if (!visited.add(component)) continue
        component.dependencies.forEach { dependency ->
            if (dependency is ResolvedDependencyResult) {
                val selected = dependency.selected
                val id = selected.id
                if (id is ModuleComponentIdentifier) {
                    found.add("${id.group}:${id.module}:${id.version}")
                }
                pending.add(selected)
            }
        }
    }
    return found.toList()
}

// Constitution I, FR-030, SC-004: a library without any dependency at run time. Two proofs: the
// resolved graph, and the POM that reaches a consumer, because a `compile`-scoped dependency would
// pull a library on its own even with an empty graph here.
val runtimeDependencies: Provider<List<String>> = configurations.runtimeClasspath.flatMap { configuration ->
    configuration.incoming.resolutionResult.rootComponent
        .map(::externalRuntimeComponents)
}
val runtimePom = layout.buildDirectory.file("publications/maven/pom-default.xml")

val verifyNoRuntimeDependencies = tasks.register("verifyNoRuntimeDependencies") {
    group = "verification"
    description = "Fails when the core would require a library at run time (constitution I)."
    val dependencies = runtimeDependencies
    val pom = runtimePom
    inputs.property("runtimeDependencies", dependencies)
    inputs.file(pom)
    dependsOn("generatePomFileForMavenPublication")
    doLast {
        val found = dependencies.get()
        val pomText = pom.get().asFile.readText()
        val declared = pomText.contains("<dependencies>")
        if (found.isEmpty() && !declared) return@doLast
        val message = buildString {
            append("The core must not require any library at run time (constitution I, FR-030).")
            if (found.isNotEmpty()) {
                append("\nResolved runtime dependencies:")
                found.forEach { append("\n  - ").append(it) }
            }
            if (declared) {
                append("\nThe generated POM declares a <dependencies> block: ").append(pom.get().asFile)
            }
        }
        throw GradleException(message)
    }
}

tasks.named("check") {
    dependsOn(verifyNoRuntimeDependencies)
}

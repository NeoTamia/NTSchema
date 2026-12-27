import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension

plugins {
    // Plain Java library: the core must run everywhere without a single dependency at run time
    // (constitution I, FR-030), so it applies neither a Kotlin nor a Shadow convention.
    id("ntschema-java")
    id("ntschema-publish")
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
    // Test only: the ECMA-262 engine that the pattern oracle and the regular expression factory of the
    // reference validator run (research.md R21). It never reaches the runtime classpath.
    testImplementation(libs.graalSdk)
    testImplementation(libs.graalJsLanguage)
    testImplementation(libs.graalTruffleRuntime)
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

// The goldens are compared byte for byte, and regenerating one with `-Dntschema.golden.update=true` rewrites
// the reference and fails the test anyway: the flag only reaches the tests when the caller gives it.
val goldenUpdate = providers.systemProperty("ntschema.golden.update")
tasks.withType<Test>().configureEach {
    if (goldenUpdate.isPresent) {
        systemProperty("ntschema.golden.update", goldenUpdate.get())
    }
    // The ECMA-262 oracle runs on the JDK toolchain, without JVMCI: the engine stays an interpreter, and the
    // warning that announces it would drown the output of the pattern tests (research.md R21).
    systemProperty("polyglot.engine.WarnInterpreterOnly", "false")
}

// The tests tagged `performance` measure a time (SC-006, and the duplicate search over 200,000 items of
// `ValidatorContainersTest`), and the agent of the test task would measure the instrumentation instead:
// they live in their own task, which `test` skips and which runs without JaCoCo. The `test` workflow of
// CI runs `test` only; the `build` workflow runs `build -x test`, whose `check` runs `performanceTest`.
tasks.test {
    useJUnitPlatform {
        excludeTags("performance")
    }
    // `ReadmeExampleTest` compares the snippets of the README with the code it runs, by the paths this
    // script hands it: both files are inputs, so editing the README or the layout of the test reruns it
    // even though the build cache is enabled.
    val readme = layout.projectDirectory.file("../../README.md")
    val readmeTest = layout.projectDirectory.file("src/test/java/re/neotamia/schema/ReadmeExampleTest.java")
    inputs
        .file(readme)
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("readme")
    inputs
        .file(readmeTest)
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("readmeTest")
    systemProperty("ntschema.readme", readme.asFile.absolutePath)
    systemProperty("ntschema.readmeTest", readmeTest.asFile.absolutePath)
}

val performanceTest = tasks.register<Test>("performanceTest") {
    group = "verification"
    description =
        "Runs the tests tagged performance outside JaCoCo: SC-006 (10,000 values validated in less " +
        "than 100 ms) and the duplicate search over 200,000 items."
    testClassesDirs = tasks.test.get().testClassesDirs
    classpath = tasks.test.get().classpath
    useJUnitPlatform {
        includeTags("performance")
    }
    // One JVM per test class: each data set of SC-006 has its own class, so the first call it times and
    // prints is the first validation of a fresh JVM, whichever class runs first.
    forkEvery = 1
    // The timings are printed by the tests: the console shows them, not only the XML report.
    testLogging {
        showStandardStreams = true
    }
    extensions.configure<JacocoTaskExtension> {
        isEnabled = false
    }
    // The convention finalizes every `Test` task with `jacocoTestReport`, which depends on `test`:
    // without this, the measurement would run the whole suite under JaCoCo as well. The convention is
    // synchronized from the template, so the finalizer is cleared here, for this task only.
    setFinalizedBy(emptyList<Any>())
    // A timing is only worth the run that measured it: with the build cache enabled, an up-to-date or
    // cached result would report SC-006 green without timing anything. The task keeps no state, so every
    // invocation runs the tests again.
    doNotTrackState("SC-006 measures a time: every run must time the validation again")
}

// `check`, hence `build`, runs the timed tests too: they are the only run of the `performance` tag.
tasks.named("check") {
    dependsOn(performanceTest)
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

plugins {
    // Gives this project the `check` and `build` lifecycle tasks. It applies nothing else.
    base
}

// Two build-wide rules live here, because no single module can enforce them.
//
// 1. Every module that applies `ntschema-kotlin-provided` registers a `checkNoKotlinRuntime` task.
//    This aggregator collects them, so that one publication waits for all of them: a module must not
//    publish while another one still leaks the Kotlin runtime.

// `<prefix>-publish` makes every publish task depend on this aggregator, which depends on the check
// of every module: the task collection is live, so a module configured later is still picked up.
// The aggregator carries neither `group` nor `description` on purpose: `CheckNoKotlinRuntimeTask`
// already declares them, and this task exists only as a dependency target.
tasks.register("checkNoKotlinRuntime") {
    dependsOn(subprojects.map { it.tasks.withType(CheckNoKotlinRuntimeTask::class.java) })
}

// 2. Gradle only *assembles* `buildSrc`, it never checks it, so the tests of the build logic ran
//    nowhere: `./gradlew build` was green with a broken reader. `check` now runs them in a nested
//    build, which is the only way to reach another build from a build script.
val buildSrcTest = tasks.register<GradleBuild>("buildSrcTest") {
    dir = file("buildSrc")
    buildName = "buildSrc-test"
    tasks = listOf("test")
    group = "verification"
    description = "Runs the tests of the build logic in buildSrc."
}

tasks.named("check") {
    dependsOn(buildSrcTest)
}

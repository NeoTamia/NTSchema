plugins {
    // Gives this project the `check` and `build` lifecycle tasks. It applies nothing else.
    base
}

<<<<<<< dest
// Three build-wide concerns live here, because no single module can own them.
=======
// Three build-wide rules live here, because no single module can enforce them.
>>>>>>> template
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

// 2. Gradle only *assembles* `buildSrc`, it never checks it, so the build logic was formatted by
//    nothing: `./gradlew build` ran green over a misformatted convention. `check` now runs the
//    `check` of `buildSrc` in a nested build, which is the only way to reach another build from a
//    build script: its `spotlessCheck` and its `validatePlugins`, so misformatted build logic or a
//    badly declared convention fails the build like a module.
val buildSrcCheck = tasks.register<GradleBuild>("buildSrcCheck") {
    dir = file("buildSrc")
    buildName = "buildSrc-check"
    tasks = listOf("check")
    group = "verification"
    description = "Runs the check of the build logic in buildSrc."
}

tasks.named("check") {
    dependsOn(buildSrcCheck)
}

// The same nested build fixes what that check refuses: `./gradlew spotlessApply` runs the task of that
// name in every project, and this one is the root project's, so one command formats the build logic
// along with the modules.
tasks.register<GradleBuild>("spotlessApply") {
    dir = file("buildSrc")
    buildName = "buildSrc-format"
    tasks = listOf("spotlessApply")
    group = "verification"
    description = "Formats the build logic in buildSrc with its Spotless rules."
}

// 3. The `pre-push` hook of `.githooks` runs `check`, but `core.hooksPath` is a setting of the clone,
//    and writing it is the contributor's call: `./gradlew installGitHooks` does it once, explicitly,
//    and nothing else ever does. The task refuses a work tree whose root is not this build (a vendored
//    copy, an `includeBuild`) and fails, keeping another hooks path, unless `-Pforce` is given.
tasks.register<InstallGitHooksTask>("installGitHooks") {
    projectDirectory = layout.projectDirectory
    force = providers.gradleProperty("force").map { it != "false" }.orElse(false)
}

// 3. The `pre-push` hook of `.githooks` runs `check`, but `core.hooksPath` is a setting of the clone,
//    and writing it is the contributor's call: `./gradlew installGitHooks` does it once, explicitly,
//    and nothing else ever does. The task refuses a work tree whose root is not this build (a vendored
//    copy, an `includeBuild`) and fails, keeping another hooks path, unless `-Pforce` is given.
tasks.register<InstallGitHooksTask>("installGitHooks") {
    projectDirectory = layout.projectDirectory
    force = providers.gradleProperty("force").map { it != "false" }.orElse(false)
}

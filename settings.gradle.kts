// The settings file is the entry point of every Gradle build.
// Its primary purpose is to define the subprojects.
// It is also used for some aspects of project-wide configuration, like managing plugins, dependencies, etc.
// https://docs.gradle.org/current/userguide/settings_file_basics.html

dependencyResolutionManagement {
    // Use Maven Central as the default repository (where Gradle will download dependencies) in all subprojects.
    @Suppress("UnstableApiUsage")
    repositories {
        mavenCentral()
    }
}

plugins {
    // Use the Foojay Toolchains plugin to automatically download JDKs required by subprojects.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
rootProject.name = "NTSchema"

// A module is a directory of `modules/` that carries a build script. Anything else there is not a
// project: `modules/build` is where Gradle writes the output of this aggregator, and a plain
// `modules/src` would otherwise become an empty project with a `projects.modules.src` accessor.
file("modules").listFiles().orEmpty()
    .filter { it.isDirectory && it.resolve("build.gradle.kts").isFile }
    .forEach { module ->
        println("Include modules:${module.name}")
        include(":modules:${module.name}")
    }

// `core.hooksPath` is a setting of the clone, not of the repository, so the hook that refuses a push
// the build would refuse only guarded the clones where someone had run `git config` by hand. Doing it
// here means `git clone` plus one Gradle invocation is enough: this script runs before any task, so
// the hooks are in place for the first `check` of a fresh clone too.
//
// Read, then write only on a difference: a write locks `.git/config`, and the editor syncs the project
// often enough that rewriting an unchanged value would race a parallel build for nothing. Whatever an
// absent or unhappy git answers, the build carries on.
//
// `providers.exec` and not `ProcessBuilder`: the configuration cache traces the processes of a build
// script, and a raw one makes it refuse the entry. The value is relative on purpose: every worktree
// then runs the hook of its own branch instead of the one of the clone it borrows.
if (rootDir.resolve(".githooks").isDirectory) {
    fun git(vararg arguments: String): String? = runCatching {
        providers.exec {
            commandLine("git", *arguments)
            workingDir = rootDir
            isIgnoreExitValue = true
        }.standardOutput.asText.get().trim()
    }.getOrNull()

    if (git("config", "--local", "--get", "core.hooksPath") != ".githooks") {
        git("config", "--local", "core.hooksPath", ".githooks")
    }
}

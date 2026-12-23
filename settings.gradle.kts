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
file("modules")
    .listFiles()
    .orEmpty()
    .filter { it.isDirectory && it.resolve("build.gradle.kts").isFile }
    .forEach { module ->
        println("Include modules:${module.name}")
        include(":modules:${module.name}")
    }

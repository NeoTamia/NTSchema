// Shared coordinate helpers. This file is byte-for-byte identical in every NeoTamia template; the
// template-specific values live in `TemplateCoordinates.kt` next to it.

/**
 * Base name of the archives of the project at [projectPath].
 *
 * `:modules:core` maps to `<template>-core`, and a module that only aggregates others (`:modules`)
 * to `<template>-<name>`, so that it cannot collide with the root project of the template.
 */
fun moduleBaseName(templateName: String, projectPath: String, projectName: String): String {
    val moduleName = projectPath.removePrefix(":modules").replace(":", "-")
    return when {
        moduleName == "-" -> templateName
        moduleName.isEmpty() -> "$templateName-$projectName"
        else -> "$templateName$moduleName"
    }
}

/**
 * Maven artifactId of the project at [projectPath].
 *
 * Derived from [moduleBaseName] rather than from `base.archivesName` on purpose. A publication has
 * to be created as soon as the `java` plugin exists, but the Java convention sets the archive name
 * in its own body, which runs *after* that callback when the publish plugin is listed first in the
 * `plugins {}` block. Reading the archive name there silently produced `core` instead of
 * `<template>-core`, so the coordinates are derived from the project path instead.
 */
fun mavenArtifactId(templateName: String, projectPath: String, projectName: String): String =
    moduleBaseName(templateName, projectPath, projectName)
        .replace(Regex("(?<=[a-z])(?=[A-Z])"), "-")
        .lowercase()

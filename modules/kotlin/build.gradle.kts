import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode

plugins {
    // Production Kotlin, and the module ships its runtime: the stdlib is declared below as `api`, so
    // it reaches the POM in `compile` scope (kotlin-dsl contract).
    id("ntschema-kotlin")
    id("ntschema-publish")
}

extra["localJarRepo"] = true

dependencies {
    api(projects.modules.core)
    api(kotlin("stdlib"))

    testImplementation(platform(libs.junitBom))
}

kotlin {
    // Every public symbol carries an explicit visibility and an explicit return type, and the KDoc is
    // part of the review: the API of this module is a documented surface, not an internal one.
    explicitApi()

    compilerOptions {
        // The defaults of `ShapeFactory` compile to real default methods of the interface, with no
        // `ShapeFactory$DefaultImpls` companion class: the module is unreleased, so there is no binary
        // compatibility to preserve, and the helper class would only be a second, reflective way to reach
        // the same bodies. `NO_COMPATIBILITY` is the `-jvm-default=no-compatibility` mode, the modern
        // spelling of the old `-Xjvm-default=all`; `ENABLE` is the one that keeps `DefaultImpls`.
        jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
    }
}

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "re.neotamia.schema.kotlin")
    }
}

/**
 * Hands the tests the folder of the golden files of the core, as the `goldenFolder` system property.
 *
 * The folder is an input of the test task by its relative path and its content, never by its absolute path: a
 * `systemProperty(...)` would make that path an `@Input`, and a checkout elsewhere would miss the build cache.
 */
class GoldenFolder(
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val folder: Directory
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("-DgoldenFolder=${folder.asFile.absolutePath}")
}

tasks.test {
    // The tests read the golden files of the core: a modified golden reruns them even though the build cache
    // is enabled.
    jvmArgumentProviders.add(GoldenFolder(layout.projectDirectory.dir("../core/src/test/resources/golden")))
}

// Gap E2: `targetExclude(...)` replaces the value of the convention (Spotless 8.x), so the tests come
// back into the formatting.
spotless {
    kotlin {
        targetExclude()
    }
}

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
}

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "re.neotamia.schema.kotlin")
    }
}

// Gap E2: `targetExclude(...)` replaces the value of the convention (Spotless 8.x), so the tests come
// back into the formatting.
spotless {
    kotlin {
        targetExclude()
    }
}

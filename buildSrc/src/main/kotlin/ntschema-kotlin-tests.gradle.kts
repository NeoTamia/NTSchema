plugins {
    // Same ordering constraint as `ntschema-kotlin`: the Kotlin plugin must be applied before the
    // Java convention so that the sources JAR stays correct once tests are written in Kotlin.
    kotlin("jvm")
    id("ntschema-java")
}

dependencies {
    // The stdlib only has to reach the test classpath: production code is Java.
    testImplementation(kotlin("test"))
}

// `ntschema-java` skips the check when the Kotlin plugin is applied, so register it here: this
// convention promises "Kotlin in tests only" and must enforce it.
registerNoKotlinInMainCheck()

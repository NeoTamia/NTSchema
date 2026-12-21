import com.diffplug.spotless.LineEnding
import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    // Plain Java module. Kotlin support is opt-in through `<prefix>-kotlin` (production Kotlin, the
    // module ships the stdlib), `<prefix>-kotlin-provided` (production Kotlin, the environment
    // provides the stdlib) or `<prefix>-kotlin-tests` (Kotlin in tests only), which all apply this
    // convention.
    //
    // No Shadow here on purpose: these modules are published as ordinary libraries, so no fat JAR,
    // no `shadowRuntimeElements` variant and no bundled dependency. Embedding and relocating is the
    // responsibility of the consumer. Publication is opt-in too, see `<prefix>-publish`.
    `java-library`
    idea
    jacoco
    id("com.diffplug.spotless")
    id("io.github.ben-manes.versions")
}

// Only the `core` example gets the `.core` group: a sibling such as `:modules:core-java` is a module
// of its own, not a sub-module of `core`, so it keeps the root group like any other module.
group = when {
    project.path == ":modules:core" -> "$TEMPLATE_GROUP.core"
    else -> TEMPLATE_GROUP
}
version = findProperty("version")!!

base {
    archivesName.set(moduleBaseName(TEMPLATE_NAME, project.path, project.name))
}

repositories {
    mavenCentral()
    mavenLocal()
    maven {
        name = "jitpack"
        url = uri("https://jitpack.io")
    }
    maven {
        name = "neotamiaReleases"
        url = uri("https://repo.neotamia.re/releases")
    }
    maven {
        name = "neotamiaSnapshots"
        url = uri("https://repo.neotamia.re/snapshots")
    }
    maven {
        name = "neotamiaPrivate"
        url = uri("https://repo.neotamia.re/private")
    }
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.14.5"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    withSourcesJar()
    withJavadocJar()
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

spotless {
    isEnforceCheck = findProperty("spotless.enforceCheck")?.toString()?.toBoolean() ?: true
    lineEndings = LineEnding.UNIX

    java {
        toggleOffOn()
        targetExclude("**/src/test/**")

        removeUnusedImports()
        // Wildcards are refused rather than expanded: `expandWildcardImports()` resolves through a
        // javaparser symbol solver that only sees the compilation classpath, so it fails on the types
        // of the module itself (`SchemaBuilder<B, S>`, a lambda in an argument) and turns every such
        // call into a lint. The IDE keeps them out through `.editorconfig`.
        forbidWildcardImports()
        // Cleanthat refactors the code; with no formatter behind it, the layout stays as it was written.
        cleanthat()
        formatAnnotations()
        shortenFullyQualifiedTypes()
        // The Eclipse JDT formatter, driven by the profile of `config/eclipse-formatter.xml`: the
        // values of `.editorconfig` Eclipse does not read by itself (4-space indent, an 8-space
        // continuation, 160 columns for the code and the comments) and the formatted Javadoc. The
        // file is an Eclipse formatter profile, so the same rules can be imported in the IDE.
        eclipse()
            .configFile(rootProject.file("config/eclipse-formatter.xml"))
        // Formats the `@TableTest` tables; the step reads `.editorconfig`, with a fallback indent
        // style and size when the lookup fails.
        tableTestFormatter()
    }

    kotlin {
        toggleOffOn()
        targetExclude("**/src/test/**")

        ktlint()
    }

    kotlinGradle {
        toggleOffOn()
        target("*.gradle.kts")
        ktlint()
    }
}

val copyJars = tasks.register<Copy>("copyJars") {
    group = "publishing"
    description = "Copies the published library JAR to a local directory."
    from(tasks.jar)
    enabled = false
}

project.afterEvaluate {
    if (project.extra.has("localJarRepo")) {
        copyJars.configure {
            into(rootProject.layout.buildDirectory.dir("repo"))
            enabled = true
        }
    }
}

tasks.build {
    finalizedBy(copyJars)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()

    testLogging {
        events(
            TestLogEvent.FAILED,
            TestLogEvent.PASSED,
            TestLogEvent.SKIPPED
        )
    }
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

// A `.kt` file in a Java module is silently ignored by `compileJava` while still looking like part
// of the build, so fail on it. `<prefix>-kotlin` applies the Kotlin plugin before this convention
// (see its own script) and `<prefix>-kotlin-tests` registers the same check by itself.
if (!plugins.hasPlugin("org.jetbrains.kotlin.jvm")) {
    registerNoKotlinInMainCheck()
}

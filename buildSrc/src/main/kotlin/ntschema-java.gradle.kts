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
        forbidWildcardImports()
        cleanthat()
        formatAnnotations()
<<<<<<< dest
        shortenFullyQualifiedTypes()
        eclipse().configFile(rootProject.file("config/eclipse-formatter.xml"))
        tableTestFormatter()
=======
        // Nothing here decides the width or the wrapping: `config/eclipse-formatter.xml` carries the
        // values of `.editorconfig` Eclipse does not read by itself, and formats the Javadoc too, so
        // the check is the only writer of a comment.
        eclipse().configFile(rootProject.file("config/eclipse-formatter.xml"))
>>>>>>> template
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

// The modernisation no formatter and no inspection can decide alone: `rewriteDryRun` writes what
<<<<<<< dest
// `UpgradeToJava21` would rewrite — a cast replaced by a pattern variable, `get(0)` by `getFirst()`,
// an `instanceof` chain by a `switch` — and `check` fails while that patch is not applied.
=======
// `UpgradeToJava21` would rewrite -- a cast replaced by a pattern variable, `get(0)` by `getFirst()`,
// an `instanceof` chain by a `switch` -- and `check` fails while that patch is not applied.
>>>>>>> template
// `rewriteRun` applies it, before `spotlessApply` for the layout. `CommonStaticAnalysis` stays out on
// purpose: its `NeedBraces` puts a brace around every one-line `if` the formatter keeps on one line.
//
// Applied here rather than named by each module: the gate belongs to every module, not to the one
// that remembered to ask. `apply` and not the `plugins` block, because a precompiled script resolves
// that block by plugin id, and the OpenRewrite id is not on the catalog the accessors are built from.
apply(plugin = "org.openrewrite.rewrite")

dependencies {
    // Test only: the recipes never reach the runtime classpath. The coordinate is written here, like
    // the JUnit one above, because a precompiled script has neither a `libs` accessor nor a version
    // catalog to read. The version is the newest that resolves: the plugin 7.40 and later pin a
    // `rewrite-bom:8.91.0` that Maven Central never received.
    add("rewrite", "org.openrewrite.recipe:rewrite-migrate-java:3.42.1")
}

extensions.configure<org.openrewrite.gradle.RewriteExtension> {
    activeRecipe("org.openrewrite.java.migrate.UpgradeToJava21")
    failOnDryRunResults = true
}

tasks.named("check") {
    dependsOn(tasks.named("rewriteDryRun"))
}

// The OpenRewrite task reads the project while it runs, which the configuration cache cannot replay.
<<<<<<< dest
=======
// The engine also needs a JDK its parser knows: 25 works, the 21 of the toolchain fails on
// `NoClassDefFoundError: com/sun/tools/javac/file/JavacFileManager` and a 27 on
// `Unable to construct Java25Parser`, so the build runs on the JDK that launches the daemon.
>>>>>>> template
tasks.named("rewriteDryRun") {
    notCompatibleWithConfigurationCache("The OpenRewrite plugin reads the project at execution time")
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

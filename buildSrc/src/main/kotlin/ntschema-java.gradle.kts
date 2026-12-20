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
        // The Eclipse JDT formatter, with the values of `.editorconfig` that Eclipse does not read by
        // itself: 4-space indent, an 8-space continuation, 160 columns for the code and the comments.
        eclipse()
            .configProperties(
                "org.eclipse.jdt.core.formatter.lineSplit=160",
                "org.eclipse.jdt.core.formatter.comment.line_length=160",
                // The Javadoc is formatted as well, so that the IDE and the check agree on the
                // wrapping of a paragraph and on the placement of `<p>`. Plain block and line
                // comments stay exactly as they are written.
                "org.eclipse.jdt.core.formatter.comment.format_javadoc_comments=true",
                // The description of a tag stays on the line of the tag (`@param name the shape`),
                // which is how the Javadoc of the sources is written.
                "org.eclipse.jdt.core.formatter.comment.insert_new_line_for_parameter=false",
                "org.eclipse.jdt.core.formatter.comment.format_block_comments=false",
                "org.eclipse.jdt.core.formatter.comment.format_line_comments=false",
                "org.eclipse.jdt.core.formatter.comment.format_header=false",
                "org.eclipse.jdt.core.formatter.tabulation.char=space",
                "org.eclipse.jdt.core.formatter.tabulation.size=4",
                "org.eclipse.jdt.core.formatter.indentation.size=4",
                "org.eclipse.jdt.core.formatter.continuation_indentation=2",
                "org.eclipse.jdt.core.formatter.continuation_indentation_for_array_initializer=2",
                "org.eclipse.jdt.core.formatter.insert_new_line_at_end_of_file_if_missing=insert",
                // The constructs the sources write on one line stay on one line.
                "org.eclipse.jdt.core.formatter.keep_simple_if_on_one_line=true",
                "org.eclipse.jdt.core.formatter.keep_then_statement_on_same_line=true",
                "org.eclipse.jdt.core.formatter.keep_else_statement_on_same_line=true",
                "org.eclipse.jdt.core.formatter.keep_simple_for_body_on_same_line=true",
                "org.eclipse.jdt.core.formatter.keep_simple_while_body_on_same_line=true",
                "org.eclipse.jdt.core.formatter.keep_guardian_clause_on_one_line=true",
                "org.eclipse.jdt.core.formatter.keep_empty_array_initializer_on_one_line=true",
                "org.eclipse.jdt.core.formatter.compact_else_if=true",
                "org.eclipse.jdt.core.formatter.number_of_empty_lines_to_preserve=1"
            )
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

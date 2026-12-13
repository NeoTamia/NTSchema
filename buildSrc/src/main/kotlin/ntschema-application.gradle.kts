import org.gradle.api.file.DuplicatesStrategy

plugins {
    // Runnable module. `<prefix>-java` and its Kotlin variants stay library conventions that publish
    // a thin JAR: a fat JAR is the decision of an application, so it is taken here and nowhere else.
    //
    // No language convention is applied here on purpose: `kotlin("jvm")` has to be applied *before*
    // `<prefix>-java` (see `<prefix>-kotlin`), so this script reacts to the one the module chose
    // instead of choosing for it. The `plugins {}` block of the module is read top to bottom, which
    // is what lets the module put `id("<prefix>-kotlin")` first.
    `application`
    id("com.gradleup.shadow")
}

// The plain `jar` keeps the default classifier: `build/libs` then holds the thin JAR next to the fat
// one, and `copyJars` can send both to the local repository.
tasks.shadowJar {
    archiveClassifier.set("all")

    // Shadow reads every `META-INF/*.kotlin_module` itself, but the default `EXCLUDE` strategy would
    // drop duplicates before it does and warns on each build. The paths differ, so `INCLUDE` only
    // silences that check.
    filesMatching("**/*.kotlin_module") {
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
    }
}

// Shadow turns the fat JAR into a `shadowRuntimeElements` variant of the `java` component, and
// `<prefix>-publish` publishes that component: an application that is published would ship its fat
// JAR, with its dependencies and their packages inside, to every consumer. Keep the publication thin
// like a library's; the ad hoc `shadow` component still exposes the fat JAR to whoever asks for it by
// name.
shadow {
    addShadowVariantIntoJavaComponent.set(false)
}

// `copyJars` belongs to `<prefix>-java`, which the module may list before or after this plugin:
// `withPlugin` runs the action at once in the first case, and when the plugin lands in the second.
pluginManager.withPlugin("ntschema-java") {
    tasks.named<Copy>("copyJars") {
        // The task already copies the thin `tasks.jar` of a library; an application ships the fat
        // JAR, so it goes to the local repository too.
        from(tasks.shadowJar)
    }
}

project.afterEvaluate {
    // `application` and `shadow` alone compile nothing: without a language convention the module
    // would silently build an empty JAR. Fail here, where both plugins are known to be applied, and
    // name the plugin to add.
    if (!plugins.hasPlugin("ntschema-java")) {
        throw GradleException(
            buildString {
                appendLine("Cannot configure ${project.path} as an application: no language convention is applied.")
                appendLine()
                appendLine("`ntschema-application` only packages the runtime; it does not compile the sources.")
                appendLine("Add the convention that matches the sources, before it in the `plugins {}` block:")
                appendLine()
                appendLine("    plugins {")
                appendLine("        id(\"ntschema-kotlin\")   // or id(\"ntschema-java\") for plain Java")
                appendLine("        id(\"ntschema-application\")")
                appendLine("    }")
            }
        )
    }

    // An application ships the runtime it needs, so the fat JAR must carry the stdlib. Under
    // `<prefix>-kotlin-provided` the stdlib is `compileOnly`: the JAR would start and die on
    // `NoClassDefFoundError: kotlin/jvm/internal/Intrinsics`.
    if (plugins.hasPlugin("ntschema-kotlin-provided")) {
        throw GradleException(
            buildString {
                appendLine("Cannot configure ${project.path} as an application: it applies `ntschema-kotlin-provided`.")
                appendLine()
                appendLine("That convention keeps the Kotlin stdlib `compileOnly`, which is right for a library whose")
                appendLine("environment provides it, but an application has to ship the stdlib in its fat JAR.")
                appendLine("Use `ntschema-kotlin` instead:")
                appendLine()
                appendLine("    plugins {")
                appendLine("        id(\"ntschema-kotlin\")")
                appendLine("        id(\"ntschema-application\")")
                appendLine("    }")
            }
        )
    }
}

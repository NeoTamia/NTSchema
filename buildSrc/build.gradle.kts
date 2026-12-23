plugins {
    `kotlin-dsl`
    // The build logic formats itself with the same rules it gives the modules.
    alias(libs.plugins.spotless)
}

repositories {
    gradlePluginPortal()
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.kotlinGradlePlugin)
    // Only `<prefix>-publish` applies it: it provides the Maven Central target and the POM, so a
    // module that does not publish never sees it.
    implementation(libs.mavenPublishGradlePlugin)
    // Only `<prefix>-application` applies it: libraries stay thin JARs, so the plugin has to be on
    // the build logic classpath but is never applied by a library convention.
    implementation(libs.shadowGradlePlugin)
    implementation(libs.spotlessGradlePlugin)
    implementation(libs.versionCheckerGradlePlugin)
    // `<prefix>-java` applies it for every module, so the modernisation gate is the convention's
    // business and no module script names the plugin.
    implementation(libs.openRewriteGradlePlugin)

    // The leak detection of `<prefix>-kotlin-provided` is plain Kotlin, so it is unit tested here
    // instead of being proven by hand on every build.
    testImplementation(kotlin("test"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // `PrePushHookTest` runs the hook of the project in scratch repositories: it is an input, so a
    // change of the hook runs the test again.
    val prePushHook = layout.projectDirectory.file("../.githooks/pre-push")
    inputs.file(prePushHook).withPathSensitivity(PathSensitivity.NONE)
    systemProperty("ntschema.prePushHook", prePushHook.asFile.absolutePath)
}

spotless {
    kotlin {
        // `build/generated-sources` holds the classes `kotlin-dsl` generates from the precompiled
        // scripts: formatting them would be lost on the next build.
        target("src/**/*.kt")
        ktlint()
    }

    kotlinGradle {
        target("src/**/*.gradle.kts")
        ktlint()
    }
}

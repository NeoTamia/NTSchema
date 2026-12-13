plugins {
    `kotlin-dsl`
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

    // The leak detection of `<prefix>-kotlin-provided` is plain Kotlin, so it is unit tested here
    // instead of being proven by hand on every build.
    testImplementation(kotlin("test"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

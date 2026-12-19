import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin rules (gestures, flavours, time hints, grouping).
// No Android here, so the tests run on any computer in a few seconds.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    // Provided by Android at run time; see libs.versions.toml.
    compileOnly(libs.org.json)
    testImplementation(libs.org.json)
    testImplementation(libs.junit)
}

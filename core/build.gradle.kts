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
    testImplementation(libs.junit)
}

plugins {
    // Android Gradle Plugin 9 compiles Kotlin itself, so no separate Kotlin Android plugin.
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "io.github.harshaggarwal18.nomi"
    // Compile against the newest Android (17.2) because current AndroidX needs it;
    // targetSdk below decides which Android behaviour the app opts into.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.github.harshaggarwal18.nomi"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.10.0"
        // SQLCipher brings a native library per CPU type; phones are ARM, so only those are kept.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // Release signing comes from environment variables, so no key is ever stored in the repo.
    // GitHub Actions fills them from the repository's secrets (see .github/workflows/release.yml).
    val releaseKeystore = System.getenv("NOMI_KEYSTORE_FILE")?.let(::file)?.takeIf { it.exists() }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = System.getenv("NOMI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("NOMI_KEY_ALIAS")
                keyPassword = System.getenv("NOMI_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Without a release key (forks, local builds) the release APK is signed with the debug key
            // so it still installs for testing.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        // Screenshot tests draw the real screens on the JVM with Robolectric.
        unitTests.isIncludeAndroidResources = true
    }
}

roborazzi {
    // Screenshots live in the repo so the README can show them and CI can compare against them.
    outputDir.set(file("src/test/screenshots"))
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.biometric)
    implementation(libs.play.services.auth)
    implementation(libs.androidx.work)
    implementation(libs.mlkit.genai.summarization)
    implementation(libs.sqlcipher.android)
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

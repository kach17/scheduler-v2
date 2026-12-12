plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "sched.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "sched.app"
        minSdk = 31            // Android 12: the on-device SpeechRecognizer needs API 31
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }
    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("debugConfig") }
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    // The screenshot tests (src/test) run the real screen on the JVM with Robolectric, which needs the app's resources.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // -Pshots=all draws every screenshot; without it, the few that matter now (DESIGN.md, Proof).
            all { it.systemProperty("shots", project.findProperty("shots")?.toString() ?: "few") }
        }
    }
}

// The engine's screen data compares by value (compose-stability.conf), and every build writes what Compose can and cannot
// skip to build/compose; CI prints any screen parameter still compared by identity.
composeCompiler {
    stabilityConfigurationFile.set(layout.projectDirectory.file("compose-stability.conf"))
    reportsDestination.set(layout.buildDirectory.dir("compose"))
}

dependencies {
    // The only module the app may depend on. The parser is hidden behind the engine.
    implementation(project(":engine"))

    // The same versions the old app built with. Material 3 stays at 1.5.0-alpha17: from alpha18 on it needs compileSdk 37
    // and Android Gradle plugin 9.1. Only the kit (sched.app.kit) may import Material; tools/check.sh enforces it.
    implementation(platform("androidx.compose:compose-bom:2026.03.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.5.0-alpha17")
    implementation("androidx.activity:activity-compose:1.9.3")
    // Slow frames, counted in debug builds only (DebugWatch): so "it is laggy" becomes where.
    implementation("androidx.metrics:metrics-performance:1.0.0-beta01")
    // Debug builds only: a screen kept alive after it closed is found and named on the phone itself.
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")

    // Screenshot tests: every state in SCREENS.md, rendered on the JVM (DESIGN.md, Proof).
    testImplementation(platform("androidx.compose:compose-bom:2026.03.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    debugImplementation(platform("androidx.compose:compose-bom:2026.03.01"))
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

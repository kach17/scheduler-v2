plugins {
    id("com.android.application")
    kotlin("android")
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
}

dependencies {
    // The only module the app may depend on. The parser is hidden behind the engine.
    implementation(project(":engine"))
}

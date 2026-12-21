plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

dependencies {
 implementation("com.google.ai.edge.litertlm:litertlm-android:latest.release")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}

android {
    namespace = "com.replyassistant"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.replyassistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
// No extra libraries: uses only built-in Android APIs.

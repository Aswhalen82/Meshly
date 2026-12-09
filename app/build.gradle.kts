import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.meshly.viewer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.meshly.viewer"
        // 26 = Android 8.0 (ikon adaptif berbasis XML butuh API 26).
        minSdk = 26
        targetSdk = 36
        versionCode = 9
        versionName = "1.7.1"

        // Filament membawa file .so besar untuk tiap arsitektur CPU.
        // Semua HP modern (2017 ke atas) memakai arm64, jadi cukup satu ABI ini.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("ci") {
            storeFile = file("ci-release.jks")
            storeType = "PKCS12"
            storePassword = "cloner3dviewer"
            keyAlias = "meshly"
            keyPassword = "cloner3dviewer"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Dipakai hanya jika keystore dari CI ada (dibuat otomatis oleh workflow).
            signingConfig = if (file("ci-release.jks").exists()) signingConfigs.getByName("ci") else null
        }
    }

    // SceneView 4.18.0 dikompilasi dengan Java 21.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures { compose = true }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.05.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("io.github.sceneview:sceneview:4.18.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
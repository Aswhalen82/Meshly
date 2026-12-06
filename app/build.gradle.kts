import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.modelviewer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.modelviewer"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // SceneView 4.18.0 dikompilasi dengan Java 21 (class file v65),
    // jadi app ini juga harus target Java 21.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures { compose = true }
}

// Samakan JVM target Kotlin dengan Java 21 di atas (tanpa ini Gradle error
// "Inconsistent JVM-target compatibility").
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.05.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")

    // SceneView 4.18.0 = rilis terakhir yang build dengan AGP 8.x + compileSdk 36.
    // Library ini dikompilasi dengan Kotlin 2.3.21, jadi project ini wajib
    // pakai Kotlin 2.3.x juga (metadata Kotlin 2.3 tidak bisa dibaca Kotlin 2.2).
    implementation("io.github.sceneview:sceneview:4.18.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

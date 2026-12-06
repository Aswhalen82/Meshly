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
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.01.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    // SceneView 4.18.0 = rilis terbaru yang build dengan AGP 8.x / compileSdk 36 /
    // Kotlin 2.2 / JVM 17 (rilis 4.19+ butuh compileSdk 37 + AGP 9.4 + Kotlin 2.3).
    implementation("io.github.sceneview:sceneview:4.18.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

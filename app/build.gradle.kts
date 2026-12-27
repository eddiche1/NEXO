plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// versionCode comes from the GitHub run number (-PappVersionCode=N), so every build is newer.
val vCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "com.nexo.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nexo.app"
        minSdk = 30
        targetSdk = 35
        versionCode = vCode
        versionName = "1.$vCode"
    }

    // Fixed signing key: every build is signed with the SAME key, so updates install over old versions.
    signingConfigs {
        getByName("debug") {
            storeFile = file("nexo.keystore")
            storePassword = "nexo123456"
            keyAlias = "nexo"
            keyPassword = "nexo123456"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
}

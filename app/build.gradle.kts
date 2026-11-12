
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.eterno.visualizer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.eterno.visualizer"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "0.5.4.1-workspace-alpha"
    }

    buildTypes {
        // Test builds live beside the stable Eterno app, so uninstalling is never required.
        debug {
            applicationIdSuffix = ".alpha"
            versionNameSuffix = "-preview"
            manifestPlaceholders["eternoAppLabel"] = "Eterno Studio Alpha"
        }
        release {
            isMinifyEnabled = false
            manifestPlaceholders["eternoAppLabel"] = "Eterno Studio"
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
    }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    val composeBom = platform(
        "androidx.compose:compose-bom:2024.12.01"
    )

    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
}

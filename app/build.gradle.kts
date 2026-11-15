
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.eterno.visualizer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.eterno.visualizer"
        minSdk = 26
        targetSdk = 35
        versionCode = 84
        versionName = "0.8.8.0-miniaturas-templates"
    }

    // A stable signature must be injected by GitHub Actions Secrets.
    // Never publish an APK signed with a runner's random debug keystore.
    val betaKeystorePath = System.getenv("ETERNO_BETA_KEYSTORE_PATH")
    signingConfigs {
        if (!betaKeystorePath.isNullOrBlank()) {
            create("betaPersistent") {
                storeFile = file(betaKeystorePath)
                storePassword = System.getenv("ETERNO_BETA_STORE_PASSWORD")
                keyAlias = "eterno-beta"
                keyPassword = System.getenv("ETERNO_BETA_STORE_PASSWORD")
            }
        }
    }

    buildTypes {
        // Separate package: preserves both the stable 5.3 and the existing 5.4.1 Alpha.
        debug {
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-preview"
            manifestPlaceholders["eternoAppLabel"] = "Eterno Studio Beta"
            if (signingConfigs.findByName("betaPersistent") != null) {
                signingConfig = signingConfigs.getByName("betaPersistent")
            }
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


    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.10.1")
    implementation("androidx.media3:media3-common:1.10.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    val composeBom = platform(
        "androidx.compose:compose-bom:2026.04.01"
    )

    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

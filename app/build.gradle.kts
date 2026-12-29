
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
        versionCode = 207
        versionName = "1.64.0-player-preto-custom"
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
        // Three packages exist on the founder's phone (see
        // docs/BETA_SIGNING_AND_BACKUP.md): stable com.eterno.visualizer (5.3),
        // Alpha com.eterno.visualizer.alpha (5.4.1) and Beta
        // com.eterno.visualizer.beta (5.4.2+). Android only updates an app in
        // place when package AND signing key match, so CI publishes one APK
        // per package, all signed with the same registered key. Whichever
        // package the founder settles on keeps updating in place from now on;
        // the complete backup moves projects between packages when an old
        // install was signed with a different (lost) key.
        debug {
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-preview"
            manifestPlaceholders["eternoAppLabel"] = "Eterno Studio Beta"
            if (signingConfigs.findByName("betaPersistent") != null) {
                signingConfig = signingConfigs.getByName("betaPersistent")
            }
        }
        // Same code as Beta, Alpha package: updates the 5.4.1 Alpha install
        // in place when its signature matches the registered key.
        create("alpha") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".alpha"
            versionNameSuffix = "-alpha"
            manifestPlaceholders["eternoAppLabel"] = "Eterno Studio Alpha"
            if (signingConfigs.findByName("betaPersistent") != null) {
                signingConfig = signingConfigs.getByName("betaPersistent")
            }
        }
        release {
            isMinifyEnabled = false
            manifestPlaceholders["eternoAppLabel"] = "Eterno Studio"
            // The stable package is signed with the same registered key as
            // Beta/Alpha. Without the CI secrets it stays unsigned (local
            // only) and the workflow refuses to publish it.
            if (signingConfigs.findByName("betaPersistent") != null) {
                signingConfig = signingConfigs.getByName("betaPersistent")
            }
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

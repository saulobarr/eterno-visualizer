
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
        versionCode = 228
        versionName = "1.85.0-shake-direto"
        buildConfigField("boolean", "AVEE_SYNC_TEST", "false")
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
        // com.eterno.visualizer.beta (5.4.2+). Since block 66 (1.66.0) the
        // stable and Alpha variants are RETIRED: only the Beta APK is built
        // and published by CI, and it is the one official app. The retired
        // variants stay defined (same registered key) only so an APK for
        // those packages could still be built if the founder ever needs to
        // update an old install in place to reach its projects; they are not
        // published. Projects move to the Beta through the complete backup
        // and the guided migration in Exportacoes. The Beta keeps the
        // display name "Eterno Studio Beta" while the retired apps are still
        // on the phone, so the three icons stay tellable apart; renaming the
        // label later would not change package, key or projects.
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
        // Separate founder test app: installs beside Beta, never over it.
        // Same registered key, own package/label, Avee-only audio path.
        create("syncTest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".synctest"
            versionNameSuffix = "-teste-sync"
            manifestPlaceholders["eternoAppLabel"] = "Eterno Teste Sync"
            buildConfigField("boolean", "AVEE_SYNC_TEST", "true")
            if (signingConfigs.findByName("betaPersistent") != null) {
                signingConfig = signingConfigs.getByName("betaPersistent")
            }
        }
        create("alpha") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".alpha"
            versionNameSuffix = "-teste-sync"
            // The retired Alpha package is the publishable separate test
            // app (workflow cannot be edited without Workflows permission):
            // installs beside Beta, label says what it is.
            manifestPlaceholders["eternoAppLabel"] = "Eterno Teste Sync"
            buildConfigField("boolean", "AVEE_SYNC_TEST", "true")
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
        buildConfig = true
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

// CI diagnostics: name any build failure (compile, D8, test) as a
// GitHub Actions annotation, so a red build says what broke even
// when the full log is not readable. Harmless locally.
gradle.buildFinished {
    val failure = failure
    if (failure != null) {
        var cause: Throwable? = failure
        var depth = 0
        while (cause != null && depth < 6) {
            println("::error::BUILD FAILED ${cause.javaClass.simpleName}: " +
                (cause.message ?: cause.toString())
                    .replace("\n", " | ").take(900))
            cause = cause.cause
            depth++
        }
    }
}

// CI diagnostics: emit every unit-test failure as a GitHub Actions
// annotation (::error::), so a red build names the failing test and its
// message even when the full log is not readable. Harmless locally.
tasks.withType<Test>().configureEach {
    testLogging {
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    addTestListener(object : org.gradle.api.tasks.testing.TestListener {
        override fun beforeSuite(suite: org.gradle.api.tasks.testing.TestDescriptor) {}
        override fun afterSuite(
            suite: org.gradle.api.tasks.testing.TestDescriptor,
            result: org.gradle.api.tasks.testing.TestResult
        ) {}
        override fun beforeTest(desc: org.gradle.api.tasks.testing.TestDescriptor) {}
        override fun afterTest(
            desc: org.gradle.api.tasks.testing.TestDescriptor,
            result: org.gradle.api.tasks.testing.TestResult
        ) {
            if (result.resultType ==
                org.gradle.api.tasks.testing.TestResult.ResultType.FAILURE) {
                val ex = result.exception
                println("::error::TEST FAILED ${desc.className}.${desc.name}: " +
                    (ex?.message ?: ex?.toString() ?: "unknown")
                        .replace("\n", " | ").take(600))
                ex?.stackTrace?.take(4)?.forEach { println("::error::  at $it") }
            }
        }
    })
}

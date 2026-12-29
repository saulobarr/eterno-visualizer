package com.eterno.visualizer

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Three Eterno Studio packages exist on the founder's phone (stable, Alpha,
 * Beta). Android only updates in place when package AND signing key match, so
 * every variant must be signed with the one registered key and CI must
 * publish one clearly named APK per package. This locks that in.
 */
class VariantPublishingContractTest {
    private fun source(path: String): String {
        val file = File(path).takeIf { it.isFile } ?: File("app/$path")
            .takeIf { it.isFile } ?: File("../$path")
        return file.readText()
    }

    @Test fun everyVariantUsesTheRegisteredSigningKey() {
        val gradle = source("build.gradle.kts")
        // debug (.beta), alpha (.alpha) and release (stable) each opt in.
        assertTrue(gradle.split("signingConfig = signingConfigs.getByName(\"betaPersistent\")")
            .size - 1 >= 3)
        assertTrue(gradle.contains("applicationIdSuffix = \".beta\""))
        assertTrue(gradle.contains("applicationIdSuffix = \".alpha\""))
        assertTrue(gradle.contains("applicationId = \"com.eterno.visualizer\""))
    }

    @Test fun workflowBuildsVerifiesAndPublishesAllThreeApks() {
        val workflow = source("../.github/workflows/build.yml")
        listOf(":app:assembleDebug", ":app:assembleAlpha", ":app:assembleRelease")
            .forEach { assertTrue(it, workflow.contains(it)) }
        listOf("Eterno-Studio-Beta.apk", "Eterno-Studio.apk", "Eterno-Studio-Alpha.apk")
            .forEach { assertTrue(it, workflow.contains(it)) }
        // Package/version/signature guard before publishing.
        assertTrue(workflow.contains("com.eterno.visualizer.beta"))
        assertTrue(workflow.contains("com.eterno.visualizer.alpha"))
        assertTrue(workflow.contains("apksigner"))
    }
}

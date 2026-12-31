package com.eterno.visualizer

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Three Eterno Studio packages exist on the founder's phone (stable, Alpha,
 * Beta). Android only updates in place when package AND signing key match, so
 * every variant must be signed with the one registered key. This locks in
 * everything that is under this repository's control today:
 *
 * 1. build.gradle.kts defines the three packages (stable
 *    com.eterno.visualizer, .alpha, .beta), all opting into the same
 *    registered signing config (betaPersistent / alias eterno-beta), so the
 *    signed stable/Alpha APKs already exist in code.
 * 2. The current CI workflow builds, tests and publishes the signed Beta APK
 *    (Eterno-Studio-Beta.apk, com.eterno.visualizer.beta) on the "beta"
 *    release from main — that Beta updates in place over the installed Beta.
 *
 * RETIRED (block 66, 1.66.0): the stable and Alpha variants are retired
 * and only the Beta APK is published; projects move to the Beta through
 * the complete backup and the guided migration. The retired variants stay
 * defined and signed in code only so an APK for those packages could still
 * be built if an old install ever needs an in-place update to reach its
 * projects. Publishing those extra APKs would still need the workflow
 * that builds/verifies/publishes all three, which cannot be pushed because
 * the Muse GitHub App lacks the Workflows permission (GitHub returns 403
 * when writing .github/workflows/build.yml); the ready file is kept with
 * the founder as eterno-build-workflow-1.63.yml (see
 * docs/BETA_SIGNING_AND_BACKUP.md). It lands only if the founder grants
 * Workflows permission to the GitHub App or pastes the file through the
 * GitHub web UI. This test must not require that workflow — but if any
 * part of it lands, the conditional check below requires the whole
 * three-APK publication, never a partial one.
 */
class VariantPublishingContractTest {
    // Same root detection as the other contract tests: the unit-test working
    // directory may be the repo root or app/. Resolving from the root avoids
    // reading the root build.gradle.kts (plugins only) instead of the app one.
    private fun root(): File {
        val here = File(".").canonicalFile
        return if (File(here, "README.md").isFile) here else File("..").canonicalFile
    }

    private fun source(path: String): String = File(root(), path).readText()

    @Test fun everyVariantUsesTheRegisteredSigningKey() {
        val gradle = source("app/build.gradle.kts")
        // One registered key, injected by CI secrets, alias eterno-beta.
        assertTrue(gradle.contains("create(\"betaPersistent\")"))
        assertTrue(gradle.contains("keyAlias = \"eterno-beta\""))
        assertTrue(gradle.contains("ETERNO_BETA_KEYSTORE_PATH"))
        assertTrue(gradle.contains("ETERNO_BETA_STORE_PASSWORD"))
        // debug (.beta), alpha (.alpha) and release (stable) each opt in.
        assertTrue(gradle.split("signingConfig = signingConfigs.getByName(\"betaPersistent\")")
            .size - 1 >= 3)
        // The three packages that exist on the founder's phone.
        assertTrue(gradle.contains("applicationId = \"com.eterno.visualizer\""))
        assertTrue(gradle.contains("applicationIdSuffix = \".beta\""))
        assertTrue(gradle.contains("applicationIdSuffix = \".alpha\""))
        assertTrue(gradle.contains("create(\"alpha\")"))
        assertTrue(gradle.contains("manifestPlaceholders[\"eternoAppLabel\"] = \"Eterno Studio Beta\""))
        assertTrue(gradle.contains("manifestPlaceholders[\"eternoAppLabel\"] = \"Eterno Studio Alpha\""))
        assertTrue(gradle.contains("manifestPlaceholders[\"eternoAppLabel\"] = \"Eterno Studio\""))
        // Current release identity.
        assertTrue(gradle.contains("versionCode = 219"))
        assertTrue(gradle.contains("versionName = \"1.76.0-personalizacao-completa\""))
    }

    @Test fun workflowPublishesTheSignedBetaApk() {
        val workflow = source(".github/workflows/build.yml")
        // What CI does today, under our control: test + build the Beta
        // variant with the registered signing secrets and publish it on the
        // "beta" release from main, always under the same file name, so it
        // updates in place over the installed Beta.
        assertTrue(workflow.contains(":app:testDebugUnitTest"))
        assertTrue(workflow.contains(":app:assembleDebug"))
        assertTrue(workflow.contains("ETERNO_BETA_KEYSTORE_B64"))
        assertTrue(workflow.contains("ETERNO_BETA_STORE_PASSWORD"))
        assertTrue(workflow.contains("alias eterno-beta"))
        assertTrue(workflow.contains("Eterno-Studio-Beta.apk"))
        assertTrue(workflow.contains("refs/heads/main"))
        assertTrue(workflow.contains("gh release upload beta"))

        // Three-APK publication (stable + Alpha alongside Beta) is pending
        // the Workflows permission described above, so it is not required
        // yet. But it must land whole or not at all: if the workflow starts
        // building/publishing either extra APK, it must build, verify and
        // publish all three, with the package/signature guard.
        val startsThreeApkPublication =
            workflow.contains(":app:assembleAlpha") ||
                workflow.contains(":app:assembleRelease") ||
                workflow.contains("Eterno-Studio-Alpha.apk") ||
                workflow.contains("\"Eterno-Studio.apk\"")
        if (startsThreeApkPublication) {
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
}

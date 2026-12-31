package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Block 66 (1.66.0-migracao-guiada): end the three-apps confusion.
 *
 * The Beta package is the one official app; stable/Alpha are retired and
 * only the Beta APK is published. Inside the app the founder sees which
 * Eterno Studio is open (name/variant/version) and a guided migration
 * (complete backup in the old app -> restore here -> visible check of what
 * arrived) before any suggestion of removing the old app. The Beta keeps
 * the display name "Eterno Studio Beta" while the retired apps are still
 * installed, so the icons stay tellable apart.
 */
class MigrationGuideTest {
    private fun root(): File {
        val here = File(".").canonicalFile
        return if (File(here, "README.md").isFile) here else File("..").canonicalFile
    }

    private fun source(path: String): String = File(root(), path).readText()

    @Test fun identityNamesEveryVariantAndMarksBetaOfficial() {
        assertEquals("Eterno Studio Beta",
            AppIdentityLogic.displayName("com.eterno.visualizer.beta"))
        assertEquals("Eterno Studio Alpha",
            AppIdentityLogic.displayName("com.eterno.visualizer.alpha"))
        assertEquals("Eterno Studio",
            AppIdentityLogic.displayName("com.eterno.visualizer"))
        assertTrue(AppIdentityLogic.isOfficial("com.eterno.visualizer.beta"))
        assertFalse(AppIdentityLogic.isOfficial("com.eterno.visualizer.alpha"))
        assertFalse(AppIdentityLogic.isOfficial("com.eterno.visualizer"))
        val line = AppIdentityLogic.identityLine(AppIdentity(
            "com.eterno.visualizer.beta", "1.66.0-migracao-guiada-preview", 209L))
        assertTrue(line.contains("Eterno Studio Beta"))
        assertTrue(line.contains("oficial"))
        assertTrue(line.contains("1.66.0-migracao-guiada"))
        assertFalse(line.contains("-preview"))
        assertTrue(line.contains("209"))
        // Retired variants warn never to delete before moving projects.
        assertTrue(AppIdentityLogic.identityNote("com.eterno.visualizer")
            .contains("Não apague"))
        assertTrue(AppIdentityLogic.identityNote("com.eterno.visualizer.beta")
            .contains("aposentados"))
    }

    @Test fun migrationStepsGoBackupRestoreCheckThenOnlyRemove() {
        val steps = MigrationLogic.steps()
        assertEquals(5, steps.size)
        assertTrue(steps[0].contains("aplicativo antigo"))
        assertTrue(steps[1].contains("Backup completo"))
        assertTrue(steps[2].contains("Restaurar backup aqui"))
        assertTrue(steps[3].contains("Confira"))
        assertTrue(steps[4].contains("Só depois de conferir"))
        assertTrue(steps[4].contains("Nunca apague o antigo antes"))
        assertEquals("Trazer projetos de outro Eterno Studio", MigrationLogic.TITLE)
        assertTrue(MigrationLogic.OLD_APP_WITHOUT_BUTTON.contains("não apague nada"))
    }

    @Test fun restoreCheckCountsProjectsSongsAndCovers() {
        val report = BackupReport(
            projects = 3, mediaFiles = 5, warnings = emptyList(),
            projectsWithAudio = 2, projectsWithCover = 1,
            projectNames = listOf("Funk pesado", "Hardtekk", "Slowed"))
        val lines = MigrationLogic.checkLines(report).joinToString("\n")
        assertTrue(lines.contains("3 projeto(s)"))
        assertTrue(lines.contains("2 de 3 com a música"))
        assertTrue(lines.contains("1 de 3 com capa"))
        assertTrue(lines.contains("5 arquivo(s) de mídia"))
        assertTrue(lines.contains("Funk pesado"))
        assertTrue(lines.contains("Só depois de conferir"))
        // Settings-only restore: zero linked songs/covers, said out loud.
        val settingsOnly = MigrationLogic.checkLines(
            BackupReport(2, 0, listOf("selecione as músicas de novo")))
            .joinToString("\n")
        assertTrue(settingsOnly.contains("0 de 2 com a música"))
        assertTrue(settingsOnly.contains("0 de 2 com capa"))
    }

    @Test fun coverDetectionReadsTopAndNestedCoverKeys() {
        assertTrue(StudioCompleteBackupFormat.hasCoverImage(
            JSONObject().put("backgroundImageUri", "file:///x/capa.png").toString()))
        assertTrue(StudioCompleteBackupFormat.hasCoverImage(
            JSONObject().put("cover",
                JSONObject().put("bgMediaUri", "file:///x/fundo.mp4")).toString()))
        assertFalse(StudioCompleteBackupFormat.hasCoverImage(
            JSONObject().put("backgroundImageUri", "").toString()))
        assertFalse(StudioCompleteBackupFormat.hasCoverImage(
            JSONObject().put("centerText", "SAULO SONGS").toString()))
        assertFalse(StudioCompleteBackupFormat.hasCoverImage("not json"))
    }

    @Test fun uiWiringKeepsHoldersSmallAndIdentityVisible() {
        val migration = source(
            "app/src/main/java/com/eterno/visualizer/EternoMigration.kt")
        // Holder-based composables, one parameter each (VerifyError lesson).
        assertTrue(migration.contains("fun MigrationGuideCard(holder: MigrationHolder)"))
        assertTrue(migration.contains("fun RestoreCheckCard(report: BackupReport)"))
        assertTrue(migration.contains("fun AppIdentityFooter(identity: AppIdentity)"))
        assertTrue(migration.contains("Restaurar backup aqui"))
        assertTrue(migration.contains("Conferência do que veio"))

        val main = source(
            "app/src/main/java/com/eterno/visualizer/EternoMainScreens.kt")
        // Identity in Exportações and in the Home footer; guide in Exportações.
        assertTrue(main.split("AppIdentityFooter(rememberAppIdentity())").size - 1 >= 2)
        assertTrue(main.contains("SectionTitle(MigrationLogic.TITLE)"))
        assertTrue(main.contains("MigrationGuideCard(MigrationHolder("))
        assertTrue(main.contains("val lastRestore: BackupReport?"))

        val activity = source(
            "app/src/main/java/com/eterno/visualizer/MainActivity.kt")
        assertTrue(activity.contains("lastRestoreReport = report"))
        assertTrue(activity.contains("lastRestore = lastRestoreReport"))
        assertTrue(activity.contains("Confira o resumo em Exportações"))

        val backup = source(
            "app/src/main/java/com/eterno/visualizer/StudioCompleteBackup.kt")
        assertTrue(backup.contains("projectsWithAudio = items.count"))
        assertTrue(backup.contains("projectsWithCover = items.count"))
    }

    @Test fun betaKeepsItsDisplayNameAndRetiredVariantsAreDocumented() {
        val gradle = source("app/build.gradle.kts")
        // Label decision: Beta stays "Eterno Studio Beta" (package/key same),
        // so it cannot be confused with the retired stable app of the same
        // plain name while both are on the phone.
        assertTrue(gradle.contains(
            "manifestPlaceholders[\"eternoAppLabel\"] = \"Eterno Studio Beta\""))
        assertTrue(gradle.contains("applicationIdSuffix = \".beta\""))
        assertTrue(gradle.contains("RETIRED"))
        assertTrue(gradle.contains("versionCode = 219"))
        assertTrue(gradle.contains("versionName = \"1.76.0-personalizacao-completa\""))

        val state = source("ETERNO_STATE.md")
        assertTrue(state.contains("Bloco 66"))
        assertTrue(state.contains("aposentadas"))
        assertTrue(state.contains("só o Beta é publicado"))
    }
}

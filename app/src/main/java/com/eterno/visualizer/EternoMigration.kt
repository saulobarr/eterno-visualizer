package com.eterno.visualizer

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.GlowCard
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoRadius

/**
 * Block 66 (1.66.0): end the three-apps confusion without risking projects.
 *
 * The Beta package (com.eterno.visualizer.beta) is the one official app from
 * now on; the stable and Alpha packages are retired (see ETERNO_STATE.md).
 * This file holds, in small holder-based composables (VerifyError lesson:
 * no giant @Composable, no long parameter lists):
 *
 * 1. The visible identity of the app that is open (name, variant, version),
 *    so the founder always knows which Eterno Studio he opened.
 * 2. The guided migration "Trazer projetos de outro Eterno Studio":
 *    complete backup in the old app -> restore here -> visible check of
 *    what arrived, before any suggestion of removing the old app.
 */

/** Which of the three packages this install is, read from the package name. */
internal data class AppIdentity(
    val packageName: String,
    val versionName: String,
    val versionCode: Long
)

internal object AppIdentityLogic {
    /** Display name per package; Beta keeps its name while old apps exist. */
    fun displayName(packageName: String): String = when {
        packageName.endsWith(".beta") -> "Eterno Studio Beta"
        packageName.endsWith(".alpha") -> "Eterno Studio Alpha"
        else -> "Eterno Studio"
    }

    /** Short variant word: "Beta (o oficial)", "Alpha (aposentado)", ... */
    fun variantLabel(packageName: String): String = when {
        packageName.endsWith(".beta") -> "Beta, o aplicativo oficial"
        packageName.endsWith(".alpha") -> "Alpha, variante aposentada"
        else -> "estável, variante aposentada"
    }

    fun isOfficial(packageName: String): Boolean = packageName.endsWith(".beta")

    /** "1.66.0-migracao-guiada-preview" reads as the release name. */
    fun displayVersion(versionName: String): String =
        versionName.removeSuffix("-preview").removeSuffix("-alpha")

    /** One line for the Home footer and the top of Exportações. */
    fun identityLine(identity: AppIdentity): String =
        displayName(identity.packageName) + " · " +
            variantLabel(identity.packageName) + " · versão " +
            displayVersion(identity.versionName) +
            " (" + identity.versionCode + ")"

    /** Plain-words note under the identity line. */
    fun identityNote(packageName: String): String = if (isOfficial(packageName))
        "Este é o Eterno Studio que recebe as atualizações. " +
            "Os outros (sem Beta no nome, ou Alpha) estão aposentados: " +
            "traga os projetos deles para cá pelo passo a passo em Exportações."
    else
        "Esta variante está aposentada e não recebe mais atualizações. " +
            "Não apague este aplicativo antes de levar os projetos para o " +
            "Eterno Studio Beta (Exportações → Backup completo aqui, " +
            "Restaurar lá) e conferir tudo lá."
}

/** Reads the identity of the running install once per composition. */
@Composable
internal fun rememberAppIdentity(): AppIdentity {
    val context = LocalContext.current
    return remember {
        val info = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        @Suppress("DEPRECATION")
        val code = when {
            info == null -> 0L
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> info.longVersionCode
            else -> info.versionCode.toLong()
        }
        AppIdentity(
            packageName = context.packageName,
            versionName = info?.versionName ?: "?",
            versionCode = code
        )
    }
}

/** Identity footer: which app is open, its variant and its version. */
@Composable
internal fun AppIdentityFooter(identity: AppIdentity) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(AppIdentityLogic.identityLine(identity),
            color = EternoColors.Muted, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold)
        Text(AppIdentityLogic.identityNote(identity.packageName),
            color = EternoColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
    }
}

/** Pure PT-BR texts of the guided migration, kept testable off-device. */
internal object MigrationLogic {
    const val TITLE = "Trazer projetos de outro Eterno Studio"

    /** Step by step, in the order the founder does it on the phone. */
    fun steps(): List<String> = listOf(
        "1. Abra o aplicativo antigo (o Eterno Studio sem Beta no nome, " +
            "ou o Alpha), onde estão os projetos que você quer trazer.",
        "2. Nele, toque em Exportações → Backup completo e salve o " +
            "arquivo .zip num lugar fácil de achar (Downloads, por exemplo). " +
            "Esse arquivo leva os projetos junto com as músicas e as capas.",
        "3. Volte para este aplicativo (o Beta, o oficial) e toque em " +
            "\"Restaurar backup aqui\", aqui embaixo. Escolha o arquivo .zip " +
            "que você acabou de salvar.",
        "4. Confira o resumo que aparece aqui: quantos projetos vieram, " +
            "quantos com música e quantos com capa. Depois abra alguns " +
            "projetos na aba Projetos para ver se está tudo lá.",
        "5. Só depois de conferir tudo aqui, se quiser, você pode remover " +
            "o aplicativo antigo. Nunca apague o antigo antes dessa " +
            "conferência: é lá que os projetos originais estão guardados."
    )

    /** Shown when the old app is too old to have the complete backup. */
    const val OLD_APP_WITHOUT_BUTTON =
        "Se no aplicativo antigo não aparecer \"Backup completo\" em " +
            "Exportações, não apague nada e avise: a gente resolve o caminho " +
            "para tirar os projetos de lá sem perder nenhum."

    /** Visible check lines after a restore, before any removal suggestion. */
    fun checkLines(report: BackupReport): List<String> {
        val lines = mutableListOf<String>()
        lines += "✓ " + report.projects + " projeto(s) trazido(s) para este aplicativo."
        lines += "✓ " + report.projectsWithAudio + " de " + report.projects +
            " com a música já vinculada (não precisa selecionar de novo)."
        lines += "✓ " + report.projectsWithCover + " de " + report.projects +
            " com capa/imagem própria."
        if (report.mediaFiles > 0)
            lines += "✓ " + report.mediaFiles + " arquivo(s) de mídia " +
                "(músicas e imagens) guardados dentro deste aplicativo."
        if (report.projectNames.isNotEmpty())
            lines += "Projetos que vieram: " +
                report.projectNames.joinToString(", ") + "."
        lines += "Confira abrindo alguns na aba Projetos. Só depois de " +
            "conferir, se quiser, remova o aplicativo antigo — nunca antes."
        return lines
    }
}

/** Holder for the migration card: keeps the composable signature small. */
internal class MigrationHolder(
    val lastRestore: BackupReport?,
    val onRestore: () -> Unit
)

/**
 * Guided migration card for Exportações: the step by step, the restore
 * button (same flow as the backup card) and, after a restore, the visible
 * check of what arrived.
 */
@Composable
internal fun MigrationGuideCard(holder: MigrationHolder) {
    GlowCard(shape = RoundedCornerShape(EternoRadius.Medium)) {
        Column(Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Se você tem projetos no outro Eterno Studio (o sem Beta " +
                "no nome, ou o Alpha), traga todos para cá assim:",
                color = EternoColors.Text, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold)
            MigrationLogic.steps().forEach { step ->
                Text(step, color = EternoColors.Muted, fontSize = 12.sp,
                    lineHeight = 16.sp)
            }
            Text(MigrationLogic.OLD_APP_WITHOUT_BUTTON,
                color = EternoColors.Caution, fontSize = 12.sp, lineHeight = 16.sp)
            TextButton(onClick = holder.onRestore) {
                Text("Restaurar backup aqui")
            }
            holder.lastRestore?.let { report -> RestoreCheckCard(report) }
        }
    }
}

/** What arrived in the last restore, visible until the app is closed. */
@Composable
internal fun RestoreCheckCard(report: BackupReport) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Conferência do que veio", color = EternoColors.Success,
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        MigrationLogic.checkLines(report).forEach { line ->
            Text(line, color = EternoColors.Text, fontSize = 12.sp,
                lineHeight = 16.sp)
        }
        report.warnings.forEach { warning ->
            Text("⚠ " + warning, color = EternoColors.Caution,
                fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

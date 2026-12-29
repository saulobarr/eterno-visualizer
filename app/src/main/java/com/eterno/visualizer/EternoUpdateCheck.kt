package com.eterno.visualizer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.GlowCard
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoRadius
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Block 68 (1.68.0-polimento): "tem versão nova" notice.
 *
 * Read-only check of the public GitHub release that already publishes the
 * Beta APK (tag "beta", title "Eterno Studio Beta <version>"). It never
 * downloads or installs anything by itself: the button only opens the
 * direct download link in the browser, and the founder installs as always.
 * Offline, rate-limited or malformed answers fail silently (no card, no
 * error text). Dismissing hides that version for good; a newer one shows
 * again. The check runs at most once per app process.
 *
 * Needs the INTERNET permission (normal permission, no runtime prompt):
 * without it the check could never work. Nothing else is sent or read.
 */

/** A newer Beta release found on GitHub. */
internal data class UpdateInfo(val version: String, val downloadUrl: String)

/** Pure version logic, testable off-device. */
internal object UpdateCheckLogic {
    const val RELEASE_API_URL =
        "https://api.github.com/repos/saulobarr/eterno-visualizer/releases/tags/beta"
    const val FALLBACK_DOWNLOAD_URL =
        "https://github.com/saulobarr/eterno-visualizer/releases/download/beta/Eterno-Studio-Beta.apk"
    const val BETA_ASSET = "Eterno-Studio-Beta.apk"

    private val versionRegex = Regex("""(\d+)\.(\d+)\.(\d+)""")

    /** "1.68.0-polimento-preview" -> [1, 68, 0]; null when no version is there. */
    fun parseVersion(text: String): List<Int>? =
        versionRegex.find(text)?.groupValues?.drop(1)?.map { it.toInt() }

    /** The dotted version as written, e.g. "1.68.0" from a release title. */
    fun versionText(text: String): String? = versionRegex.find(text)?.value

    /** True only when [remote] is a strictly newer x.y.z than [installed]. */
    fun isNewer(remote: String, installed: String): Boolean {
        val r = parseVersion(remote) ?: return false
        val i = parseVersion(installed) ?: return false
        for (k in 0..2) {
            if (r[k] != i[k]) return r[k] > i[k]
        }
        return false
    }

    /**
     * Reads the release JSON (title/body carry the version, assets carry the
     * direct link). Regex on purpose: no JSON library needed for two fields,
     * and the same code runs in unit tests. Null when anything is missing.
     */
    fun parseRelease(json: String): UpdateInfo? {
        val name = Regex(""""name"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.get(1)
        val body = Regex(""""body"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.get(1)
        val version = versionText(name ?: "") ?: versionText(body ?: "") ?: return null
        val asset = Regex(
            """"browser_download_url"\s*:\s*"(https://[^"]*/""" +
                Regex.escape(BETA_ASSET) + """)""""
        ).find(json)?.groupValues?.get(1)
        return UpdateInfo(version, asset ?: FALLBACK_DOWNLOAD_URL)
    }

    /** Show only a newer version the founder has not dismissed yet. */
    fun shouldShow(info: UpdateInfo?, installedVersion: String,
                   dismissedVersion: String): Boolean =
        info != null && isNewer(info.version, installedVersion) &&
            info.version != dismissedVersion
}

/** Network + dismissal state. Every failure path returns null, silently. */
internal object UpdateChecker {
    private const val PREFS = "eterno_update_notice_v1"
    private const val KEY_DISMISSED = "dismissedVersion"

    // One check per process, shared by Início and Exportações.
    @Volatile private var checked = false
    @Volatile private var cached: UpdateInfo? = null

    fun dismissedVersion(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DISMISSED, "") ?: ""

    fun dismiss(context: Context, version: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_DISMISSED, version).apply()
    }

    /** Blocking read; call from IO. Null on any error, never throws. */
    fun fetchLatest(): UpdateInfo? {
        if (checked) return cached
        checked = true
        cached = runCatching {
            val connection = URL(UpdateCheckLogic.RELEASE_API_URL)
                .openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 4_000
                connection.readTimeout = 4_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "EternoStudio")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val json = connection.inputStream.bufferedReader().use { it.readText() }
                UpdateCheckLogic.parseRelease(json)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
        return cached
    }
}

/** Card state in one holder (VerifyError lesson: small signatures). */
internal class UpdateNoticeHolder(
    val info: UpdateInfo,
    val installedVersion: String,
    val onDownload: () -> Unit,
    val onDismiss: () -> Unit
)

@Composable
private fun UpdateNoticeContent(holder: UpdateNoticeHolder) {
    GlowCard(shape = RoundedCornerShape(EternoRadius.Medium)) {
        Column(Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tem versão nova do Eterno Studio Beta: " + holder.info.version,
                color = EternoColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Você está na " +
                AppIdentityLogic.displayVersion(holder.installedVersion) +
                ". Toque em Baixar para pegar o arquivo novo e atualizar por cima, " +
                "como sempre. Seus projetos ficam onde estão.",
                color = EternoColors.Muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = holder.onDownload) { Text("Baixar atualização") }
                TextButton(onClick = holder.onDismiss) { Text("Agora não") }
            }
        }
    }
}

/**
 * The notice itself: renders nothing until a newer, not-dismissed Beta
 * version is confirmed. Only the official Beta install is told, because
 * the download updates the Beta package (the retired variants have the
 * migration guide instead).
 */
@Composable
internal fun UpdateNoticeCard() {
    val context = LocalContext.current
    val identity = rememberAppIdentity()
    if (!AppIdentityLogic.isOfficial(identity.packageName)) return
    var dismissed by remember { mutableStateOf(UpdateChecker.dismissedVersion(context)) }
    val info by produceState<UpdateInfo?>(null) {
        value = withContext(Dispatchers.IO) { UpdateChecker.fetchLatest() }
    }
    val found = info
    if (!UpdateCheckLogic.shouldShow(found, identity.versionName, dismissed)) return
    UpdateNoticeContent(UpdateNoticeHolder(
        info = found!!,
        installedVersion = identity.versionName,
        onDownload = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(found.downloadUrl)))
            }
        },
        onDismiss = {
            UpdateChecker.dismiss(context, found.version)
            dismissed = found.version
        }
    ))
}

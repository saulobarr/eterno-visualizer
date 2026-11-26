package com.eterno.visualizer

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Pure Compose-observable state holder for [EternoApp] so state transitions
 * can be verified in JVM unit tests without an Android [Application].
 */
internal class EternoAppState(
    initialSettings: VisualizerSettings = VisualizerSettings(),
    initialProjects: List<StudioProject> = emptyList()
) {
    var currentScreen by mutableStateOf("home")
    var mainTab by mutableStateOf(MainTab.HOME)
    var exportingProjectId by mutableStateOf<String?>(null)
    var settings by mutableStateOf(initialSettings)
    var workspaceProjects by mutableStateOf(initialProjects)
    var activeProjectId by mutableStateOf<String?>(null)
    var musicName by mutableStateOf("Nenhuma música selecionada")
    var pendingAutoPreset by mutableStateOf<String?>(null)
    var audioSessionId by mutableIntStateOf(0)
    var isPlaying by mutableStateOf(false)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var selectedMusicUri by mutableStateOf<Uri?>(null)
    var exportStatus by mutableStateOf(EternoExportStatus())
    var exportJob by mutableStateOf<Job?>(null)
    var pendingExport by mutableStateOf<EternoExportOptions?>(null)
    var lastExportUri by mutableStateOf<Uri?>(null)
    var askedForAudioCapture by mutableStateOf(false)
    var musicNowPlaying by mutableStateOf<LocalTrack?>(null)

    fun clearStaleKickEditsIfTrackChanged(newTrackSameAsCurrent: Boolean) {
        if (!newTrackSameAsCurrent && settings.kickEdits.isNotEmpty()) {
            settings = settings.copy(kickEdits = "")
        }
    }
}

/**
 * Process-scoped ViewModel holding [EternoApp] navigation, project, playback,
 * and export state across configuration changes (rotation, split-screen, locale).
 */
internal class EternoAppViewModel(application: Application) : AndroidViewModel(application) {
    internal val state = EternoAppState(
        initialSettings = VisualizerProjectStore.load(application),
        initialProjects = StudioProjectLibrary.list(application)
    )

    val audioLevels = MutableStateFlow(List(64) { 0f })
    internal val beatSyncSession = BeatSyncSession(application)

    var currentScreen: String
        get() = state.currentScreen
        set(value) { state.currentScreen = value }

    var mainTab: MainTab
        get() = state.mainTab
        set(value) { state.mainTab = value }

    var exportingProjectId: String?
        get() = state.exportingProjectId
        set(value) { state.exportingProjectId = value }

    var settings: VisualizerSettings
        get() = state.settings
        set(value) { state.settings = value }

    var workspaceProjects: List<StudioProject>
        get() = state.workspaceProjects
        set(value) { state.workspaceProjects = value }

    var activeProjectId: String?
        get() = state.activeProjectId
        set(value) { state.activeProjectId = value }

    var musicName: String
        get() = state.musicName
        set(value) { state.musicName = value }

    var pendingAutoPreset: String?
        get() = state.pendingAutoPreset
        set(value) { state.pendingAutoPreset = value }

    var audioSessionId: Int
        get() = state.audioSessionId
        set(value) { state.audioSessionId = value }

    var isPlaying: Boolean
        get() = state.isPlaying
        set(value) { state.isPlaying = value }

    var position: Long
        get() = state.position
        set(value) { state.position = value }

    var duration: Long
        get() = state.duration
        set(value) { state.duration = value }

    var selectedMusicUri: Uri?
        get() = state.selectedMusicUri
        set(value) { state.selectedMusicUri = value }

    var exportStatus: EternoExportStatus
        get() = state.exportStatus
        set(value) { state.exportStatus = value }

    var exportJob: Job?
        get() = state.exportJob
        set(value) { state.exportJob = value }

    var pendingExport: EternoExportOptions?
        get() = state.pendingExport
        set(value) { state.pendingExport = value }

    var lastExportUri: Uri?
        get() = state.lastExportUri
        set(value) { state.lastExportUri = value }

    var askedForAudioCapture: Boolean
        get() = state.askedForAudioCapture
        set(value) { state.askedForAudioCapture = value }

    var musicNowPlaying: LocalTrack?
        get() = state.musicNowPlaying
        set(value) { state.musicNowPlaying = value }

    override fun onCleared() {
        beatSyncSession.close()
        super.onCleared()
    }
}

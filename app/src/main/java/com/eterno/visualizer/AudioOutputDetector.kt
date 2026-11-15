package com.eterno.visualizer

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Item 578: which output the music is going to right now. Android routes media
 * to the most recently connected headset, so priority is Bluetooth > wired > speaker.
 */
internal object AudioOutputDetector {
    private val BLUETOOTH = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, TYPE_HEARING_AID,
        TYPE_BLE_HEADSET, TYPE_BLE_SPEAKER, TYPE_BLE_BROADCAST)
    private val WIRED = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_AUX_LINE)

    /** Pure mapping, unit-tested: device types present -> route. */
    fun classify(types: Collection<Int>): BeatSyncOutputRoute = when {
        types.any { it in BLUETOOTH } -> BeatSyncOutputRoute.BLUETOOTH
        types.any { it in WIRED } -> BeatSyncOutputRoute.WIRED
        else -> BeatSyncOutputRoute.SPEAKER
    }

    fun current(context: Context): BeatSyncOutputRoute = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        classify(am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type })
    }.getOrDefault(BeatSyncOutputRoute.SPEAKER)

    // Constants added in API 31/33; literal values keep minSdk builds compiling.
    private const val TYPE_HEARING_AID = 23
    private const val TYPE_BLE_HEADSET = 26
    private const val TYPE_BLE_SPEAKER = 27
    private const val TYPE_BLE_BROADCAST = 30
}

/** Live route: updates when a headset or Bluetooth device connects or disconnects. */
@Composable
internal fun rememberAudioOutputRoute(): State<BeatSyncOutputRoute> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(AudioOutputDetector.current(context)) }
    DisposableEffect(context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) {
                state.value = AudioOutputDetector.current(context)
            }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) {
                state.value = AudioOutputDetector.current(context)
            }
        }
        runCatching { am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper())) }
        onDispose { runCatching { am.unregisterAudioDeviceCallback(callback) } }
    }
    return state
}

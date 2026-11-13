package com.eterno.visualizer

import android.content.Context
import androidx.annotation.StringRes

/** Explicit selection is safer than guessing the music output from connected devices. */
internal enum class BeatSyncOutputRoute(@StringRes val labelRes:Int) {
    SPEAKER(R.string.studio_output_speaker),
    WIRED(R.string.studio_output_wired),
    BLUETOOTH(R.string.studio_output_bluetooth)
}

/** Persistent, per-output manual A/V calibration. Never overrides a saved project until selected. */
internal object BeatSyncCalibrationStore {
    private const val PREFS="eterno_beat_calibration_v1"
    fun normalized(ms:Int):Int=((ms.coerceIn(-250,350)+
        if(ms>=0)2 else -2)/5*5).coerceIn(-250,350)
    fun offset(context:Context,route:BeatSyncOutputRoute):Int =
        context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
            .getInt(route.name,0).coerceIn(-250,350)
    fun save(context:Context,route:BeatSyncOutputRoute,ms:Int):Boolean =
        context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
            .edit().putInt(route.name,normalized(ms)).commit()
}

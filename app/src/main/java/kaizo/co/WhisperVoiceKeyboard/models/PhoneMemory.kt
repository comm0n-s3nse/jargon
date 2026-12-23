package kaizo.co.WhisperVoiceKeyboard.models

import android.app.ActivityManager
import android.content.Context

/** The phone's memory as sold, in GB (see [soldGb]), for steering to the set that fits it. */
fun phoneMemoryGb(context: Context): Int {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val info = ActivityManager.MemoryInfo()
    manager.getMemoryInfo(info)
    return soldGb(info.totalMem)
}

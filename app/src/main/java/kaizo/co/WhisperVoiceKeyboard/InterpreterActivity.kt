package kaizo.co.WhisperVoiceKeyboard

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import kaizo.co.WhisperVoiceKeyboard.ui.interp.InterpreterScreen
import kaizo.co.WhisperVoiceKeyboard.ui.interp.InterpreterSession
import kaizo.co.WhisperVoiceKeyboard.ui.theme.KaiboardTheme

/**
 * The Interpreter screen, its own activity so it opens from the keyboard's key, the app's home and
 * a launcher shortcut alike. The screen stays on while it is up: a phone that sleeps across a counter
 * is no interpreter.
 */
class InterpreterActivity : ComponentActivity() {
    private val session: InterpreterSession by viewModels()
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) session.noMic()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // The session is made here, outside any composition: its state is written from the loading
        // thread at once, and Compose refuses writes to state born inside a frame that has not applied.
        val s = session
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
        setContent {
            KaiboardTheme {
                InterpreterScreen(
                    s,
                    onBack = { finish() },
                    onSettings = { startActivity(Intent(this, MainActivity::class.java)) },
                )
            }
        }
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    // debug builds take a WAV in place of the microphone:
    // am start -n <pkg>/kaizo.co.WhisperVoiceKeyboard.InterpreterActivity --es wav /path/clip.wav
    private fun handle(intent: Intent?) {
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) intent?.getStringExtra("wav")?.let { session.feedWav(it) }
    }
}

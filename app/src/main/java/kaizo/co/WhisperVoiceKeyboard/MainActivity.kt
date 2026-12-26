package kaizo.co.WhisperVoiceKeyboard

import android.content.Intent
import android.os.Bundle
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import kaizo.co.WhisperVoiceKeyboard.models.CpuFeatures
import kaizo.co.WhisperVoiceKeyboard.models.ModelStore
import kaizo.co.WhisperVoiceKeyboard.ui.main.MainScreen
import kaizo.co.WhisperVoiceKeyboard.ui.main.MainScreenViewModel
import kaizo.co.WhisperVoiceKeyboard.ui.theme.KaiboardTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainScreenViewModel by viewModels { MainScreenViewModel.factory() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // debug builds can show the first-run welcome on demand: am start ... --ez welcome true
        val debuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        // a debug copy opens on the welcome every time, tune and all, so it can be looked at;
        // Continue is the skip. --ez welcome false turns that off for a launch.
        val forceWelcome = debuggable && intent.getBooleanExtra("welcome", true)
        if (debuggable) CpuFeatures.pretendNoGguf = intent.getBooleanExtra("nogguf", false)
        // --es pretend_version 1.2: this copy acts as 1.2 so the update path can be walked end to end
        if (debuggable) Updates.pretendInstalled = intent.getStringExtra("pretend_version")
        // the model packed inside the app moves to the model folder once, so updates can be the small APK
        kotlin.concurrent.thread(name = "unpack") { try { ModelStore(this).unpackBundled() } catch (e: Exception) { } }
        setContent {
            KaiboardTheme {
                MainScreen(viewModel, forceWelcome)
            }
        }
        // a long press on the launcher icon offers the Interpreter
        try {
            val shortcut = ShortcutInfoCompat.Builder(this, "interpreter")
                .setShortLabel(getString(R.string.interp_title))
                .setLongLabel(getString(R.string.interp_shortcut_long))
                .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
                .setIntent(Intent(this, InterpreterActivity::class.java).setAction(Intent.ACTION_VIEW))
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(this, shortcut)
        } catch (e: Exception) {
            android.util.Log.w("MainActivity", e)
        }
    }
}
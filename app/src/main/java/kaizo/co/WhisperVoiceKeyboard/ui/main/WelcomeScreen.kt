package kaizo.co.WhisperVoiceKeyboard.ui.main

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kaizo.co.WhisperVoiceKeyboard.R
import kaizo.co.WhisperVoiceKeyboard.models.CpuFeatures
import kaizo.co.WhisperVoiceKeyboard.models.ModelStore
import kaizo.co.WhisperVoiceKeyboard.models.phoneMemoryGb
import kaizo.co.WhisperVoiceKeyboard.tune.PhoneTune
import kaizo.co.WhisperVoiceKeyboard.tune.TuneProgress
import kaizo.co.WhisperVoiceKeyboard.tune.Threads
import kotlinx.coroutines.delay
import java.util.Locale

/** Set once the welcome has been continued past, so it shows one time per install. */
const val WELCOME_SEEN = "welcome_seen"

/**
 * The first screen: a short welcome, the phone sized up (thread count timed, memory read) while
 * you watch, then the two doors, Voice typing and the Interpreter. A copy that ships without a
 * speech model (the F-Droid build) cannot type until one is installed, so Continue waits for that.
 * [rerunTune] times the phone again even if it has a saved value (the debug welcome flag).
 */
@Composable
fun WelcomeScreen(onContinue: () -> Unit, rerunTune: Boolean = false) {
    val context = LocalContext.current
    val store = remember { ModelStore(context) }
    val prefs = remember {
        context.getSharedPreferences(context.getString(R.string.preference_file_key), Context.MODE_PRIVATE)
    }
    val shipsWithModel = remember { store.listAll().any { it.builtIn } }
    var hasModel by remember { mutableStateOf(store.list().isNotEmpty()) }
    // downloads finish in the system's download manager; look again now and then
    LaunchedEffect(Unit) {
        while (!hasModel) {
            delay(1000)
            hasModel = store.list().isNotEmpty()
        }
    }
    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    stringResource(R.string.welcome_title, stringResource(R.string.app_name)),
                    fontSize = 28.sp, fontWeight = FontWeight.Bold
                )
                Text(stringResource(R.string.welcome_private), modifier = Modifier.padding(top = 12.dp))
                Text(
                    stringResource(if (shipsWithModel) R.string.welcome_has_model else R.string.welcome_no_model),
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            PhoneTuneCard(prefs, rerunTune)
            ModelSettings(welcome = true)
            if (hasModel) {
                Button(
                    onClick = onContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) { Text(stringResource(R.string.welcome_continue)) }
            }
        }
    }
}

/**
 * Sizes up the phone while you watch: a wheel with the thread count being timed, one sentence on
 * what is happening, and a bar per thread count as each lands (longer is faster). When it is done
 * the title gives the result and the winning bar is coloured.
 */
@Composable
private fun PhoneTuneCard(prefs: SharedPreferences, rerun: Boolean) {
    val context = LocalContext.current
    val totalCores = remember { Runtime.getRuntime().availableProcessors() }
    val memoryGb = remember { phoneMemoryGb(context) }
    var progress by remember { mutableStateOf(TuneProgress(emptyList(), null, 0, 0)) }
    var result by remember { mutableIntStateOf(if (rerun) 0 else Threads.tunedPhone(prefs)) }
    LaunchedEffect(Unit) {
        if (result == 0) {
            result = try {
                PhoneTune.run(prefs, totalCores) { progress = it }
            } catch (e: Exception) {
                // the keyboard still works on the cautious default
                Log.w("Welcome", "phone tune failed", e)
                Threads.safeDefault(totalCores)
            }
        }
    }
    val running = result == 0
    val fraction by animateFloatAsState(
        if (progress.total == 0) 0f else progress.done.toFloat() / progress.total, label = "tune"
    )
    val onCard = MaterialTheme.colorScheme.onSecondaryContainer
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
                    CircularProgressIndicator(
                        progress = if (running) fraction else 1f,
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 5.dp,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = onCard.copy(alpha = 0.15f),
                    )
                    val inWheel = if (running) progress.testing?.toString() ?: "" else result.toString()
                    Text(inWheel, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = onCard)
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text(
                        if (running) stringResource(R.string.welcome_tune_title)
                        else stringResource(R.string.welcome_tune_done, result, memoryGb),
                        fontSize = 20.sp, fontWeight = FontWeight.Bold, color = onCard
                    )
                    if (running) Text(
                        stringResource(R.string.welcome_tune_running, stringResource(R.string.app_name)),
                        modifier = Modifier.padding(top = 6.dp), color = onCard
                    ) else if (!CpuFeatures.supportsGguf()) Text(
                        stringResource(R.string.welcome_no_dotprod),
                        modifier = Modifier.padding(top = 6.dp), color = onCard
                    )
                }
            }
            val steps = progress.steps
            if (steps.isNotEmpty()) {
                val fastest = steps.minOf { it.micros }.coerceAtLeast(1)
                Column(Modifier.padding(top = 12.dp)) {
                    for (step in steps.sortedBy { it.threads }) {
                        val speed by animateFloatAsState(fastest.toFloat() / step.micros, label = "bar")
                        val winner = !running && step.threads == result
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                            Text(
                                if (step.threads == 1) stringResource(R.string.welcome_tune_step_one)
                                else stringResource(R.string.welcome_tune_step, step.threads),
                                fontSize = 13.sp, color = onCard, modifier = Modifier.width(76.dp)
                            )
                            Box(Modifier.weight(1f).height(10.dp)) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(speed.coerceIn(0.02f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(if (winner) MaterialTheme.colorScheme.primary else onCard.copy(alpha = 0.35f))
                                )
                            }
                            Text(
                                stringResource(R.string.welcome_tune_ms, String.format(Locale.US, "%.1f", step.micros / 1000.0)),
                                fontSize = 13.sp, color = onCard, textAlign = TextAlign.End,
                                modifier = Modifier.padding(start = 8.dp).width(64.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

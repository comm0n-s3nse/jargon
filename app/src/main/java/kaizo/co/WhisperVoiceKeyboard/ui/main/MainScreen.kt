package kaizo.co.WhisperVoiceKeyboard.ui.main

import kaizo.co.WhisperVoiceKeyboard.models.ModelStore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.runtime.LaunchedEffect
import kaizo.co.WhisperVoiceKeyboard.Updates
import kaizo.co.WhisperVoiceKeyboard.Tutorial
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.TouchApp
import kaizo.co.WhisperVoiceKeyboard.SpokenText
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.QuestionMark
import androidx.compose.material.icons.outlined.Palette
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import kaizo.co.WhisperVoiceKeyboard.tune.Threads
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import androidx.compose.material.icons.outlined.Translate
import kaizo.co.WhisperVoiceKeyboard.InterpreterActivity
import kaizo.co.WhisperVoiceKeyboard.engine.Engines
import kaizo.co.WhisperVoiceKeyboard.models.pairLabel
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import kaizo.co.WhisperVoiceKeyboard.models.TIERS
import kaizo.co.WhisperVoiceKeyboard.models.parts
import kaizo.co.WhisperVoiceKeyboard.models.bestSetFor
import kaizo.co.WhisperVoiceKeyboard.models.chooseSet
import kaizo.co.WhisperVoiceKeyboard.models.phoneMemoryGb
import kaizo.co.WhisperVoiceKeyboard.R

@Composable
fun MainScreen(viewModel: MainScreenViewModel, forceWelcome: Boolean = false) {
    var showAbout by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }
    // a copy that shipped without a model starts on the welcome screen until one is downloaded
    val context = LocalContext.current
    if (Tutorial.active) {
        BackHandler { Tutorial.stop() }
        TutorialScreen(onDone = { Tutorial.stop() }, onLeave = { Tutorial.stop() })
        return
    }
    val welcomePrefs = remember {
        context.getSharedPreferences(context.getString(R.string.preference_file_key), Context.MODE_PRIVATE)
    }
    var needsModel by remember {
        mutableStateOf(forceWelcome || ModelStore(context).list().isEmpty() || !welcomePrefs.getBoolean(WELCOME_SEEN, false))
    }
    if (needsModel) {
        WelcomeScreen(
            onContinue = { welcomePrefs.edit().putBoolean(WELCOME_SEEN, true).apply(); needsModel = false },
            rerunTune = forceWelcome
        )
        return
    }
    if (showAbout) {
        BackHandler { showAbout = false }
        AboutScreen(onBack = { showAbout = false })
        return
    }
    if (showAppearance) {
        BackHandler { showAppearance = false }
        AppearanceScreen(onBack = { showAppearance = false })
        return
    }
    var showVocabulary by remember { mutableStateOf(false) }
    if (showVocabulary) {
        BackHandler { showVocabulary = false }
        VocabularyScreen(onBack = { showVocabulary = false })
        return
    }
    var showDownloads by remember { mutableStateOf(false) }
    if (showDownloads) {
        BackHandler { showDownloads = false }
        DownloadsScreen(onBack = { showDownloads = false })
        return
    }
    MainScreen(
        canTranscribe = viewModel.canTranscribe,
        isRecording = viewModel.isRecording,
        messageLog = viewModel.dataLog,
        onBenchmarkTapped = viewModel::benchmark,
        onRecordTapped = viewModel::toggleRecord,
        onAboutTapped = { showAbout = true },
        onAppearanceTapped = { showAppearance = true },
        onVocabularyTapped = { showVocabulary = true },
        onDownloadsTapped = { showDownloads = true },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(
    canTranscribe: Boolean,
    isRecording: Boolean,
    messageLog: String,
    onBenchmarkTapped: () -> Unit,
    onRecordTapped: () -> Unit,
    onAboutTapped: () -> Unit,
    onAppearanceTapped: () -> Unit,
    onVocabularyTapped: () -> Unit,
    onDownloadsTapped: () -> Unit,
) {
    val sharedPref = LocalContext.current.getSharedPreferences(
        stringResource(R.string.preference_file_key), Context.MODE_PRIVATE
    )
    val maxThreads = Runtime.getRuntime().availableProcessors()
    val threadsStr = stringResource(R.string.num_threads)
    val casualMode = stringResource(R.string.casual_mode)
    val pauseMediaStr = stringResource(R.string.pause_media)
    val appContext = LocalContext.current
    val activeModelId = remember { ModelStore(appContext).active(sharedPref)?.id ?: "" }
    var nThreads by remember {
        mutableFloatStateOf(Threads.effective(sharedPref, threadsStr, maxThreads, activeModelId).toFloat())
    }
    var threadsManual by remember { mutableStateOf(sharedPref.contains(threadsStr)) }
    var tunedThreads by remember { mutableIntStateOf(Threads.tuned(sharedPref, activeModelId)) }
    var lowercase by remember {
        mutableStateOf(
            sharedPref.getBoolean(casualMode, false)
        )
    }
    var pauseMedia by remember {
        mutableStateOf(
            sharedPref.getBoolean(pauseMediaStr, false)
        )
    }

    val setup = rememberSetupState()
    val debuggable = (appContext.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    var tutorialDone by remember { mutableStateOf(sharedPref.getBoolean(TUTORIAL_DONE_KEY, false)) }
    val showTutorial = !tutorialDone || debuggable
    // the newest release, if a check found one; the daily check runs here, never in the keyboard
    val installed = remember { try { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "" } catch (e: Exception) { "" } }
    var update by remember { mutableStateOf(Updates.available(sharedPref, installed)) }
    LaunchedEffect(Unit) {
        if (Updates.due(sharedPref)) {
            try { Updates.check(sharedPref) } catch (e: Exception) { /* no network, no news */ }
            update = Updates.available(sharedPref, installed)
        }
        tutorialDone = sharedPref.getBoolean(TUTORIAL_DONE_KEY, false)
    }

    // the Interpreter's set and the pairs that are complete on this phone; re-read when a pair is chosen
    var setVersion by remember { mutableIntStateOf(0) }
    val installedEntries = remember(setVersion) { ModelStore(appContext).listAll() }
    val set = remember(setVersion) { Engines.interpreterSet(appContext, sharedPref) }
    val completePairs = remember(setVersion) {
        val files = installedEntries.map { it.fileName }.toSet()
        TIERS.filter { t -> t.parts.all { it.file in files } }.map { it.pair }.distinct()
    }
    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding)
        ) {
            // the app's full name with air around it, and one line on what it is
            item {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 10.dp)) {
                    Text(stringResource(R.string.settings), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.settings_tagline), fontSize = 13.sp, lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            // The Interpreter leads the page when a language pair is in use; with more than one pair
            // complete, the pair on the card is a menu
            if (set != null) {
                item {
                    InterpreterCard(
                        pair = set.pair, pairs = completePairs,
                        onPair = { p ->
                            val files = installedEntries.map { it.fileName }.toSet()
                            bestSetFor(p, files, phoneMemoryGb(appContext))?.let { chooseSet(sharedPref, it, installedEntries) }
                            setVersion++
                        },
                    ) { appContext.startActivity(Intent(appContext, InterpreterActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            // Setup shows only what still needs doing, and disappears once all of it is done.
            // About then leads the page, followed by the system keyboard list.
            if (setup.anyMissing || showTutorial) item { SectionHeader(stringResource(R.string.setup_header)) }
            if (!setup.keyboardEnabled) item { InputMethodButton(enabled = false) }
            if (!setup.micGranted) item { PermissionButton() }
            if (!setup.hapticsOn) item { HapticsButton() }
            if (showTutorial) item { TutorialButton(enabled = setup.keyboardEnabled && setup.micGranted, drawer = set != null) }
            item { AboutButton(onAboutTapped, update) }
            if (setup.keyboardEnabled) item { InputMethodButton(enabled = true) }
            item { ModelSettings(onManage = onDownloadsTapped) }
            item { SectionHeader(stringResource(R.string.behavior_header)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.pause_media_option)) },
                    leadingContent = { Icon(Icons.Outlined.Pause, null) },
                    supportingContent = {
                        Text(stringResource(R.string.pause_media_description))
                    },
                    trailingContent = {
                        Switch(checked = pauseMedia, onCheckedChange = {
                            pauseMedia = it
                            with(sharedPref.edit()) {
                                putBoolean(pauseMediaStr, it)
                                apply()
                            }
                        })
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.casual_option)) },
                    leadingContent = { Icon(Icons.Outlined.Mood, null) },
                    supportingContent = {
                        Text(stringResource(R.string.casual_description))
                    },
                    trailingContent = {
                        Switch(checked = lowercase, onCheckedChange = {
                            lowercase = it
                            with(sharedPref.edit()) {
                                putBoolean(casualMode, it)
                                apply()
                            }
                        })
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item { VocabularyButton(onVocabularyTapped, sharedPref) }
            item { SpokenPunctuationItem(sharedPref) }
            item { SpokenEmojiItem(sharedPref) }
            item { DigitsItem(sharedPref) }
            if (!installedFromFdroid(appContext)) item { UpdateCheckItem(sharedPref) }
            item { AppearanceButton(onAppearanceTapped) }
            item { SectionHeader(stringResource(R.string.advanced_header), bp = 4.dp) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.num_threads_option)) },
                    leadingContent = { Icon(Icons.Outlined.Memory, null) },
                    supportingContent = {
                        Column {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Slider(
                                    value = nThreads,
                                    onValueChange = { nThreads = it },
                                    onValueChangeFinished = {
                                        with(sharedPref.edit()) {
                                            putInt(threadsStr, nThreads.toInt())
                                            apply()
                                        }
                                        threadsManual = true
                                    },
                                    // subtract 2 bc the start and end count as steps
                                    steps = maxThreads - 2,
                                    valueRange = 1f..maxThreads.toFloat(),
                                    modifier = Modifier.weight(1f, true)
                                )
                                Text(
                                    nThreads.toInt().toString(),
                                    modifier = Modifier.padding(4.dp),
                                    fontSize = 16.sp,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    when {
                                        threadsManual -> stringResource(R.string.threads_manual)
                                        tunedThreads > 0 ->
                                            stringResource(R.string.threads_auto, tunedThreads)
                                        else -> stringResource(R.string.threads_pending)
                                    },
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f, true)
                                )
                                TextButton(onClick = {
                                    with(sharedPref.edit()) {
                                        remove(threadsStr)
                                        Threads.forgetTuned(sharedPref, this)
                                        remove(Threads.TUNING_STARTED)
                                        apply()
                                    }
                                    threadsManual = false
                                    tunedThreads = 0
                                    nThreads = Threads.effective(sharedPref, threadsStr, maxThreads, activeModelId).toFloat()
                                }) { Text(stringResource(R.string.threads_reset)) }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(0.dp),
                )
            }
            // once the tutorial is done it waits at the bottom, for another minute with the keys
            if (tutorialDone && !debuggable) item { TutorialButton(enabled = setup.keyboardEnabled && setup.micGranted, drawer = set != null, again = true) }
            item { SectionHeader(stringResource(R.string.test_header)) }
            item {
                BenchmarkButton(enabled = canTranscribe, onClick = onBenchmarkTapped)
            }
            item {
                RecordButton(
                    enabled = canTranscribe, isRecording = isRecording, onClick = onRecordTapped
                )
            }
            item { MessageLog(messageLog) }
        }
    }
}

@Composable
private fun SectionHeader(header: String, tp: Dp = 16.dp, bp: Dp = 0.dp) {
    Text(
        header,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = tp, bottom = bp, start = 16.dp, end = 0.dp)
    )
}


@Composable
private fun MessageLog(log: String) {
    SelectionContainer(modifier = Modifier.padding(16.dp)) { Text(log) }
}

/** What the page checks again every time it comes back to the front (after a trip to system settings). */
private class SetupState(val keyboardEnabled: Boolean, val micGranted: Boolean, val hapticsOn: Boolean) {
    val anyMissing get() = !keyboardEnabled || !micGranted || !hapticsOn
}

@Composable
private fun rememberSetupState(): SetupState {
    val context = LocalContext.current
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    fun read() = SetupState(
        keyboardEnabled = try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.enabledInputMethodList.any { it.packageName == context.packageName }
        } catch (e: Exception) {
            true // unknown: say nothing rather than nag
        },
        micGranted = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED,
        // the buzz on record, hold and cancel follows the system's touch feedback switch
        hapticsOn = try {
            Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
        } catch (e: Exception) {
            true
        },
    )
    var state by remember { mutableStateOf(read()) }
    androidx.compose.runtime.DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) state = read()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return state
}

@Composable
private fun HapticsButton() {
    val context = LocalContext.current
    ListItem(
        headlineContent = { Text(stringResource(R.string.haptics_button)) },
        leadingContent = { Icon(Icons.Outlined.Vibration, null) },
        supportingContent = { Text(stringResource(R.string.haptics_description)) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.NavigateNext, null) },
        modifier = Modifier.clickable(onClick = {
            context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
        })
    )
}

@Composable
private fun InputMethodButton(enabled: Boolean) {
    val context = LocalContext.current
    ListItem(
        headlineContent = {
            Text(stringResource(if (enabled) R.string.keyboards_button else R.string.input_method_button))
        },
        leadingContent = {
            Icon(
                Icons.Outlined.Keyboard, null
            )
        },
        supportingContent = if (enabled) null else {
            { Text(stringResource(R.string.input_method_description)) }
        },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Outlined.NavigateNext,
                stringResource(R.string.input_method_button)
            )
        },
        modifier = Modifier.clickable(onClick = {
            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
    )
}

@Composable
private fun AppearanceButton(onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.appearance_title)) },
        leadingContent = { Icon(Icons.Outlined.Palette, null) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.NavigateNext, null) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun SpokenPunctuationItem(prefs: android.content.SharedPreferences) {
    val key = stringResource(R.string.spoken_punctuation)
    var on by remember { mutableStateOf(prefs.getBoolean(key, true)) }
    var list by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.spoken_punctuation_option)) },
        supportingContent = { Text(stringResource(R.string.spoken_punctuation_description)) },
        leadingContent = { Icon(Icons.Outlined.QuestionMark, null) },
        trailingContent = {
            Switch(checked = on, onCheckedChange = {
                on = it
                prefs.edit().putBoolean(key, it).apply()
            })
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable { list = true }
    )
    if (list) {
        AlertDialog(
            onDismissRequest = { list = false },
            title = { Text(stringResource(R.string.spoken_punctuation_list_title)) },
            text = {
                Column {
                    val lang = prefs.getString(kaizo.co.WhisperVoiceKeyboard.models.LANGUAGE_KEY, "en") ?: "en"
                    SpokenText.shownMarksFor(lang).forEach { m ->
                        Text("${m.mark}   “${m.label}”", modifier = Modifier.padding(vertical = 2.dp))
                    }
                    Text(stringResource(R.string.spoken_punctuation_list_note), modifier = Modifier.padding(top = 12.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = { list = false }) { Text(stringResource(R.string.net_ok)) }
            }
        )
    }
}

@Composable
private fun SpokenEmojiItem(prefs: android.content.SharedPreferences) {
    val key = stringResource(R.string.spoken_emoji)
    var on by remember { mutableStateOf(prefs.getBoolean(key, true)) }
    var list by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.spoken_emoji_option)) },
        supportingContent = { Text(stringResource(R.string.spoken_emoji_description)) },
        leadingContent = { Icon(Icons.Outlined.Mood, null) },
        trailingContent = {
            Switch(checked = on, onCheckedChange = {
                on = it
                prefs.edit().putBoolean(key, it).apply()
            })
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable { list = true }
    )
    if (list) {
        AlertDialog(
            onDismissRequest = { list = false },
            title = { Text(stringResource(R.string.spoken_emoji_list_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    val lang = prefs.getString(kaizo.co.WhisperVoiceKeyboard.models.LANGUAGE_KEY, "en") ?: "en"
                    if (SpokenText.hasLocal(lang)) Text(stringResource(R.string.spoken_local_note), modifier = Modifier.padding(bottom = 6.dp))
                    SpokenText.emojiFor(lang).forEach { e ->
                        Text("${e.emoji}  “${e.label}”", modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { list = false }) { Text(stringResource(R.string.net_ok)) }
            }
        )
    }
}

@Composable
private fun VocabularyButton(onClick: () -> Unit, prefs: android.content.SharedPreferences) {
    val count = prefs.getString(VOCABULARY_KEY, null)?.lines()?.count { it.isNotBlank() } ?: 0
    ListItem(
        headlineContent = { Text(stringResource(R.string.vocabulary_title)) },
        supportingContent = {
            Text(if (count == 0) stringResource(R.string.vocabulary_none) else stringResource(R.string.vocabulary_count, count))
        },
        leadingContent = { Icon(Icons.Outlined.Spellcheck, null) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.NavigateNext, null) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun TutorialButton(enabled: Boolean, drawer: Boolean, again: Boolean = false) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.tutorial_title)) },
        supportingContent = {
            Text(stringResource(if (!enabled) R.string.tutorial_needs_setup else if (again) R.string.tutorial_again else R.string.tutorial_description))
        },
        leadingContent = { Icon(Icons.Outlined.TouchApp, null) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.NavigateNext, null) },
        // the twin-arrow step only when the key exists, which takes an Interpreter set
        modifier = Modifier.clickable(enabled = enabled) { Tutorial.start(withDrawer = drawer) }
    )
}

@Composable
private fun DigitsItem(prefs: android.content.SharedPreferences) {
    val key = stringResource(R.string.digits)
    var on by remember { mutableStateOf(prefs.getBoolean(key, true)) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.digits_option)) },
        supportingContent = { Text(stringResource(R.string.digits_description)) },
        leadingContent = { Icon(Icons.Outlined.Pin, null) },
        trailingContent = {
            Switch(checked = on, onCheckedChange = {
                on = it
                prefs.edit().putBoolean(key, it).apply()
            })
        },
        modifier = Modifier.fillMaxWidth()
    )
}

// An F-Droid copy is signed by F-Droid: a GitHub APK would not install over it, so no update row there.
private fun installedFromFdroid(context: android.content.Context): Boolean = try {
    val pm = context.packageManager
    val installer = if (android.os.Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(context.packageName).installingPackageName
    else @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
    installer == "org.fdroid.fdroid" || installer == "org.fdroid.basic"
} catch (e: Exception) { false }

@Composable
private fun UpdateCheckItem(prefs: android.content.SharedPreferences) {
    var on by remember { mutableStateOf(prefs.getBoolean(Updates.AUTO_KEY, false)) }
    var explain by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.update_auto_option)) },
        supportingContent = { Text(stringResource(R.string.update_auto_description)) },
        leadingContent = { Icon(Icons.Outlined.Update, null) },
        trailingContent = {
            Switch(checked = on, onCheckedChange = {
                on = it
                prefs.edit().putBoolean(Updates.AUTO_KEY, it).apply()
            })
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable { explain = true }
    )
    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text(stringResource(R.string.update_auto_option)) },
            text = { Text(stringResource(R.string.update_auto_explain)) },
            confirmButton = {
                TextButton(onClick = { explain = false }) { Text(stringResource(R.string.net_ok)) }
            }
        )
    }
}

// The Interpreter leads the page in a tinted card: set apart from the settings rows below without
// shouting (a solid button read as too much on the design canvas).
@Composable
private fun InterpreterCard(pair: String, pairs: List<String>, onPair: (String) -> Unit, onOpen: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onOpen)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Outlined.Translate, null, tint = MaterialTheme.colorScheme.onPrimary)
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(stringResource(R.string.interp_title), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                // the pair in use on one line (a menu of the others, when there are others), what it does on the next
                Box {
                    Text(
                        if (pairs.size > 1) pairLabel(pair) + " \u25BE" else pairLabel(pair),
                        fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = if (pairs.size > 1) Modifier.clickable { menu = true } else Modifier
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        for (p in pairs) DropdownMenuItem(
                            text = { Text(pairLabel(p), fontWeight = if (p == pair) FontWeight.Bold else FontWeight.Normal) },
                            onClick = { menu = false; if (p != pair) onPair(p) }
                        )
                    }
                }
                Text(stringResource(R.string.interp_home_modes), fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            FilledTonalButton(onClick = onOpen) { Text(stringResource(R.string.interp_open)) }
        }
    }
}

@Composable
private fun AboutButton(onClick: () -> Unit, update: Updates.Result?) {
    ListItem(
        headlineContent = {
            Text(
                if (update != null) stringResource(R.string.about_button_update, update.tag.removePrefix("v"))
                else stringResource(R.string.about_button)
            )
        },
        leadingContent = { Icon(Icons.Outlined.Info, null) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.NavigateNext, null) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
private fun PermissionButton() {
    val micPermissionState = rememberPermissionState(
        permission = android.Manifest.permission.RECORD_AUDIO
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.permission_button)) },
        leadingContent = {
            Icon(
                Icons.Outlined.Mic, null
            )
        },
        supportingContent = {
            if (micPermissionState.status.isGranted) {
                Text(stringResource(R.string.permission_granted))
            }
        },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Outlined.NavigateNext,
                stringResource(R.string.input_method_button)
            )
        },
        modifier = Modifier.clickable(onClick = {
            if (!micPermissionState.status.isGranted) {
                micPermissionState.launchPermissionRequest()
            }
        })
    )
}


@Composable
private fun BenchmarkButton(enabled: Boolean, onClick: () -> Unit) {
    ListItem(
        leadingContent = {
            Icon(
                Icons.Outlined.Speed, stringResource(R.string.start_recording)
            )
        },
        headlineContent = { Text(stringResource(R.string.benchmark)) },
        supportingContent = { Text(stringResource(R.string.benchmark_description)) },
        modifier = Modifier.clickable(onClick = onClick, enabled = enabled)
    )
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
private fun RecordButton(enabled: Boolean, isRecording: Boolean, onClick: () -> Unit) {
    val micPermissionState = rememberPermissionState(
        permission = android.Manifest.permission.RECORD_AUDIO,
        onPermissionResult = { granted ->
            if (granted) {
                onClick()
            }
        })
    ListItem(
        leadingContent = {
            Icon(
                if (isRecording) {
                    Icons.Outlined.Stop
                } else {
                    Icons.Outlined.PlayArrow
                }, stringResource(R.string.start_recording)
            )
        },
        headlineContent = {
            Text(
                if (isRecording) {
                    stringResource(R.string.stop_test)
                } else {
                    stringResource(R.string.start_test)
                }
            )
        },
        supportingContent = { Text(stringResource(R.string.test_description)) },
        modifier = Modifier.clickable(onClick = {
            if (micPermissionState.status.isGranted) {
                onClick()
            } else {
                micPermissionState.launchPermissionRequest()
            }
        }, enabled = enabled)
    )
}
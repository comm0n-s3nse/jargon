package kaizo.co.WhisperVoiceKeyboard.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import kaizo.co.WhisperVoiceKeyboard.Updater
import kaizo.co.WhisperVoiceKeyboard.models.ModelStore
import kaizo.co.WhisperVoiceKeyboard.models.downloadSizeLabel
import kotlinx.coroutines.delay
import kaizo.co.WhisperVoiceKeyboard.R
import java.util.Date
import java.text.DateFormat
import kotlinx.coroutines.launch
import kaizo.co.WhisperVoiceKeyboard.Updates
import androidx.compose.runtime.rememberCoroutineScope
import android.content.Context

/** One thing this app is built on, with whose it is, under what license, and where to find it. */
private data class Credit(
    val name: String,
    val by: String,
    val license: String,
    val role: String,
    val url: String,
    val licenseFile: String? = null, // under assets/licenses/; null when the work is not in the app
)

// The person who made this fork, and where to find them.
private const val FORK_AUTHOR = "common_sensei"
private const val FORK_GITHUB = "https://github.com/comm0n-s3nse"
private const val FORK_X = "https://x.com/comm0n_s3nse"

// Keep in step with FORK.md and the libraries in app/build.gradle. BSD-3 and MIT require the
// copyright notice and license text to accompany the app, which is what the files are for.
private val CREDITS = listOf(
    Credit(
        "Kaiboard", "Kai (kaisoapbox)", "BSD 3-Clause",
        "This app is a fork of Kaiboard. The keyboard, its interface and the idea are Kai's.",
        "https://github.com/kaisoapbox/kaiboard", "kaiboard-bsd3.txt"
    ),
    Credit(
        "Kirinki", "Feanor Labs", "Apache 2.0",
        "The speech engine for Kirinki models (.kbin), such as Kirinki-Global, Cohere Transcribe 2.0 Nano distilled into 139 MB.",
        "https://github.com/Feanor-Labs/kirinki", "kirinki-apache2.txt"
    ),
    Credit(
        "whisper.cpp", "Georgi Gerganov and the ggml authors", "MIT",
        "The speech recognition engine for Whisper models.",
        "https://github.com/ggerganov/whisper.cpp", "whispercpp-mit.txt"
    ),
    Credit(
        "Whisper", "OpenAI", "MIT",
        "The speech recognition model. The built-in model is Whisper tiny.en, converted for whisper.cpp.",
        "https://github.com/openai/whisper", "openai-whisper-mit.txt"
    ),
    Credit(
        "parakeet.cpp", "the parakeet.cpp authors", "MIT",
        "The engine for Parakeet models (.gguf files you add).",
        "https://github.com/mudler/parakeet.cpp", "parakeetcpp-mit.txt"
    ),
    Credit(
        "transcribe.cpp", "the transcribe.cpp authors", "MIT",
        "The engine for Canary, Cohere Transcribe and other .gguf models. Its license file also lists the third-party code it carries.",
        "https://github.com/handy-computer/transcribe.cpp", "transcribecpp-mit.txt"
    ),
    Credit(
        "ggml", "the ggml authors", "MIT",
        "The tensor library inside both engines.",
        "https://github.com/ggml-org/ggml", "ggml-mit.txt"
    ),
    Credit(
        "Android libraries", "Google and JetBrains", "Apache 2.0",
        "AndroidX, Jetpack Compose, Material 3 and its icons, Kotlin, kotlinx.coroutines, and Accompanist.",
        "https://www.apache.org/licenses/LICENSE-2.0", "apache-2.0.txt"
    ),
    Credit(
        "Canary 1B (a model you can add)", "NVIDIA, converted by handy-computer", "CC BY 4.0",
        "Not included in the app. Credit: \"Canary-1B-v2 by NVIDIA\", converted for transcribe.cpp.",
        "https://huggingface.co/handy-computer/canary-1b-v2-gguf"
    ),
    Credit(
        "Fluid Speech Mini (a model you can add)", "FluidVoice Labs", "CC BY 4.0",
        "Not included in the app. Credit: \"Fluid Speech Mini by FluidVoice\", built on NVIDIA Parakeet TDT 0.6B v3 (CC BY 4.0).",
        "https://huggingface.co/FluidVoice-Labs/fluid-speech-mini-gguf"
    ),
    Credit(
        "Parakeet 0.6B Japanese (a model you can add)", "NVIDIA, converted by kun432", "CC BY 4.0",
        "Not included in the app. Credit: \"Parakeet-TDT_CTC-0.6B-ja by NVIDIA\", converted for parakeet.cpp.",
        "https://huggingface.co/kun432/parakeet-cpp-ja-gguf"
    ),
    Credit(
        "llama.cpp", "Georgi Gerganov and contributors", "MIT",
        "The engine for the translator, a text language model.",
        "https://github.com/ggml-org/llama.cpp", "llamacpp-mit.txt"
    ),
    Credit(
        "PLaMo 3 Translate 2B and 0.8B (models you can add)", "Preferred Networks, Inc.", "PLaMo Community License",
        "Not included in the app. Translators made for Japanese \u21c4 English, downloaded from Preferred Networks under their licence, free for personal use.",
        "https://huggingface.co/pfnet/plamo-3-translate-2b-GGUF"
    ),
    Credit(
        "Qwen3 4B Instruct (a model you can add)", "Alibaba Cloud, quantized by Unsloth", "Apache 2.0",
        "Not included in the app. The translator: it turns what a speech model heard into another language.",
        "https://huggingface.co/unsloth/Qwen3-4B-Instruct-2507-GGUF"
    ),
    Credit(
        "Cohere Transcribe 2.0 Nano (a model you can add)", "Cohere, converted by handy-computer", "Apache 2.0",
        "Not included in the app. Hears English, Japanese and twelve more languages and tells them apart: the listening half of the English \u21c4 Japanese sets.",
        "https://huggingface.co/handy-computer/cohere-transcribe-2.0-nano-gguf"
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { Updates.installedVersion(context) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.about_back))
                    }
                },
            )
        }
    ) { innerPadding ->
        LazyColumn(modifier = Modifier.padding(innerPadding)) {
            item {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.app_name),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        stringResource(R.string.about_summary),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            item { VersionRow(version) }
            item { UpdateRow(version) }
            item { People() }
            items(CREDITS) { credit -> CreditItem(credit) }
        }
    }
}

// "Jargon 1.0 · release notes": the installed version, and what changed in it, on GitHub.
@Composable
private fun VersionRow(version: String) {
    val uriHandler = LocalUriHandler.current
    ListItem(
        headlineContent = { Text(stringResource(R.string.about_version_name, stringResource(R.string.app_name), version)) },
        supportingContent = { Text(stringResource(R.string.about_release_notes)) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.NavigateNext, null) },
        modifier = Modifier.clickable { uriHandler.openUri("${Updates.RELEASES}/tag/v$version") }
    )
}

// Asks GitHub on demand; the result stays until the next check. A newer release is downloaded,
// checked and handed to the system installer from here; the Notes button opens the release page.
@Composable
private fun UpdateRow(version: String) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(context.getString(R.string.preference_file_key), Context.MODE_PRIVATE) }
    val updater = remember { Updater(context) }
    val fromFdroid = remember { Updates.installedFromFdroid(context) }
    // the 54 MB file only for a copy whose packed model has not been unpacked yet (a 1.3 copy's one step up);
    // every copy after that, and every no-model copy, takes the 15 MB one
    val bundled = remember { ModelStore(context).needsBundledUpdate() }
    var checking by remember { mutableStateOf(false) }
    var newer by remember { mutableStateOf(Updates.available(prefs, version)) }
    var status by remember { mutableStateOf<String?>(null) }
    var state by remember { mutableStateOf<Updater.State>(Updater.State.Idle) }
    var checked by remember { mutableStateOf<java.io.File?>(null) } // the file that passed its checks
    val checkedAt = prefs.getLong(Updates.AT_KEY, 0)
    val asset = newer?.let { Updates.assetFor(it, bundled) }
    val shortVersion = newer?.tag?.removePrefix("v") ?: ""

    // follow a download while this row is on screen; check the file once it has landed
    LaunchedEffect(asset) {
        val a = asset ?: return@LaunchedEffect
        updater.sweep(version)
        while (true) {
            val now = updater.poll(a)
            state = now
            if (now is Updater.State.Done && checked == null) {
                status = context.getString(R.string.update_checking_file)
                val problem = updater.problemWith(now.file, a)
                status = problem
                if (problem == null) checked = now.file
                break
            }
            if (now is Updater.State.Failed || now is Updater.State.Idle) break
            delay(500)
        }
    }

    ListItem(
        headlineContent = {
            Text(
                when {
                    newer == null -> stringResource(R.string.update_check)
                    checked != null -> stringResource(R.string.update_install, shortVersion)
                    else -> stringResource(R.string.update_available, shortVersion)
                }
            )
        },
        supportingContent = {
            Text(
                status ?: when {
                    checking -> stringResource(R.string.update_checking)
                    newer == null && checkedAt > 0 -> stringResource(R.string.update_none, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(checkedAt)))
                    newer == null -> stringResource(R.string.update_never)
                    fromFdroid -> stringResource(R.string.update_fdroid)
                    checked != null && !updater.mayInstall() -> stringResource(R.string.update_allow)
                    checked != null -> stringResource(R.string.update_install_hint)
                    state is Updater.State.Running -> stringResource(R.string.update_downloading, shortVersion, (state as Updater.State.Running).percent)
                    state is Updater.State.Failed -> stringResource(R.string.update_download_failed, (state as Updater.State.Failed).reason)
                    asset != null -> stringResource(R.string.update_get, downloadSizeLabel(asset.size))
                    else -> stringResource(R.string.update_get, "")
                }
            )
        },
        trailingContent = {
            if (newer != null) TextButton(onClick = { uriHandler.openUri(newer!!.url) }) { Text(stringResource(R.string.update_notes)) }
            else Icon(Icons.AutoMirrored.Outlined.NavigateNext, null)
        },
        modifier = Modifier.clickable(enabled = !checking && state !is Updater.State.Running) {
            val n = newer
            val file = checked
            when {
                n == null -> {
                    checking = true
                    status = null
                    scope.launch {
                        try {
                            Updates.check(prefs)
                            newer = Updates.available(prefs, version)
                            if (newer == null) status = context.getString(R.string.update_none, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date()))
                        } catch (e: Exception) {
                            status = context.getString(R.string.update_failed, e.localizedMessage ?: "")
                        } finally {
                            checking = false
                        }
                    }
                }
                fromFdroid || asset == null -> uriHandler.openUri(n.url)
                file != null -> if (updater.mayInstall()) updater.install(file) else updater.askPermission()
                else -> {
                    status = null
                    checked = null
                    updater.start(asset)
                    state = Updater.State.Running(0)
                    scope.launch {
                        // the LaunchedEffect above only runs when the asset changes; poll here for this download
                        while (true) {
                            val now = updater.poll(asset)
                            state = now
                            if (now is Updater.State.Done) {
                                status = context.getString(R.string.update_checking_file)
                                val problem = updater.problemWith(now.file, asset)
                                status = problem
                                if (problem == null) checked = now.file
                                break
                            }
                            if (now is Updater.State.Failed || now is Updater.State.Idle) break
                            delay(500)
                        }
                    }
                }
            }
        }
    )
}

// The people behind the app, in the order the work happened.
@Composable
private fun People() {
    val uriHandler = LocalUriHandler.current
    Column {
        ListItem(
            headlineContent = { Text(stringResource(R.string.about_original)) },
            supportingContent = { Text("Kai (kaisoapbox) - " + stringResource(R.string.support_text)) },
            trailingContent = { Icon(Icons.AutoMirrored.Outlined.NavigateNext, null) },
            modifier = Modifier.clickable { uriHandler.openUri("https://kaisoapbox.com") }
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.about_extended)) },
            supportingContent = { Text(FORK_AUTHOR) },
            trailingContent = {
                Row {
                    IconButton(onClick = { uriHandler.openUri(FORK_GITHUB) }) {
                        Icon(painterResource(R.drawable.ic_github), "GitHub")
                    }
                    IconButton(onClick = { uriHandler.openUri(FORK_X) }) {
                        Icon(painterResource(R.drawable.ic_x), "X")
                    }
                }
            },
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.about_enhanced)) },
            supportingContent = { Text("Claude (Anthropic)") },
        )
    }
}

@Composable
private fun CreditItem(credit: Credit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var expanded by remember { mutableStateOf(false) }
    val licenseText = remember(credit.licenseFile, expanded) {
        if (expanded && credit.licenseFile != null) {
            try {
                context.assets.open("licenses/${credit.licenseFile}").bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                ""
            }
        } else {
            ""
        }
    }
    Column {
        ListItem(
            headlineContent = { Text(credit.name) },
            supportingContent = { Text("${credit.by} · ${credit.license}") },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
        )
        if (expanded) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(credit.role, modifier = Modifier.padding(bottom = 4.dp))
                Row {
                    TextButton(onClick = { uriHandler.openUri(credit.url) }) {
                        Text(stringResource(R.string.about_website))
                    }
                }
                if (licenseText.isNotEmpty()) {
                    SelectionContainer {
                        Text(licenseText, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

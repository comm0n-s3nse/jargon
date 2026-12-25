package kaizo.co.WhisperVoiceKeyboard.ui.main

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kaizo.co.WhisperVoiceKeyboard.R
import kaizo.co.WhisperVoiceKeyboard.models.ACTIVE_MODEL_KEY
import kaizo.co.WhisperVoiceKeyboard.models.CATALOG
import kaizo.co.WhisperVoiceKeyboard.models.LANG_ID_FILE
import kaizo.co.WhisperVoiceKeyboard.models.CatalogModel
import kaizo.co.WhisperVoiceKeyboard.models.INTERP_SET_KEY
import kaizo.co.WhisperVoiceKeyboard.models.InterpreterTier
import kaizo.co.WhisperVoiceKeyboard.models.interpreterSet
import kaizo.co.WhisperVoiceKeyboard.models.TIERS
import kaizo.co.WhisperVoiceKeyboard.models.TierFit
import kaizo.co.WhisperVoiceKeyboard.models.fitOn
import kaizo.co.WhisperVoiceKeyboard.models.phoneMemoryGb
import kaizo.co.WhisperVoiceKeyboard.models.recommendedOn
import kaizo.co.WhisperVoiceKeyboard.models.recommendedTier
import kaizo.co.WhisperVoiceKeyboard.models.catalogById
import kaizo.co.WhisperVoiceKeyboard.models.hearsAll
import kaizo.co.WhisperVoiceKeyboard.models.pairLabel
import kaizo.co.WhisperVoiceKeyboard.models.parts
import kaizo.co.WhisperVoiceKeyboard.models.tierFor
import kaizo.co.WhisperVoiceKeyboard.translate.TranslateSetting
import kaizo.co.WhisperVoiceKeyboard.models.CpuFeatures
import kaizo.co.WhisperVoiceKeyboard.models.LANGUAGES
import kaizo.co.WhisperVoiceKeyboard.models.languagesFor
import kaizo.co.WhisperVoiceKeyboard.models.languageName
import kaizo.co.WhisperVoiceKeyboard.models.rememberTranslateTarget
import kaizo.co.WhisperVoiceKeyboard.models.LANGUAGE_KEY
import kaizo.co.WhisperVoiceKeyboard.models.bestSetFor
import kaizo.co.WhisperVoiceKeyboard.models.PAIR_EN_JA
import kaizo.co.WhisperVoiceKeyboard.models.chooseSet
import kaizo.co.WhisperVoiceKeyboard.models.ModelDownloader
import kaizo.co.WhisperVoiceKeyboard.models.ModelEntry
import kaizo.co.WhisperVoiceKeyboard.models.ModelEngine
import kaizo.co.WhisperVoiceKeyboard.models.TRANSLATE_KEY
import kaizo.co.WhisperVoiceKeyboard.models.TRANSLATOR_KEY
import kaizo.co.WhisperVoiceKeyboard.models.ModelImportException
import kaizo.co.WhisperVoiceKeyboard.models.ModelStore
import kaizo.co.WhisperVoiceKeyboard.models.catalogFor
import kaizo.co.WhisperVoiceKeyboard.models.downloadSizeLabel
import kaizo.co.WhisperVoiceKeyboard.models.ramLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// A text button keeps 12dp of padding inside its edges, which left Download and Remove about 2 mm
// short of the plain "built-in" label above them. Dropping the end padding lines their text up.
private val FlushEnd = PaddingValues(start = 12.dp, top = 8.dp, end = 0.dp, bottom = 8.dp)

// The About and Quality dialogs carry a paragraph each; the platform's dialog width (about 63% of
// the screen) wrapped them tight. Will measured 43 mm and asked for 47 to 48 on a 68 mm screen.
private const val DIALOG_WIDTH = 0.71f

/**
 * Which speech model the keyboard runs: the recommended ones (installed or downloadable), any the
 * user added by hand, the spoken language, and adding a file.
 */
@Composable
fun ModelSettings(manage: Boolean = false, welcome: Boolean = false, onManage: () -> Unit = {}) {
    val context = LocalContext.current
    var showAll by remember { mutableStateOf(false) } // the welcome's two doors, or the whole list
    val phoneGb = remember { phoneMemoryGb(context) } // as sold: 8 for a phone that reports 7.1 GiB
    val prefs = remember {
        context.getSharedPreferences(
            context.getString(R.string.preference_file_key), Context.MODE_PRIVATE
        )
    }
    val store = remember { ModelStore(context) }
    val downloader = remember { ModelDownloader(context, store) }
    val scope = rememberCoroutineScope()
    var models by remember { mutableStateOf(store.list()) }
    var activeId by remember { mutableStateOf(store.active(prefs)?.id ?: "") }
    var language by remember { mutableStateOf(prefs.getString(LANGUAGE_KEY, "en") ?: "en") }
    var menuOpen by remember { mutableStateOf(false) }
    var translateTo by remember { mutableStateOf(prefs.getString(TRANSLATE_KEY, "") ?: "") }
    // the keyboard's quick menu changes these while this screen is in the background
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                language = prefs.getString(LANGUAGE_KEY, "en") ?: "en"
                translateTo = prefs.getString(TRANSLATE_KEY, "") ?: ""
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var translateMenuOpen by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var importProgress by remember { mutableStateOf<String?>(null) }
    var confirmAdd by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<CatalogModel?>(null) }
    var confirmInternet by remember { mutableStateOf<CatalogModel?>(null) }
    // a set of two models for a pair: the explanation, then its internet question
    var tierInfo by remember { mutableStateOf<InterpreterTier?>(null) }
    var addPair by remember { mutableStateOf(false) }
    var confirmTierNet by remember { mutableStateOf<InterpreterTier?>(null) }
    // a pair's qualities, and the question before a file is removed
    var qualityFor by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<ModelEntry?>(null) }
    // what to show on a model's row while it downloads, or after it failed
    var rowText by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var busy by remember { mutableStateOf<Set<String>>(emptySet()) }
    val finishing = remember { mutableSetOf<String>() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val added = store.import(uri) { copied, total ->
                    importProgress = if (total > 0) "Copying… ${copied * 100 / total}%"
                    else "Copying… ${copied shr 20} MB"
                }
                models = store.list()
                note = "Added ${added.label}. Select it to use it."
            } catch (e: ModelImportException) {
                note = e.message
            } catch (e: Exception) {
                note = "Couldn't add that file: ${e.localizedMessage}"
            } finally {
                importProgress = null
            }
        }
    }

    // Downloads run in the system's download manager, so they carry on without this screen. While
    // it is open, follow them and, when one arrives, check it and move it into place.
    LaunchedEffect(Unit) {
        while (true) {
            val text = mutableMapOf<String, String>()
            val running = mutableSetOf<String>()
            for (m in CATALOG) {
                if (!m.downloadable || models.any { it.fileName == m.file } || (m.hidden && store.installed(m.file) != null) || m.id in finishing) continue
                when (val st = downloader.poll(m)) {
                    is ModelDownloader.State.Idle -> {}
                    is ModelDownloader.State.Running -> {
                        text[m.id] = context.getString(R.string.model_downloading, st.percent)
                        running += m.id
                    }
                    is ModelDownloader.State.Failed -> {
                        downloader.cancel(m)
                        note = context.getString(R.string.model_download_failed, m.name, st.reason)
                    }
                    is ModelDownloader.State.Done -> {
                        finishing += m.id
                        scope.launch {
                            try {
                                downloader.finish(m) { copied, total ->
                                    rowText = rowText + (m.id to context.getString(
                                        R.string.model_checking, if (total > 0) (copied * 100 / total).toInt() else 0
                                    ))
                                }
                                models = store.list()
                                // the first model on an unbundled copy becomes active by itself
                                note = if (store.active(prefs)?.fileName == m.file) context.getString(R.string.model_download_ready, m.name)
                                else context.getString(R.string.model_download_done, m.name)
                            } catch (e: ModelImportException) {
                                note = e.message
                            } catch (e: Exception) {
                                note = context.getString(R.string.model_download_failed, m.name, e.localizedMessage ?: "")
                            } finally {
                                finishing -= m.id
                                rowText = rowText - m.id
                                busy = busy - m.id
                            }
                        }
                    }
                }
            }
            for (id in finishing) text[id] = rowText[id] ?: context.getString(R.string.model_checking, 0)
            rowText = text
            busy = running + finishing
            delay(700)
        }
    }

    val active = models.firstOrNull { it.id == activeId } ?: models.firstOrNull()
    // the translators are not speech models, so they are not in [models], but their rows need to know they are here
    var translatorId by remember { mutableStateOf(store.translator(prefs)?.id ?: "") }
    val translators = store.translators()
    val translatorInstalled = translators.isNotEmpty()
    val installed = store.listAll().associateBy { it.fileName } // every file, the hidden detector included: a set may need it
    // A translating model (Canary) cannot detect what is spoken, so "auto" is not offered for it, and
    // both lists show only the languages the model's own file says it supports.
    val offered = languagesFor(active)
    // every model gets Auto; for Canary it means the language detector, fetched on first choice
    val spoken = if (offered.none { it.first == "auto" }) listOf(LANGUAGES.first()) + offered else offered
    val detector = CATALOG.first { it.file == LANG_ID_FILE }
    val detectorInstalled = store.installed(LANG_ID_FILE) != null
    // with a translator installed the text can come out in any language, not only the model's own
    val written = if (translatorInstalled) LANGUAGES.filter { it.first != "auto" } else offered.filter { it.first != "auto" }
    // "English \u21c4 Japanese" with one model that hears both sides: it tells them apart itself, so the
    // language row has nothing to choose and the detector is not needed
    val pairSides = (TranslateSetting.parse(translateTo) as? TranslateSetting.Between)?.let { listOf(it.a, it.b) }
    val activeHearsPair = pairSides != null && active?.hearsAll(pairSides) == true
    // The Interpreter's set, its own setting: the keyboard's speech model is never changed by it, and
    // the keyboard borrows the set only while "Write in" is the pair.
    var interpSetId by remember { mutableStateOf(prefs.getString(INTERP_SET_KEY, "") ?: "") }
    val currentTier = interpreterSet(interpSetId, installed.keys)

    // one tap: the Interpreter's set, and the translator the keyboard's "Write in" uses, so both follow the steer
    fun selectTier(t: InterpreterTier) {
        val words = installed[catalogById(t.translator).file] ?: return
        if (!chooseSet(prefs, t, installed.values.toList())) return
        interpSetId = t.id
        translatorId = words.id
        note = context.getString(R.string.tier_chosen_note)
    }

    fun select(model: ModelEntry) {
        prefs.edit().putString(ACTIVE_MODEL_KEY, model.id).apply()
        activeId = model.id
        note = context.getString(R.string.model_switch_note)
    }

    fun remove(model: ModelEntry) {
        if (model.id == active?.id) {
            prefs.edit().remove(ACTIVE_MODEL_KEY).apply()
            activeId = models.firstOrNull { it.builtIn }?.id ?: ""
        }
        if (model.id == translatorId) prefs.edit().remove(TRANSLATOR_KEY).apply()
        store.remove(model)
        models = store.list()
        translatorId = store.translator(prefs)?.id ?: ""
    }

    @Composable
    fun headerText(text: String) {
        Text(
            text,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 16.dp)
        )
    }

    @Composable
    fun header(text: Int) = headerText(stringResource(text))

    Column {
        // one recommended model, installed or not. In the Keyboard list a row selects; on the Downloads
        // screen it shows the file's size and removes it (after a question).
        @Composable
        fun catalogRow(c: CatalogModel, selectable: Boolean = true, translatorRow: Boolean = false) {
            val entry = installed[c.file]
            val supported = !c.needsGguf || CpuFeatures.supportsGguf()
            val headline = "${c.name} · ${c.by}"
            if (entry != null) {
                ListItem(
                    headlineContent = { Text(headline) },
                    supportingContent = {
                        Text(
                            when {
                                !supported -> stringResource(R.string.model_unsupported)
                                manage -> "${downloadSizeLabel(entry.sizeBytes)} · ${c.summary}"
                                else -> (if (c.recommendedOn(phoneGb, CpuFeatures.supportsGguf())) stringResource(R.string.model_recommended) + " · " else "") + "${ramLabel(c.ramMb)} · ${c.summary}"
                            }
                        )
                    },
                    leadingContent = {
                        when {
                            selectable && !translatorRow && !manage -> RadioButton(selected = entry.id == active?.id, onClick = null)
                            translatorRow -> Icon(Icons.Outlined.Translate, null)
                            else -> Icon(Icons.Outlined.Mic, null)
                        }
                    },
                    trailingContent = {
                        if (entry.builtIn) {
                            Text(stringResource(R.string.model_built_in), fontSize = 14.sp)
                        } else if (manage) {
                            TextButton(onClick = { confirmRemove = entry }, contentPadding = FlushEnd) { Text(stringResource(R.string.model_remove)) }
                        }
                    },
                    modifier = Modifier.clickable(enabled = supported && selectable && !translatorRow && !manage) { select(entry) }
                )
            } else {
                ListItem(
                    headlineContent = { Text(headline) },
                    supportingContent = {
                        Text(
                            rowText[c.id] ?: when {
                                !c.downloadable -> c.summary
                                !supported -> stringResource(R.string.model_unsupported)
                                manage -> "${downloadSizeLabel(c.sizeBytes)} · ${c.summary}"
                                else -> (if (c.recommendedOn(phoneGb, CpuFeatures.supportsGguf())) stringResource(R.string.model_recommended) + " · " else "") + "${ramLabel(c.ramMb)} · ${c.summary}"
                            }
                        )
                    },
                    leadingContent = { Icon(Icons.Outlined.Download, null) },
                    trailingContent = {
                        when {
                            c.id in busy && c.id !in finishing ->
                                TextButton(onClick = {
                                    downloader.cancel(c)
                                    rowText = rowText - c.id
                                }, contentPadding = FlushEnd) { Text(stringResource(R.string.model_cancel)) }
                            c.id in finishing -> {}
                            !c.downloadable ->
                                Text(stringResource(R.string.model_coming_soon), fontSize = 14.sp)
                            !supported -> {}
                            else -> TextButton(onClick = { confirm = c }, contentPadding = FlushEnd) {
                                Text(stringResource(R.string.model_download))
                            }
                        }
                    },
                    modifier = Modifier.clickable(enabled = c.downloadable && supported && c.id !in busy) {
                        confirm = c
                    }
                )
            }
        }

        // models added by hand that are not one of the recommended ones
        @Composable
        fun handAddedRows() {
            models.filter { catalogFor(it.fileName) == null }.forEach { model ->
                val supported = store.runnable(model)
                ListItem(
                    headlineContent = { Text(model.label) },
                    supportingContent = {
                        Text(
                            "${downloadSizeLabel(model.sizeBytes)} · " + when {
                                !supported -> stringResource(R.string.model_unsupported)
                                model.engine == ModelEngine.PARAKEET_CPP -> stringResource(R.string.model_parakeet)
                                model.engine == ModelEngine.TRANSCRIBE_CPP ->
                                    model.arch?.replaceFirstChar { it.uppercase() } ?: "GGUF"
                                model.englishOnly -> stringResource(R.string.model_english_only)
                                else -> stringResource(R.string.model_multilingual)
                            }
                        )
                    },
                    leadingContent = { if (manage) Icon(Icons.Outlined.Mic, null) else RadioButton(selected = model.id == active?.id, onClick = null) },
                    trailingContent = {
                        if (manage && !model.builtIn) {
                            TextButton(onClick = { confirmRemove = model }, contentPadding = FlushEnd) { Text(stringResource(R.string.model_remove)) }
                        }
                    },
                    modifier = Modifier.clickable(enabled = supported && !manage) { select(model) }
                )
            }
        }

        @Composable
        fun languageRows() {
        if (active != null) {
            ListItem(
                headlineContent = {
                    Text(stringResource(if (active?.canTranslate == true) R.string.language_spoken else R.string.language_option))
                },
                supportingContent = {
                    Text(
                        when {
                            // one model for both sides of the pair is left to tell them apart
                            activeHearsPair -> stringResource(R.string.language_pair_model_decides, languageName(pairSides!![0]), languageName(pairSides[1]))
                            // a model of one language (Parakeet Japanese) is asked for that one, whatever is set
                            active.languages.size == 1 -> languageName(active.languages[0])
                            active.engine == ModelEngine.PARAKEET_CPP -> stringResource(R.string.language_model_decides)
                            active.englishOnly -> stringResource(R.string.language_english_only)
                            // Auto on Canary: the detector decides, once it is installed
                            language == "auto" && active?.canTranslate == true && !detectorInstalled -> stringResource(R.string.language_auto_needs_detector)
                            else -> languageName(language)
                        }
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Language, null) },
                trailingContent = {
                    Box {
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            spoken.forEach { (code, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                    if (code == "auto" && active?.canTranslate == true && !detectorInstalled) confirm = detector
                                    language = code
                                    prefs.edit().putString(LANGUAGE_KEY, code).apply()
                                    menuOpen = false
                                })
                            }
                        }
                    }
                },
                modifier = Modifier.clickable(
                    enabled = !active.englishOnly && active.engine != ModelEngine.PARAKEET_CPP && active.languages.size != 1 && !activeHearsPair
                ) { menuOpen = true }
            )

            // only for models that can translate speech (Canary): which language the words come out in
            // a model that can translate speech (Canary, Granite), or any model once the translator is installed
            if (active?.canTranslate == true || translatorInstalled) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.translate_option)) },
                    supportingContent = {
                        Text(
                            when {
                                translateTo.isEmpty() -> stringResource(R.string.translate_off)
                                translateTo.startsWith("pair:") -> stringResource(R.string.translate_pair_as_interpreter, pairLabel(translateTo))
                                else -> languageName(translateTo)
                            }
                        )
                    },
                    leadingContent = { Icon(Icons.Outlined.Translate, null) },
                    trailingContent = {
                        Box {
                            DropdownMenu(expanded = translateMenuOpen, onDismissRequest = { translateMenuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.translate_off)) },
                                    onClick = {
                                        translateTo = ""
                                        prefs.edit().remove(TRANSLATE_KEY).apply()
                                        translateMenuOpen = false
                                    }
                                )
                                currentTier?.let { set ->
                                    // two people talking through the keyboard: the Interpreter's set does the work
                                    DropdownMenuItem(text = { Text(stringResource(R.string.translate_pair_as_interpreter, pairLabel(set.pair))) }, onClick = {
                                        translateTo = set.pair
                                        prefs.edit().putString(TRANSLATE_KEY, set.pair).apply()
                                        translateMenuOpen = false
                                    })
                                }
                                written.forEach { (code, label) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = {
                                        translateTo = code
                                        prefs.edit().putString(TRANSLATE_KEY, code).apply()
                                        rememberTranslateTarget(prefs, code)
                                        translateMenuOpen = false
                                    })
                                }
                            }
                        }
                    },
                    modifier = Modifier.clickable { translateMenuOpen = true }
                )
            }
        }
        }

        // One row per language pair. The phone is steered to the quality it has room for; Quality
        // shows the others. A pair with nothing downloaded offers its recommended set.
        @Composable
        fun pairRow(pair: String) {
            val tiers = TIERS.filter { it.pair == pair }
            val complete = tiers.filter { t -> t.parts.all { installed[it.file] != null } }
            val chosen = currentTier?.takeIf { it.pair == pair }
            val suggested = recommendedTier(pair, phoneGb) ?: tiers.first()
            val best = chosen ?: complete.firstOrNull { it.id == suggested.id } ?: complete.firstOrNull()
            val supported = CpuFeatures.supportsGguf()
            val progress = tiers.flatMap { it.parts }.distinct().firstNotNullOfOrNull { p -> rowText[p.id]?.let { "${p.name}: $it" } }
            ListItem(
                headlineContent = { Text(pairLabel(pair)) },
                supportingContent = {
                    Text(
                        progress ?: when {
                            !supported -> stringResource(R.string.model_unsupported)
                            best != null -> "${best.name} · ${best.summary}"
                            else -> stringResource(
                                R.string.pair_needs_download, suggested.name,
                                suggested.parts.filter { installed[it.file] == null }.joinToString(" + ") { downloadSizeLabel(it.sizeBytes) }
                            )
                        }
                    )
                },
                leadingContent = {
                    if (complete.isNotEmpty()) RadioButton(selected = chosen != null, onClick = null) else Icon(Icons.Outlined.Download, null)
                },
                trailingContent = {
                    if (supported) TextButton(onClick = { if (complete.isEmpty()) tierInfo = suggested else qualityFor = pair }, contentPadding = FlushEnd) {
                        Text(stringResource(if (complete.isEmpty()) R.string.model_get else R.string.quality_button))
                    }
                },
                modifier = Modifier.clickable(enabled = supported) {
                    when {
                        complete.isEmpty() -> tierInfo = suggested
                        chosen == null -> selectTier(best!!)
                        else -> qualityFor = pair
                    }
                }
            )
        }

        if (welcome && !showAll) {
            // First run of a copy without models: two doors, each with the pick for this phone and
            // what it costs, instead of the whole list. The picks are the same the list would steer to.
            val speechPick = CATALOG.firstOrNull { !it.hidden && !it.translator && !it.shelf && it.downloadable && it.recommendedOn(phoneGb, CpuFeatures.supportsGguf()) }
                ?: CATALOG.firstOrNull { !it.hidden && !it.translator && !it.shelf && it.downloadable && (!it.needsGguf || CpuFeatures.supportsGguf()) }
            if (speechPick != null) {
                val have = installed[speechPick.file] != null
                IntentCard(
                    title = stringResource(R.string.welcome_typing_title),
                    body = stringResource(R.string.welcome_typing_body, speechPick.name, ramLabel(speechPick.ramMb).removeSuffix(" RAM")),
                    status = rowText[speechPick.id] ?: if (have) stringResource(R.string.welcome_installed) else downloadSizeLabel(speechPick.sizeBytes),
                    action = if (have || speechPick.id in busy) null else stringResource(R.string.model_get),
                ) { confirm = speechPick }
            }
            TIERS.map { it.pair }.distinct().firstOrNull()?.let { pair ->
                val set = recommendedTier(pair, phoneGb) ?: TIERS.first { it.pair == pair }
                val missing = set.parts.filter { installed[it.file] == null }
                val progress = set.parts.firstNotNullOfOrNull { p -> rowText[p.id]?.let { "${p.name}: $it" } }
                // every set is GGUF models through parakeet.cpp, transcribe.cpp and llama.cpp: a chip
                // without the 8-bit instructions gets the door with the reason and no handle
                val chipOk = CpuFeatures.supportsGguf()
                IntentCard(
                    title = stringResource(R.string.interp_title),
                    body = stringResource(R.string.welcome_interp_body, pairLabel(pair), set.name, ramLabel(set.ramMb).removeSuffix(" RAM")),
                    status = if (!chipOk) stringResource(R.string.model_unsupported)
                    else progress ?: if (missing.isEmpty()) stringResource(R.string.welcome_installed) else missing.joinToString(" + ") { downloadSizeLabel(it.sizeBytes) },
                    action = if (!chipOk || missing.isEmpty() || set.parts.any { it.id in busy }) null else stringResource(R.string.model_get),
                ) { if (chipOk) tierInfo = set }
            }
            TextButton(onClick = { showAll = true }, modifier = Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.welcome_more)) }
        } else if (manage) {
            // the Downloads screen: every file on the phone with its size, and the translators to get
            header(R.string.speech_models_header)
            CATALOG.filter { !it.hidden && !it.translator && installed[it.file] != null }.forEach { catalogRow(it, selectable = false) }
            handAddedRows()
            header(R.string.translators_header)
            CATALOG.filter { it.translator }.forEach { catalogRow(it, selectable = false, translatorRow = true) }
            // the shelf: kept, not featured; a download here then shows in the Keyboard list like any model
            header(R.string.other_models_header)
            Text(
                stringResource(R.string.other_models_intro),
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
            )
            CATALOG.filter { it.shelf && installed[it.file] == null }.forEach { catalogRow(it, selectable = false) }
            ListItem(
                headlineContent = { Text(stringResource(R.string.model_add)) },
                // slim on purpose: adding a file is for advanced use, and the details are in the dialog
                supportingContent = importProgress?.let { { Text(it) } },
                leadingContent = { Icon(Icons.Outlined.Add, null) },
                modifier = Modifier.clickable(enabled = importProgress == null) { confirmAdd = true }
            )
        } else {
            header(R.string.keyboard_header)
            Text(
                stringResource(R.string.keyboard_intro),
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
            )
            CATALOG.filter { !it.hidden && !it.translator && (!it.shelf || installed[it.file] != null) }.forEach { catalogRow(it) }
            handAddedRows()
            languageRows()

            header(R.string.interp_title)
            Text(
                stringResource(R.string.pair_intro),
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
            )
            // one row for the pair in use (the first pair stands in while none is complete), and one
            // row for all the others, ready or not, so seven pairs do not make seven rows
            val pairs = TIERS.map { it.pair }.distinct()
            val completePairs = pairs.filter { p -> TIERS.any { it.pair == p && it.parts.all { m -> installed[m.file] != null } } }
            val inUse = currentTier?.pair ?: completePairs.firstOrNull() ?: pairs.first()
            pairRow(inUse)
            val rest = pairs - inUse
            val ready = rest.count { it in completePairs }
            ListItem(
                headlineContent = { Text(stringResource(R.string.pair_more)) },
                supportingContent = {
                    Text(
                        if (ready > 0) stringResource(R.string.pair_more_ready, ready, rest.size - ready)
                        else rest.joinToString(" · ") { pairLabel(it) }
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Add, null) },
                modifier = Modifier.clickable { addPair = true }
            )

            // the files themselves live behind one door of their own: the count and size, and "Manage"
            header(R.string.downloads_title)
            val stored = (models + translators).filter { !it.builtIn }
            ListItem(
                headlineContent = { Text(stringResource(R.string.downloads_summary, stored.size, downloadSizeLabel(stored.sumOf { it.sizeBytes }))) },
                supportingContent = { Text(stringResource(R.string.downloads_manage)) },
                leadingContent = { Icon(Icons.Outlined.Storage, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Outlined.NavigateNext, null) },
                modifier = Modifier.clickable(onClick = onManage)
            )
        }
        note?.let { Text(it, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
    }

    // the qualities a pair comes in: the one the phone is steered to is marked, the rest can be got
    if (addPair) {
        // every pair but the one in use: a ready one is a tap away, the others say what is left to download
        val pairs = TIERS.map { it.pair }.distinct().filter { it != currentTier?.pair }
        AlertDialog(
            onDismissRequest = { addPair = false },
            title = { Text(stringResource(R.string.pair_more)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (p in pairs) {
                        val best = bestSetFor(p, installed.keys, phoneGb)
                        val t = best ?: recommendedTier(p, phoneGb) ?: TIERS.first { it.pair == p }
                        val missing = t.parts.filter { installed[it.file] == null }
                        ListItem(
                            headlineContent = { Text(pairLabel(p)) },
                            supportingContent = {
                                Text(if (best != null) "${t.name} · ${stringResource(R.string.pair_ready)}" else "${t.name} · ${missing.joinToString(" + ") { downloadSizeLabel(it.sizeBytes) }}")
                            },
                            modifier = Modifier.clickable { addPair = false; if (best != null) selectTier(best) else tierInfo = t }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { addPair = false }) { Text(stringResource(android.R.string.cancel)) } },
            modifier = Modifier.fillMaxWidth(DIALOG_WIDTH + 0.14f),
        )
    }
    qualityFor?.let { pair ->
        AlertDialog(
            onDismissRequest = { qualityFor = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxWidth(DIALOG_WIDTH),
            title = { Text(stringResource(R.string.quality_title, pairLabel(pair))) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TIERS.filter { it.pair == pair }.forEach { t ->
                        val missing = t.parts.filter { installed[it.file] == null }
                        val fit = t.fitOn(phoneGb)
                        val recommended = fit == TierFit.FINE && recommendedTier(pair, phoneGb)?.id == t.id
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { qualityFor = null; if (missing.isEmpty()) selectTier(t) else tierInfo = t }
                                .padding(vertical = 10.dp)
                        ) {
                            if (missing.isEmpty()) RadioButton(selected = currentTier?.id == t.id, onClick = null)
                            else Icon(Icons.Outlined.Download, null, modifier = Modifier.padding(12.dp))
                            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                                Text(t.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    (if (recommended) stringResource(R.string.tier_recommended) + " · " else "") + "${ramLabel(t.ramMb)} · ${t.summary}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (fit != TierFit.FINE) Text(
                                    stringResource(if (fit == TierFit.TIGHT) R.string.tier_tight else R.string.tier_small, phoneGb),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (fit == TierFit.SMALL) MaterialTheme.colorScheme.error else Color.Unspecified
                                )
                                if (missing.isNotEmpty()) Text(
                                    stringResource(R.string.quality_not_downloaded, missing.joinToString(" + ") { downloadSizeLabel(it.sizeBytes) }),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            TextButton(onClick = { qualityFor = null; tierInfo = t }) { Text(stringResource(R.string.tier_about)) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { qualityFor = null }) { Text(stringResource(R.string.tier_close)) } },
        )
    }

    // nothing is removed without a question: what it is, how much it frees, that it can come back
    confirmRemove?.let { m ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text(stringResource(R.string.remove_title, catalogFor(m.fileName)?.name ?: m.label)) },
            text = { Text(stringResource(R.string.remove_body, downloadSizeLabel(m.sizeBytes))) },
            confirmButton = { TextButton(onClick = { confirmRemove = null; remove(m) }) { Text(stringResource(R.string.model_remove)) } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text(stringResource(R.string.model_cancel)) } },
        )
    }

    if (confirmAdd) {
        AlertDialog(
            onDismissRequest = { confirmAdd = false },
            title = { Text(stringResource(R.string.model_add)) },
            text = { Text(stringResource(R.string.model_add_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAdd = false
                    picker.launch(arrayOf("*/*"))
                }) { Text(stringResource(R.string.model_add_choose)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmAdd = false }) { Text(stringResource(R.string.model_cancel)) }
            }
        )
    }

    // step 1: what the model is
    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(c.name) },
            text = {
                Column {
                    Text(c.about)
                    Text(
                        stringResource(R.string.download_facts, downloadSizeLabel(c.sizeBytes), ramLabel(c.ramMb).removeSuffix(" RAM")),
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    c.note?.let { Text(it, modifier = Modifier.padding(top = 4.dp)) }
                    Text(
                        stringResource(R.string.download_credit, c.credit),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    confirmInternet = c
                }) { Text(stringResource(R.string.model_download)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.model_cancel)) }
            }
        )
    }

    // step 2: the one place the app asks to use the internet, before anything is sent
    confirmInternet?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmInternet = null },
            title = { Text(stringResource(R.string.net_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.net_body, c.name, downloadSizeLabel(c.sizeBytes), Uri.parse(c.url).host ?: ""
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmInternet = null
                    note = null
                    try {
                        downloader.start(c)
                    } catch (e: Exception) {
                        note = context.getString(R.string.model_download_failed, c.name, e.localizedMessage ?: "")
                    }
                }) { Text(stringResource(R.string.net_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmInternet = null }) { Text(stringResource(R.string.model_cancel)) }
            }
        )
    }

    // a set explained: what each model does, how good and how quick it is, and what it takes
    tierInfo?.let { t ->
        val parts = t.parts
        val missing = parts.filter { installed[it.file] == null }
        val chosen = currentTier?.id == t.id
        AlertDialog(
            onDismissRequest = { tierInfo = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxWidth(DIALOG_WIDTH),
            title = { Text("${t.name} · ${pairLabel(t.pair)}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.tier_how, parts[0].name, parts[1].name))
                    Text(t.about, modifier = Modifier.padding(top = 12.dp))
                    Text(
                        stringResource(
                            R.string.tier_facts,
                            parts.joinToString(" + ") { downloadSizeLabel(it.sizeBytes) },
                            ramLabel(t.ramMb).removeSuffix(" RAM")
                        ),
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    t.note?.let { Text(it, modifier = Modifier.padding(top = 4.dp)) }
                    when (t.fitOn(phoneGb)) {
                        TierFit.TIGHT -> Text(stringResource(R.string.tier_tight_long, phoneGb), modifier = Modifier.padding(top = 4.dp))
                        TierFit.SMALL -> Text(stringResource(R.string.tier_small_long, phoneGb), modifier = Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.error)
                        TierFit.FINE -> if (recommendedTier(t.pair, phoneGb)?.id == t.id) {
                            Text(stringResource(R.string.tier_recommended_long, phoneGb), modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    if (missing.size == 1) {
                        Text(stringResource(R.string.tier_have_one, (parts - missing.toSet()).first().name), modifier = Modifier.padding(top = 4.dp))
                    }
                    parts.forEach {
                        Text(stringResource(R.string.download_credit, it.credit), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            },
            confirmButton = {
                when {
                    missing.isNotEmpty() -> TextButton(onClick = { tierInfo = null; confirmTierNet = t }) { Text(stringResource(R.string.model_get)) }
                    !chosen -> TextButton(onClick = { tierInfo = null; selectTier(t) }) { Text(stringResource(R.string.tier_use)) }
                    else -> TextButton(onClick = { tierInfo = null }) { Text(stringResource(R.string.tier_close)) }
                }
            },
            dismissButton = {
                if (missing.isNotEmpty() || !chosen) {
                    TextButton(onClick = { tierInfo = null }) { Text(stringResource(R.string.model_cancel)) }
                }
            }
        )
    }

    // the internet question for a set: the files it still needs, asked once for both
    confirmTierNet?.let { t ->
        val missing = t.parts.filter { installed[it.file] == null }
        AlertDialog(
            onDismissRequest = { confirmTierNet = null },
            title = { Text(stringResource(R.string.net_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.net_body_files,
                        missing.joinToString(" and ") { "${it.name} (${downloadSizeLabel(it.sizeBytes)})" },
                        missing.mapNotNull { m -> m.url?.let { Uri.parse(it).host } }.distinct().joinToString(" and ")
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmTierNet = null
                    note = null
                    for (m in missing) {
                        try {
                            downloader.start(m)
                        } catch (e: Exception) {
                            note = context.getString(R.string.model_download_failed, m.name, e.localizedMessage ?: "")
                        }
                    }
                }) { Text(stringResource(R.string.net_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmTierNet = null }) { Text(stringResource(R.string.model_cancel)) }
            }
        )
    }
}

/** The Downloads page: every model file on the phone with its size, Remove behind a question, and the translators to get. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.downloads_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding).verticalScroll(rememberScrollState())) {
            ModelSettings(manage = true)
        }
    }
}

// A door on the welcome screen: what it is for, the pick for this phone, its size or progress, Get.
@Composable
private fun IntentCard(title: String, body: String, status: String?, action: String?, onAction: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(body, modifier = Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Text(
                    status ?: "", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.weight(1f)
                )
                if (action != null) FilledTonalButton(onClick = onAction) { Text(action) }
            }
        }
    }
}

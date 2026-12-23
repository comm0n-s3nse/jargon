package kaizo.co.WhisperVoiceKeyboard.ui.main

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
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
import kaizo.co.WhisperVoiceKeyboard.R
import kaizo.co.WhisperVoiceKeyboard.models.ACTIVE_MODEL_KEY
import kaizo.co.WhisperVoiceKeyboard.models.CATALOG
import kaizo.co.WhisperVoiceKeyboard.models.LANG_ID_FILE
import kaizo.co.WhisperVoiceKeyboard.models.CatalogModel
import kaizo.co.WhisperVoiceKeyboard.models.InterpreterTier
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
import kaizo.co.WhisperVoiceKeyboard.models.PAIR_EN_JA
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

/**
 * Which speech model the keyboard runs: the recommended ones (installed or downloadable), any the
 * user added by hand, the spoken language, and adding a file.
 */
@Composable
fun ModelSettings() {
    val context = LocalContext.current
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
    var confirmTierNet by remember { mutableStateOf<InterpreterTier?>(null) }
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
    val installed = (models + translators).associateBy { it.fileName }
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
    // the set the current choices amount to, if they amount to one
    val translatorInUse = translators.firstOrNull { it.id == translatorId } ?: store.translator(prefs)
    val currentTier = tierFor(active?.fileName, translatorInUse?.fileName, translateTo)

    // one tap sets all three: the speech model, the translator and "Write in"
    fun selectTier(t: InterpreterTier) {
        val ears = installed[catalogById(t.hearing).file] ?: return
        val words = installed[catalogById(t.translator).file] ?: return
        prefs.edit().putString(ACTIVE_MODEL_KEY, ears.id).putString(TRANSLATOR_KEY, words.id).putString(TRANSLATE_KEY, t.pair).apply()
        activeId = ears.id
        translatorId = words.id
        translateTo = t.pair
        note = context.getString(R.string.model_switch_note)
    }

    fun select(model: ModelEntry) {
        prefs.edit().putString(ACTIVE_MODEL_KEY, model.id).apply()
        activeId = model.id
        note = context.getString(R.string.model_switch_note)
    }

    fun selectTranslator(model: ModelEntry) {
        prefs.edit().putString(TRANSLATOR_KEY, model.id).apply()
        translatorId = model.id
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

    // the active model's section is where its language rows go
    val activeTranslates = active?.let { catalogFor(it.fileName)?.translates == true } == true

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
        // one recommended model, installed or not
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
                            if (supported) (if (c.recommendedOn(phoneGb)) stringResource(R.string.model_recommended) + " · " else "") + "${ramLabel(c.ramMb)} · ${c.summary}"
                            else stringResource(R.string.model_unsupported)
                        )
                    },
                    leadingContent = {
                        when {
                            translatorRow -> RadioButton(selected = entry.id == translatorId, onClick = null)
                            selectable -> RadioButton(selected = entry.id == active?.id, onClick = null)
                            else -> Icon(Icons.Outlined.Translate, null)
                        }
                    },
                    trailingContent = {
                        if (entry.builtIn) {
                            Text(stringResource(R.string.model_built_in), fontSize = 14.sp)
                        } else {
                            TextButton(onClick = { remove(entry) }, contentPadding = FlushEnd) { Text(stringResource(R.string.model_remove)) }
                        }
                    },
                    modifier = Modifier.clickable(enabled = supported && (selectable || translatorRow)) {
                        if (translatorRow) selectTranslator(entry) else select(entry)
                    }
                )
            } else {
                ListItem(
                    headlineContent = { Text(headline) },
                    supportingContent = {
                        Text(
                            rowText[c.id] ?: when {
                                !c.downloadable -> c.summary
                                !supported -> stringResource(R.string.model_unsupported)
                                else -> (if (c.recommendedOn(phoneGb)) stringResource(R.string.model_recommended) + " · " else "") + "${ramLabel(c.ramMb)} · ${c.summary}"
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

        header(R.string.model_header)
        CATALOG.filter { !it.translates && !it.hidden && !it.translator }.forEach { catalogRow(it) }

        // models added by hand that are not one of the recommended ones
        models.filter { catalogFor(it.fileName) == null }.forEach { model ->
            val supported = store.runnable(model)
            ListItem(
                headlineContent = { Text(model.label) },
                supportingContent = {
                    Text(
                        "${model.sizeBytes shr 20} MB · " + when {
                            !supported -> stringResource(R.string.model_unsupported)
                            model.engine == ModelEngine.PARAKEET_CPP -> stringResource(R.string.model_parakeet)
                            model.engine == ModelEngine.TRANSCRIBE_CPP ->
                                model.arch?.replaceFirstChar { it.uppercase() } ?: "GGUF"
                            model.englishOnly -> stringResource(R.string.model_english_only)
                            else -> stringResource(R.string.model_multilingual)
                        }
                    )
                },
                leadingContent = { RadioButton(selected = model.id == active?.id, onClick = null) },
                trailingContent = {
                    if (!model.builtIn) {
                        TextButton(onClick = { remove(model) }, contentPadding = FlushEnd) { Text(stringResource(R.string.model_remove)) }
                    }
                },
                modifier = Modifier.clickable(enabled = supported) { select(model) }
            )
        }

        // the language rows need a model to describe; none is installed on a fresh unbundled copy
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
                                translateTo.startsWith("pair:") -> stringResource(R.string.translate_pair_en_ja)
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
                                if (translatorInstalled) {
                                    // two people talking: whichever language is heard is written as the other
                                    DropdownMenuItem(text = { Text(stringResource(R.string.translate_pair_en_ja)) }, onClick = {
                                        // with one-language ears the detector decides which side each piece is;
                                        // a model that hears both sides (Cohere Transcribe) tells them apart itself
                                        if (!detectorInstalled && active?.hearsAll(listOf("en", "ja")) != true) confirm = detector
                                        translateTo = PAIR_EN_JA
                                        prefs.edit().putString(TRANSLATE_KEY, PAIR_EN_JA).apply()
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
        if (!activeTranslates) languageRows()

        // the models that write in a language you choose: Whisper's multilingual ones and Canary
        header(R.string.translation_header)
        CATALOG.filter { it.translates && !it.hidden }.forEach { catalogRow(it) }
        if (activeTranslates) languageRows()

        // Two models chosen as one, for talking across a pair: each pair's tiers, then the parts below
        @Composable
        fun tierRow(t: InterpreterTier) {
            val parts = t.parts
            val missing = parts.filter { installed[it.file] == null }
            val supported = CpuFeatures.supportsGguf()
            val progress = parts.firstNotNullOfOrNull { p -> rowText[p.id]?.let { "${p.name}: $it" } }
            // how it sits on this phone: the set steered to says so, a tight or too-big one warns
            val fit = t.fitOn(phoneGb)
            val recommended = fit == TierFit.FINE && recommendedTier(t.pair, phoneGb)?.id == t.id
            ListItem(
                headlineContent = { Text(t.name) },
                supportingContent = {
                    Column {
                        Text(
                            progress ?: when {
                                !supported -> stringResource(R.string.model_unsupported)
                                recommended -> "${stringResource(R.string.tier_recommended)} · ${ramLabel(t.ramMb)} · ${t.summary}"
                                else -> "${ramLabel(t.ramMb)} · ${t.summary}"
                            }
                        )
                        if (supported && progress == null && fit != TierFit.FINE) {
                            Text(
                                stringResource(if (fit == TierFit.TIGHT) R.string.tier_tight else R.string.tier_small, phoneGb),
                                color = if (fit == TierFit.SMALL) MaterialTheme.colorScheme.error else Color.Unspecified
                            )
                        }
                    }
                },
                leadingContent = {
                    if (missing.isEmpty()) RadioButton(selected = currentTier?.id == t.id, onClick = null)
                    else Icon(Icons.Outlined.Download, null)
                },
                trailingContent = {
                    if (supported) TextButton(onClick = { tierInfo = t }, contentPadding = FlushEnd) {
                        Text(stringResource(if (missing.isEmpty()) R.string.tier_about else R.string.model_get))
                    }
                },
                modifier = Modifier.clickable(enabled = supported) { if (missing.isEmpty()) selectTier(t) else tierInfo = t }
            )
        }

        TIERS.map { it.pair }.distinct().forEach { pair ->
            headerText(pairLabel(pair))
            Text(
                stringResource(R.string.pair_intro),
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
            )
            TIERS.filter { it.pair == pair }.forEach { tierRow(it) }
        }

        // the text model that translates what any speech model heard: "Write in" then works for every model
        header(R.string.translator_header)
        CATALOG.filter { it.translator }.forEach { catalogRow(it, selectable = false, translatorRow = true) }

        ListItem(
            headlineContent = { Text(stringResource(R.string.model_add)) },
            // slim on purpose: adding a file is for advanced use, and the details are in the dialog
            supportingContent = importProgress?.let { { Text(it) } },
            leadingContent = { Icon(Icons.Outlined.Add, null) },
            modifier = Modifier.clickable(enabled = importProgress == null) { confirmAdd = true }
        )
        note?.let { Text(it, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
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

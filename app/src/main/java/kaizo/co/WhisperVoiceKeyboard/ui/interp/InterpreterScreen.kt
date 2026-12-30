package kaizo.co.WhisperVoiceKeyboard.ui.interp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kaizo.co.WhisperVoiceKeyboard.R
import kaizo.co.WhisperVoiceKeyboard.models.languageName
import kaizo.co.WhisperVoiceKeyboard.models.pairLabel
import kaizo.co.WhisperVoiceKeyboard.translate.Voice
import kaizo.co.WhisperVoiceKeyboard.ui.interp.InterpreterSession.Side
import kaizo.co.WhisperVoiceKeyboard.ui.interp.InterpreterSession.Turn
import kotlinx.coroutines.delay

/**
 * The Interpreter: one screen for talking across a language pair. What was heard shows first, then
 * the translation lands, large. Face to face splits the screen in two, the far half turned round,
 * each with its own microphone. The corner opens Jargon's settings; the system's back leaves. The
 * title opens a chooser of the installed sets; a held text is copied.
 */
@Composable
fun InterpreterScreen(s: InterpreterSession, onSettings: () -> Unit) {
    var showSets by remember { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            val problem = s.problem
            when {
                problem != null -> Problem(problem, onSettings, onRetry = s::load)
                s.faceToFace -> FaceToFace(s, onSets = { showSets = true })
                else -> OneScreen(s, onSettings, onSets = { showSets = true })
            }
            s.notice?.let { text ->
                // about as long as it takes to read: 0.8 s plus 40 ms a character, 1.2 to 3.5 s
                LaunchedEffect(text) { delay((800 + 40L * text.length).coerceIn(1200, 3500)); s.clearNotice() }
                Text(
                    text,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp, start = 24.dp, end = 24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
    if (showSets) SetChooser(s, onSettings = { showSets = false; onSettings() }, onClose = { showSets = false })
}

// The installed sets, the one in use marked; a tap switches the three settings and reloads the models.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SetChooser(s: InterpreterSession, onSettings: () -> Unit, onClose: () -> Unit) {
    val sets = remember { s.installedSets() }
    val current = remember { s.currentSet() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.interp_sets_title)) },
        text = {
            Column {
                sets.forEach { t ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(onClick = { onClose(); if (current?.id != t.id) s.useSet(t) })
                            .padding(vertical = 8.dp)
                    ) {
                        RadioButton(selected = current?.id == t.id, onClick = null)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text("${pairLabel(t.pair)} · ${t.name}", fontWeight = FontWeight.SemiBold)
                            Text(t.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (sets.isEmpty()) Text(stringResource(R.string.interp_needs_set))
            }
        },
        confirmButton = { TextButton(onClick = onSettings) { Text(stringResource(R.string.interp_sets_more)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.tier_close)) } },
    )
}

@Composable
private fun SettingsCorner(onSettings: () -> Unit) {
    IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, stringResource(R.string.interp_settings_cd)) }
}

@Composable
private fun Problem(problem: String, onSettings: () -> Unit, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        SettingsCorner(onSettings)
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.interp_title), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Text(problem, fontSize = 18.sp, lineHeight = 26.sp)
        Spacer(Modifier.height(24.dp))
        Row {
            TextButton(onClick = onSettings) { Text(stringResource(R.string.interp_open_settings)) }
            TextButton(onClick = onRetry) { Text(stringResource(R.string.interp_try_again)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OneScreen(s: InterpreterSession, onSettings: () -> Unit, onSets: () -> Unit) {
    val pair = s.pair
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsCorner(onSettings)
            // the title is the pair in use; a tap or a hold offers the other installed sets
            Text(
                pair?.let { pairLabel(it.code) } ?: stringResource(R.string.interp_title),
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(onClick = onSets, onLongClick = onSets)
                    .padding(vertical = 8.dp)
            )
            // a labelled button: curved arrows read as "swap direction", which this is not
            TextButton(onClick = { s.faceToFace = true }, enabled = s.ready) {
                Icon(Icons.Outlined.Groups, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.interp_face))
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val turn = s.turn
            if (turn == null) {
                Text(
                    stringResource(R.string.interp_hint),
                    fontSize = 20.sp, lineHeight = 30.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(16.dp)
                )
            } else {
                TurnView(s, turn, Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
            }
        }
        Text(
            s.status ?: if (s.listening) stringResource(R.string.interp_listening) else "",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp)
        )
        Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
            MicButton(listening = s.listening, level = s.level, enabled = s.ready && !s.busy, size = 96.dp) { s.toggle(Side.ME) }
        }
    }
}

/** A held text goes to the clipboard; Android 13 and later show their own "Copied", earlier ones get ours. */
@Composable
private fun rememberCopy(s: InterpreterSession): (String) -> Unit {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val copied = stringResource(R.string.interp_copied)
    return { text ->
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Jargon", text))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) s.say(copied)
        } catch (_: Exception) {
        }
    }
}

// What was heard, small, then the translation large with a flash as it lands; Scrap, Fix, read aloud.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TurnView(s: InterpreterSession, turn: Turn, modifier: Modifier) {
    var fixing by remember(turn.id) { mutableStateOf(false) }
    var edited by remember(turn.id) { mutableStateOf(turn.heard) }
    val copy = rememberCopy(s)
    Column(modifier) {
        Text(
            languageName(turn.heardLang ?: ""),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (fixing) {
            OutlinedTextField(
                value = edited, onValueChange = { edited = it },
                modifier = Modifier.fillMaxWidth(), minLines = 2
            )
            Row {
                TextButton(onClick = { fixing = false; s.retranslate(edited) }) { Text(stringResource(R.string.interp_retranslate)) }
                TextButton(onClick = { fixing = false }) { Text(stringResource(R.string.model_cancel)) }
            }
        } else {
            Text(
                turn.heard, fontSize = 20.sp, lineHeight = 28.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { copy(turn.heard) })
            )
        }
        Spacer(Modifier.height(16.dp))
        turn.target?.let { target ->
            Text(
                languageName(target),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Landing(turn, s.status, big = 34.sp, onHold = copy)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val translation = turn.translation
            val target = turn.target
            SpeakButton(enabled = translation != null && target != null) { if (translation != null && target != null) s.speak(translation, target) }
            TextButton(onClick = s::scrap) { Text(stringResource(R.string.interp_scrap)) }
            TextButton(onClick = { fixing = true }, enabled = !s.busy) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.interp_fix))
            }
        }
    }
}

// The translation in large type. While it is on its way the box holds the status line; when it lands
// the border flashes the accent colour and fades, so the eye is drawn at the right moment. Held, it is copied.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Landing(turn: Turn, status: String?, big: TextUnit, onHold: (String) -> Unit) {
    val flash = remember { Animatable(0f) }
    LaunchedEffect(turn.id, turn.translation != null) {
        if (turn.translation != null) {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(1100))
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    val text = turn.translation
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(3.dp, accent.copy(alpha = flash.value), RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.12f + 0.3f * flash.value))
            .combinedClickable(onClick = {}, onLongClick = { text?.let(onHold) })
            .padding(16.dp)
    ) {
        if (text != null) {
            Text(text, fontSize = big, lineHeight = big * 1.25f, fontWeight = FontWeight.Medium)
        } else {
            Text(status ?: "…", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A speaker that reads the translation; while the voice talks it is a stop button instead. */
@Composable
private fun SpeakButton(enabled: Boolean, onSpeak: () -> Unit) {
    if (Voice.speaking) {
        IconButton(onClick = Voice::stop) { Icon(Icons.Outlined.StopCircle, stringResource(R.string.interp_stop_speaking), tint = MaterialTheme.colorScheme.error) }
    } else {
        IconButton(onClick = onSpeak, enabled = enabled) { Icon(Icons.Outlined.VolumeUp, stringResource(R.string.interp_speak)) }
    }
}

@Composable
private fun MicButton(listening: Boolean, level: Float, enabled: Boolean, size: Dp, onClick: () -> Unit) {
    val color = if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val ring by animateFloatAsState(if (listening) 1.08f + level * 0.4f else 1f, label = "ring")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size * 1.5f)) {
        if (listening) Box(Modifier.size(size * ring).clip(CircleShape).background(color.copy(alpha = 0.22f)))
        FilledIconButton(
            onClick = onClick, enabled = enabled, modifier = Modifier.size(size),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = color)
        ) {
            Icon(
                if (listening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                stringResource(if (listening) R.string.interp_stop else R.string.interp_tap_to_talk),
                Modifier.size(size / 2)
            )
        }
    }
}

// Two halves, the far one turned round for the person opposite, each with its own microphone. The
// half that is listening glows at its edge with the voice. A translation is read out for the half it lands on.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FaceToFace(s: InterpreterSession, onSets: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().rotate(180f)) { Half(s, lang = s.theirSide, side = Side.THEM) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                s.pair?.let { pairLabel(it.code) } ?: "",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(onClick = onSets, onLongClick = onSets)
                    .padding(8.dp)
            )
            TextButton(onClick = { s.faceToFace = false }) { Text(stringResource(R.string.interp_face_done)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { Half(s, lang = s.mySide, side = Side.ME) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Half(s: InterpreterSession, lang: String, side: Side) {
    val active = s.listening && s.activeSide == side
    val glow by animateFloatAsState(if (active) 0.45f + s.level * 0.55f else 0f, label = "glow")
    val shape = RoundedCornerShape(28.dp)
    val copy = rememberCopy(s)
    Column(
        Modifier
            .fillMaxSize()
            .padding(10.dp)
            .border(4.dp, MaterialTheme.colorScheme.primary.copy(alpha = glow), shape)
            .padding(16.dp)
    ) {
        Text(languageName(lang), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            val turn = s.turn
            when {
                turn == null -> Text(
                    stringResource(R.string.interp_hint_half), fontSize = 20.sp, lineHeight = 28.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center)
                )
                // this side spoke: what was heard, to check, while the other side gets the translation
                turn.heardLang == lang -> Column {
                    Text(stringResource(R.string.interp_you_said), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        turn.heard, fontSize = 22.sp, lineHeight = 30.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { copy(turn.heard) })
                    )
                }
                else -> Landing(turn, s.status, big = 30.sp, onHold = copy)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            val turn = s.turn
            val readable = turn?.translation?.takeIf { turn.target == lang }
            MicButton(
                listening = active, level = s.level,
                enabled = s.ready && !s.busy && (!s.listening || active), size = 72.dp
            ) { s.toggle(side) }
            if (readable != null) SpeakButton(enabled = true) { s.speak(readable, lang) }
        }
    }
}

package kaizo.co.WhisperVoiceKeyboard.ui.interp

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kaizo.co.WhisperVoiceKeyboard.R
import kaizo.co.WhisperVoiceKeyboard.models.languageName
import kaizo.co.WhisperVoiceKeyboard.models.pairLabel
import kaizo.co.WhisperVoiceKeyboard.ui.interp.InterpreterSession.Side
import kaizo.co.WhisperVoiceKeyboard.ui.interp.InterpreterSession.Turn
import kotlinx.coroutines.delay

/**
 * The Interpreter: one screen for talking across a language pair. What was heard shows first, then
 * the translation lands, large. Face to face splits the screen in two, the far half turned round,
 * each with its own microphone.
 */
@Composable
fun InterpreterScreen(s: InterpreterSession, onBack: () -> Unit, onSettings: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            val problem = s.problem
            when {
                problem != null -> Problem(problem, onBack, onSettings, onRetry = s::load)
                s.faceToFace -> FaceToFace(s)
                else -> OneScreen(s, onBack)
            }
            s.notice?.let { text ->
                LaunchedEffect(text) { delay(3500); s.clearNotice() }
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
}

@Composable
private fun Problem(problem: String, onBack: () -> Unit, onSettings: () -> Unit, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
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

@Composable
private fun OneScreen(s: InterpreterSession, onBack: () -> Unit) {
    val pair = s.pair
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
            Text(
                pair?.let { pairLabel(it.code) } ?: stringResource(R.string.interp_title),
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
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

// What was heard, small, then the translation large with a flash as it lands; Scrap, Fix, read aloud.
@Composable
private fun TurnView(s: InterpreterSession, turn: Turn, modifier: Modifier) {
    var fixing by remember(turn.id) { mutableStateOf(false) }
    var edited by remember(turn.id) { mutableStateOf(turn.heard) }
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
            Text(turn.heard, fontSize = 20.sp, lineHeight = 28.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        turn.target?.let { target ->
            Text(
                languageName(target),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Landing(turn, s.status, big = 34.sp)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val translation = turn.translation
            val target = turn.target
            IconButton(onClick = { if (translation != null && target != null) s.speak(translation, target) }, enabled = translation != null && target != null) {
                Icon(Icons.Outlined.VolumeUp, stringResource(R.string.interp_speak))
            }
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
// the border flashes the accent colour and fades, so the eye is drawn at the right moment.
@Composable
private fun Landing(turn: Turn, status: String?, big: androidx.compose.ui.unit.TextUnit) {
    val flash = remember { Animatable(0f) }
    LaunchedEffect(turn.id, turn.translation != null) {
        if (turn.translation != null) {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(1100))
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(3.dp, accent.copy(alpha = flash.value), RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.12f + 0.3f * flash.value))
            .padding(16.dp)
    ) {
        val text = turn.translation
        if (text != null) {
            Text(text, fontSize = big, lineHeight = big * 1.25f, fontWeight = FontWeight.Medium)
        } else {
            Text(status ?: "…", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
@Composable
private fun FaceToFace(s: InterpreterSession) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().rotate(180f)) { Half(s, lang = s.theirSide, side = Side.THEM) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                s.pair?.let { pairLabel(it.code) } ?: "",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { s.faceToFace = false }) { Text(stringResource(R.string.interp_face_done)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { Half(s, lang = s.mySide, side = Side.ME) }
    }
}

@Composable
private fun Half(s: InterpreterSession, lang: String, side: Side) {
    val active = s.listening && s.activeSide == side
    val glow by animateFloatAsState(if (active) 0.45f + s.level * 0.55f else 0f, label = "glow")
    val shape = RoundedCornerShape(28.dp)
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
                    Text(turn.heard, fontSize = 22.sp, lineHeight = 30.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> Landing(turn, s.status, big = 30.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            val turn = s.turn
            val readable = turn?.translation?.takeIf { turn.target == lang }
            MicButton(
                listening = active, level = s.level,
                enabled = s.ready && !s.busy && (!s.listening || active), size = 72.dp
            ) { s.toggle(side) }
            if (readable != null) {
                IconButton(onClick = { s.speak(readable, lang) }) { Icon(Icons.Outlined.VolumeUp, stringResource(R.string.interp_speak)) }
            }
        }
    }
}

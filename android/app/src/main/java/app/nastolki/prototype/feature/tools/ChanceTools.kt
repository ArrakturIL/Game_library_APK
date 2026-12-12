package app.nastolki.prototype.feature.tools

import app.nastolki.prototype.data.party.assignTeams
import app.nastolki.prototype.data.party.flipSand
import app.nastolki.prototype.data.party.partyColors
import app.nastolki.prototype.data.party.randomOrder
import app.nastolki.prototype.data.party.remainingSand
import app.nastolki.prototype.data.party.sandClock
import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.*

@Composable
internal fun ImageMeeple(color: Color, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.room_meeple_blank), null, modifier,
        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(color, androidx.compose.ui.graphics.BlendMode.Modulate))
}

@Composable
internal fun GlassPartyTool(back: () -> Unit) {
    val local = LocalContext.current
    val view = LocalView.current
    val prefs = remember(local) { local.getSharedPreferences("nastolki-party-effects", 0) }
    val scope = rememberCoroutineScope()
    var total by rememberSaveable { mutableLongStateOf(prefs.getLong("glass", 60_000L)) }
    var left by rememberSaveable { mutableLongStateOf(0L) }
    var end by rememberSaveable { mutableLongStateOf(0L) }
    var ring by rememberSaveable { mutableStateOf(false) }
    var flipping by remember { mutableStateOf(false) }
    var reversed by rememberSaveable { mutableStateOf(false) }
    val angle = remember { Animatable(if (reversed) 180f else 0f) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableStateOf("") }
    val sound = remember(local) { PartySound(local, R.raw.party_sand_end) }
    DisposableEffect(sound) { onDispose { sound.release() } }
    val sand = remember(local) { SandRenderer(local.resources) }
    val settle = remember { Animatable(1f) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(end) {
        if (end == 0L) return@LaunchedEffect
        while (true) {
            left = remainingSand(end, SystemClock.elapsedRealtime())
            if (left == 0L) {
                end = 0L; ring = true
                sound.play(.32f)
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                break
            }
            delay(40)
        }
    }
    fun choose(time: Long) {
        if (flipping) return
        total = time; left = 0L; end = 0L; ring = false
        prefs.edit().putLong("glass", time).apply()
    }
    val turn = {
        if (!flipping) {
            val old = if (end == 0L) left else remainingSand(end, SystemClock.elapsedRealtime())
            end = 0L; flipping = true; ring = false
            scope.launch {
                angle.animateTo(angle.value + 180f, spring(dampingRatio = .78f, stiffness = 170f))
                reversed = !reversed
                left = flipSand(total, old)
                end = if (left > 0) SystemClock.elapsedRealtime() + left else 0L
                flipping = false
                settle.snapTo(0f)
                launch { settle.animateTo(1f, tween(700)) }
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }
    PartyShell("Песочные часы", back) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val h = (maxHeight - 8.dp).coerceAtMost(440.dp)
            Box(Modifier.size(h * (246f / 500f), h)
                .graphicsLayer { rotationZ = angle.value }
                .semantics { contentDescription = "Перевернуть часы" }.clickable(role = Role.Button, onClick = turn)) {
                PartyArt(R.drawable.play_hourglass_empty, Modifier.matchParentSize(), androidx.compose.ui.layout.ContentScale.FillBounds)
                val level = left.toFloat() / total.coerceAtLeast(1L)
                val frame = SandFrame(level, reversed, end != 0L, angle.value, settle.value)
                val current by rememberUpdatedState(frame)
                // Frames only while sand runs or grains are still in the air.
                LaunchedEffect(end != 0L) {
                    var last = 0L
                    while (current.running || sand.busy) withFrameNanos { now ->
                        if (last != 0L) sand.step(((now - last) / 1e9f).coerceAtMost(.05f), current)
                        last = now; tick = now
                    }
                }
                Canvas(Modifier.matchParentSize()) {
                    tick
                    sand.draw(this, frame)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PartyText(sandClock(if (end != 0L || ring) left else if (left > 0) left else total), 34, face = "kurale_regular")
            if (end != 0L || ring) PartyButton("Сброс", selected = true) { choose(total) }
        }
        PartyText(if (end != 0L) "Тап — перевернуть" else if (ring) "Время! Тап — заново" else "Тап по часам — пуск", 17)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(30L, 60L, 120L, 180L).forEach { s ->
                PartyButton(if (s < 60) "$s с" else "${s / 60} мин", selected = total == s * 1000) { choose(s * 1000) }
            }
            PartyButton("Своё", selected = total !in listOf(30_000L, 60_000L, 120_000L, 180_000L)) { custom = true }
        }
    }
    if (custom) AlertDialog(onDismissRequest = { custom = false }, title = { Text("Минуты") },
        text = { OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(2) }, label = { Text("Минуты") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true) },
        confirmButton = { TextButton(onClick = { minutes.toLongOrNull()?.takeIf { it in 1..99 }?.let { choose(it * 60_000L); custom = false } }) { Text("Готово") } },
        dismissButton = { TextButton(onClick = { custom = false }) { Text("Отмена") } })
}

@Composable
internal fun DicePartyTool(back: () -> Unit) {
    val local = LocalContext.current
    val view = LocalView.current
    val pref = remember(local) { local.getSharedPreferences("nastolki-party-effects", 0) }
    var count by rememberSaveable { mutableIntStateOf(pref.getInt("diceCount", 2).coerceIn(1, 6)) }
    var settled by remember { mutableStateOf(true) }
    val world = remember { DiceWorld().apply { setCount(count); layOut() } }
    val dice = remember { DiceView() }
    var values by remember { mutableStateOf(world.values()) }
    var tick by remember { mutableLongStateOf(0L) }
    var lastKnock by remember { mutableLongStateOf(0L) }
    val sound = remember(local) { PartySound(local, R.raw.party_dice_felt) }
    DisposableEffect(sound) { onDispose { sound.release() } }
    var serial by remember { mutableIntStateOf(0) }
    // Frames only while the dice move: an endless frame loop would also keep tests from ever going idle.
    LaunchedEffect(serial) {
        if (serial == 0) return@LaunchedEffect
        var last = 0L
        while (world.rolling) withFrameNanos { now ->
            if (last != 0L) {
                val result = world.step(((now - last) / 1e9f).coerceAtMost(.05f))
                val knock = world.knock.also { world.knock = 0f }
                if (knock > 2.5f && now - lastKnock > 60_000_000L) {
                    lastKnock = now
                    sound.play((knock / 14f).coerceIn(.12f, .6f), .95f + (knock % 1f) * .1f)
                    if (knock > 6f) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                if (result != null) { values = result; settled = true }
            }
            last = now; tick = now
        }
    }
    val roll = { settled = false; world.throwDice(count); serial++ }
    fun change(next: Int) {
        count = next.coerceIn(1, 6); pref.edit().putInt("diceCount", count).apply(); roll()
    }
    PartyShell("Кубики", back) {
        Box(Modifier.fillMaxWidth().weight(1f).semantics { contentDescription = "Бросить" }
            .clickable(role = Role.Button) { roll() }) {
            Canvas(Modifier.matchParentSize()) {
                tick
                dice.resize(world, size.width, size.height)
                dice.draw(this, world)
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (settled) Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                    PartyArt(R.drawable.room_medal, Modifier.matchParentSize())
                    PartyText(values.sum().toString(), 26, color = partyInk, face = "kurale_regular")
                }
                PartyText("Тап по сукну — бросить", 17)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PartyButton("−", Modifier.semantics { contentDescription = "Меньше кубиков" }, enabled = count > 1) { change(count - 1) }
            PartyText("$count ${if (count == 1) "кубик" else if (count < 5) "кубика" else "кубиков"}", 19, Modifier.width(110.dp))
            PartyButton("+", Modifier.semantics { contentDescription = "Больше кубиков" }, enabled = count < 6) { change(count + 1) }
        }
    }
}

private class PartySound(private val context: Context, raw: Int) {
    private val ready = AtomicBoolean()
    private val pool = SoundPool.Builder().setMaxStreams(2)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val id: Int

    init {
        pool.setOnLoadCompleteListener { _, _, status -> ready.set(status == 0) }
        id = pool.load(context, raw, 1)
    }

    fun play(volume: Float, rate: Float = 1f) {
        if (ready.get() && context.getSharedPreferences("room_accessibility", 0).getBoolean("sound", true)) {
            pool.play(id, volume, volume, 1, 0, rate)
        }
    }

    fun release() = pool.release()
}

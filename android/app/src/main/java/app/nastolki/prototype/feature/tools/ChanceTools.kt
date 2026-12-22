package app.nastolki.prototype.feature.tools

import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.Sfx
import app.nastolki.prototype.ui.Feel
import app.nastolki.prototype.ui.feel
import app.nastolki.prototype.ui.rememberRoomSfx
import app.nastolki.prototype.data.party.assignTeams
import app.nastolki.prototype.data.party.flipSand
import app.nastolki.prototype.data.party.partyColors
import app.nastolki.prototype.data.party.randomOrder
import app.nastolki.prototype.data.party.remainingSand
import app.nastolki.prototype.data.party.sandClock
import android.os.SystemClock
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
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    val sfx = rememberRoomSfx()
    val sand = remember(local) { SandRenderer(local.resources) }
    val settle = remember { Animatable(1f) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(end) {
        if (end == 0L) return@LaunchedEffect
        val until = end
        while (true) {
            // The glass was turned or the time changed since the last look: that is not «Время!».
            if (end != until) break
            left = remainingSand(until, SystemClock.elapsedRealtime())
            if (left == 0L) {
                end = 0L; ring = true
                sfx.play(Sfx.SAND_END, .32f)
                view.feel(Feel.HEAVY)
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
            view.feel(Feel.TICK)
            scope.launch {
                angle.animateTo(angle.value + 180f, spring(dampingRatio = .78f, stiffness = 170f))
                reversed = !reversed
                left = flipSand(total, old)
                end = if (left > 0) SystemClock.elapsedRealtime() + left else 0L
                flipping = false
                settle.snapTo(0f)
                launch { settle.animateTo(1f, tween(700)) }
                // The wooden frame lands on the felt: a soft knock and a firm tap.
                sfx.play(Sfx.KNOCK, .42f, .9f)
                view.feel(Feel.CONFIRM)
            }
        }
    }
    PartyShell("Песочные часы", back) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val h = (maxHeight - 8.dp).coerceAtMost(440.dp)
            Box(Modifier.size(h * (GLASS_W / GLASS_H), h)
                .graphicsLayer { rotationZ = angle.value }
                .semantics { contentDescription = "Перевернуть часы" }.paperPress(onClick = turn)) {
                PartyArt(R.drawable.play_hourglass_empty, Modifier.matchParentSize(), androidx.compose.ui.layout.ContentScale.FillBounds)
                val level = left.toFloat() / total.coerceAtLeast(1L)
                val frame = SandFrame(level, reversed, end != 0L, angle.value, settle.value)
                val current by rememberUpdatedState(frame)
                // Frames only while sand runs or grains are still in the air.
                LaunchedEffect(end != 0L, flipping) {
                    var last = 0L
                    sand.wake()
                    while (current.running || flipping || sand.busy) withFrameNanos { now ->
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
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PartyButton("−10", Modifier.semantics { contentDescription = "Меньше на 10 секунд" }) { choose(maxOf(10_000L, total - 10_000L)) }
            PartyButton("+10", Modifier.semantics { contentDescription = "Больше на 10 секунд" }) { choose(minOf(3_600_000L, total + 10_000L)) }
        }
    }
}

@Composable
internal fun DicePartyTool(back: () -> Unit) {
    val local = LocalContext.current
    val view = LocalView.current
    val pref = remember(local) { local.getSharedPreferences("nastolki-party-effects", 0) }
    var count by rememberSaveable { mutableIntStateOf(pref.getInt("diceCount", 2).coerceIn(1, 6)) }
    var settled by remember { mutableStateOf(true) }
    val world = remember { DiceWorld().apply { setCount(count); layOut() } }
    var style by remember { mutableStateOf(DiceStyle.entries.getOrElse(pref.getInt("diceStyle", 0)) { DiceStyle.RUBY }) }
    // The material is painted once per style off the main thread; the old dice stay until the new ones are ready.
    var dice by remember { mutableStateOf(DiceView.cached(style) ?: DiceView.make(style)) }
    LaunchedEffect(style) { dice = withContext(Dispatchers.Default) { DiceView.make(style) } }
    var values by remember { mutableStateOf(world.values()) }
    var tick by remember { mutableLongStateOf(0L) }
    val sounds = rememberDiceSounds()
    var serial by remember { mutableIntStateOf(0) }
    // Frames only while the dice move: an endless frame loop would also keep tests from ever going idle.
    LaunchedEffect(serial) {
        if (serial == 0) return@LaunchedEffect
        var last = 0L
        while (world.rolling) withFrameNanos { now ->
            if (last != 0L) {
                val result = world.step(((now - last) / 1e9f).coerceAtMost(.05f))
                if (sounds.play(world, now) > 6f) view.feel(Feel.TICK)
                if (result != null) { values = result; settled = true; view.feel(Feel.CONFIRM) }
            }
            last = now; tick = now
        }
    }
    val roll = {
        sounds.toss()
        settled = false; world.throwDice(count); serial++
    }
    fun change(next: Int) {
        count = next.coerceIn(1, 6); pref.edit().putInt("diceCount", count).apply(); roll()
    }
    PartyShell("Кубики", back) {
        Box(Modifier.fillMaxWidth().weight(1f).semantics { contentDescription = "Бросить" }
            .paperPress { roll() }) {
            Canvas(Modifier.matchParentSize()) {
                tick
                dice.resize(world, size.width, size.height)
                dice.draw(this, world)
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (settled) Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                    ReliefArt(Relief.MEDAL, Modifier.matchParentSize())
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
        DiceStylePicker(style) { style = it; pref.edit().putInt("diceStyle", it.ordinal).apply(); roll() }
    }
}

/** Which dice to throw: four gems on the felt edge, the chosen one glows (owner, 12.12: not plain white dice). */
@Composable
private fun DiceStylePicker(current: DiceStyle, pick: (DiceStyle) -> Unit) {
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        DiceStyle.entries.forEach { s ->
            val on = s == current
            val base = Color(s.swatch)
            Box(Modifier.size(34.dp).semantics { contentDescription = "Кубики: ${s.title}" }
                .paperPress { if (!on) pick(s) }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val r = size.minDimension / 2
                    if (on) drawCircle(Brush.radialGradient(listOf(Color(0x99FFD978), Color.Transparent), center, r * 1.25f), r * 1.25f)
                    drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE3A3), Color(0xFF9C6A1C)), Offset.Zero, Offset(size.width, size.height)), r * .92f)
                    drawCircle(Brush.radialGradient(listOf(base.copy(alpha = 1f).let { lerpColor(it, Color.White, .35f) }, base,
                        lerpColor(base, Color.Black, .45f)), Offset(center.x - r * .25f, center.y - r * .3f), r), r * .74f)
                    drawCircle(Color(0x66FFFFFF), r * .16f, Offset(center.x - r * .3f, center.y - r * .32f))
                }
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k)

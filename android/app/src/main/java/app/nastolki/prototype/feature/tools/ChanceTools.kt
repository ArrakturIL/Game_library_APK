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

private enum class PickMode(val option: String, val title: String) {
    FIRST("Первый", "Кто ходит первым?"), ORDER("Порядок", "Порядок хода"), TEAMS("Команды", "Делимся на команды"),
}
private data class Finger(val id: Long, val location: Offset)

@Composable
internal fun FirstPlayerTool(back: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(PickMode.FIRST) }
    var teamCount by rememberSaveable { mutableIntStateOf(2) }
    var fingers by remember { mutableStateOf(emptyList<Finger>()) }
    var active by remember { mutableStateOf(emptyList<Finger>()) }
    var result by remember { mutableStateOf(emptyList<Int>()) }
    var armed by remember { mutableStateOf(false) }
    var light by remember { mutableIntStateOf(-1) }
    val random = remember { SecureRandom() }
    val view = LocalView.current
    val identities = fingers.map(Finger::id)
    val reset: () -> Unit = { armed = false; active = emptyList(); fingers = emptyList(); result = emptyList(); light = -1 }

    // Motion does not restart the arming timer; only an actual change in number of fingers does.
    LaunchedEffect(identities, mode, teamCount) {
        if (identities.size < 2 || armed) return@LaunchedEffect
        delay(1500)
        active = fingers
        val count = active.size
        if (count < 2) return@LaunchedEffect
        armed = true
        val selection = if (mode == PickMode.TEAMS) assignTeams(count, teamCount, random) else randomOrder(count, random)
        val winner = selection.first()
        repeat(12 + winner) { frame ->
            light = (frame - 11 + count * 12) % count
            delay(38L + frame * 11L)
        }
        result = selection
        light = if (mode == PickMode.TEAMS) -1 else winner
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    PartyShell(mode.title, back) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PickMode.entries.forEach { item ->
                PartyButton(item.option + if (item == PickMode.TEAMS && mode == item) " ×$teamCount" else "",
                    selected = mode == item) {
                    if (item == PickMode.TEAMS && mode == item) teamCount = if (teamCount == 4) 2 else teamCount + 1
                    mode = item
                    reset()
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().pointerInput(armed) {
            if (!armed) awaitEachGesture {
                do {
                    val e = awaitPointerEvent()
                    fingers = e.changes.filter { it.pressed }.take(10).map { Finger(it.id.value, it.position) }
                    e.changes.forEach { it.consume() }
                } while (e.changes.any { it.pressed })
            }
        }) {
            val visible = if (armed) active else fingers
            visible.forEachIndexed { index, f ->
                val team = result.getOrNull(index)?.takeIf { mode == PickMode.TEAMS }
                val color = Color(android.graphics.Color.parseColor(partyColors[(team ?: index) % partyColors.size]))
                val selected = light == index
                val fade = if (result.isNotEmpty() && mode == PickMode.FIRST && !selected) .34f else 1f
                Box(Modifier.offset { IntOffset(f.location.x.roundToInt() - 33.dp.roundToPx(), f.location.y.roundToInt() - 75.dp.roundToPx()) }.size(66.dp, 90.dp).alpha(fade),
                    contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.size(56.dp).border(if (selected) 3.dp else 2.dp, color, CircleShape))
                    ImageMeeple(color, Modifier.align(Alignment.TopCenter).size(if (selected) 65.dp else 58.dp))
                    if (result.isNotEmpty() && mode == PickMode.ORDER) {
                        Box(Modifier.align(Alignment.TopCenter).size(30.dp), contentAlignment = Alignment.Center) {
                            PartyArt(R.drawable.room_medal, Modifier.matchParentSize())
                            PartyText((result.indexOf(index) + 1).toString(), 15, color = partyInk, face = "kurale_regular")
                        }
                    }
                    if (selected && mode == PickMode.FIRST && result.isNotEmpty()) {
                        PartyArt(R.drawable.play_first_token, Modifier.size(38.dp).align(Alignment.BottomCenter))
                    }
                }
            }
        }
        PartyText(when {
            result.isNotEmpty() -> when(mode) { PickMode.FIRST -> "Первый выбран!"; PickMode.ORDER -> "Порядок хода"; PickMode.TEAMS -> "Команды готовы!" }
            armed -> "Выбираем…"
            fingers.isEmpty() -> "Все кладут по пальцу на сукно"
            fingers.size == 1 -> "Ждём остальных…"
            else -> "Держите пальцы…"
        }, 21)
        if (result.isNotEmpty()) PartyButton("Ещё раз", Modifier.width(200.dp).height(56.dp), red = true, click = reset)
        else Spacer(Modifier.height(56.dp))
    }
}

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
                LaunchedEffect(Unit) {
                    var last = 0L
                    while (true) withFrameNanos { now ->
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
    var serial by remember { mutableIntStateOf(0) }
    var settled by remember { mutableStateOf(false) }
    val random = remember { SecureRandom() }
    var values by remember { mutableStateOf(List(count) { 1 + (it * 3 + 1) % 6 }) }
    val progress = remember { Animatable(1f) }
    val sound = remember(local) { PartySound(local, R.raw.party_dice_felt) }
    DisposableEffect(sound) { onDispose { sound.release() } }
    LaunchedEffect(serial) {
        if (serial == 0) return@LaunchedEffect
        settled = false
        values = List(count) { random.nextInt(6) + 1 }
        progress.snapTo(0f)
        var previousHit = 0
        progress.animateTo(1f, tween(820, easing = LinearEasing)) {
            val hit = (value * 3f + .001f).toInt().coerceIn(0, 3)
            if (hit > previousHit) {
                previousHit = hit
                sound.play(.51f - hit * .09f, 1f + hit * .025f)
                if (hit == 1 || hit == 3) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
        settled = true
    }
    fun change(next: Int) {
        count = next.coerceIn(1, 6); pref.edit().putInt("diceCount", count).apply(); serial++
    }
    PartyShell("Кубики", back) {
        Box(Modifier.fillMaxWidth().weight(1f).semantics { contentDescription = "Бросить" }
            .clickable(role = Role.Button) { serial++ }) {
            Canvas(Modifier.matchParentSize()) {
                values.forEachIndexed { i, die ->
                    val col = if (values.size == 1) .5f else if (values.size == 2) .32f + i * .36f else .18f + (i % 3) * .32f
                    val row = if (values.size > 3) .34f + (i / 3) * .23f else .46f
                    val edge = (size.width * if (values.size < 3) .13f else .088f).coerceAtMost(68.dp.toPx())
                    val t = progress.value
                    val bounce = abs(sin(t * PI.toFloat() * 3f)) * (1f - t) * size.height * .14f
                    val x = size.width * col + (1f - t) * size.width * (.10f - i * .03f)
                    val y = size.height * row - bounce
                    val scale = 1f - .20f * (1f - t)
                    drawOval(Color(0x44000000), Offset(x - edge, size.height * row + edge * .50f),
                        androidx.compose.ui.geometry.Size(edge * 2, edge * .55f))
                    drawDie(die, Offset(x, y), edge * scale, t, i)
                }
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

private data class Vertex(val x: Float, val y: Float, val z: Float)
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDie(value: Int, center: Offset, edge: Float, t: Float, ordinal: Int) {
    val a = (1 - t) * (6.283f * (1 + ordinal % 2)) + .36f
    val b = (1 - t) * 6.283f + .33f
    fun turned(x: Float, y: Float, z: Float): Vertex {
        val xx = x * cos(a) + z * sin(a)
        val zz = -x * sin(a) + z * cos(a)
        return Vertex(xx, y * cos(b) - zz * sin(b), y * sin(b) + zz * cos(b))
    }
    fun projected(p: Vertex): Offset {
        val scale = 5f / (5f - p.z)
        return center + Offset(p.x * edge * scale, p.y * edge * scale)
    }
    val corner = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)
    fun face(n: Int, x: Float, y: Float) = when(n) {
        0 -> turned(x,y,1f); 1 -> turned(-x,y,-1f); 2 -> turned(1f,y,-x)
        3 -> turned(-1f,y,x); 4 -> turned(x,-1f,y); else -> turned(x,1f,-y)
    }
    val opposite = 7 - value
    val aux = (1..6).filter { it != value && it != opposite }
    val numbers = listOf(value, opposite, aux[0], 7 - aux[0], aux.first { it != aux[0] && it != 7 - aux[0] }, aux.last { it != aux[0] && it != 7 - aux[0] })
    fun polygon(points: List<Offset>) = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
    // Perspective eye at z=5. Each unit face's plane is one unit from the centre.
    (0..5).filter { n -> face(n, 0f, 0f).z * 5f > 1f }
        .sortedBy { n -> face(n, 0f, 0f).z }
        .forEach { n ->
            val normal = face(n, 0f, 0f)
            val xy = corner.map { (x, y) -> projected(face(n, x, y)) }
            val facePath = polygon(xy)
            val light = (.56f + (-normal.x * .24f - normal.y * .34f + normal.z * .32f)).coerceIn(.25f, 1f)
            val ivory = androidx.compose.ui.graphics.lerp(Color(0xFFAD895D), Color(0xFFFFF4D8), light)
            val shade = androidx.compose.ui.graphics.lerp(ivory, Color(0xFF80613C), .23f)
            drawPath(facePath, Brush.linearGradient(listOf(ivory, shade),
                Offset(center.x - edge, center.y - edge), Offset(center.x + edge, center.y + edge)))
            drawPath(facePath, Color(0x4D55391E), style = Stroke(edge * .023f))
            clipPath(facePath) {
                pips(numbers[n]).forEach { (x, y) ->
                    val r = if (numbers[n] == 1) .22f else .135f
                    val outline = List(14) { i ->
                        val phase = i * (2 * PI.toFloat()) / 14
                        projected(face(n, x + r * cos(phase), y + r * sin(phase)))
                    }
                    val c = projected(face(n, x, y))
                    val radius = (outline.maxOf { (it - c).getDistance() }).coerceAtLeast(1f)
                    val colors = if (numbers[n] == 1) listOf(Color(0xFF5A180F), Color(0xFFC25545))
                        else listOf(Color(0xFF190F09), Color(0xFF64432E))
                    drawPath(polygon(outline), Brush.radialGradient(colors, c - Offset(radius * .20f, radius * .24f), radius))
                }
            }
        }

}
private fun pips(n: Int): List<Pair<Float, Float>> {
    val d = .48f
    return when(n) {
        1 -> listOf(0f to 0f)
        2 -> listOf(-d to -d, d to d)
        3 -> listOf(-d to -d, 0f to 0f, d to d)
        4 -> listOf(-d to -d, d to -d, -d to d, d to d)
        5 -> listOf(-d to -d, d to -d, 0f to 0f, -d to d, d to d)
        else -> listOf(-d to -d, d to -d, -d to 0f, d to 0f, -d to d, d to d)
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

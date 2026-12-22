package app.nastolki.prototype.feature.tools

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.clipToBounds
import app.nastolki.prototype.ui.relief.Token
import app.nastolki.prototype.ui.relief.token
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.Sfx
import app.nastolki.prototype.ui.Feel
import app.nastolki.prototype.ui.feel
import app.nastolki.prototype.ui.rememberRoomSfx
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.party.assignTeams
import app.nastolki.prototype.data.party.partyColors
import app.nastolki.prototype.data.party.randomOrder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * «Кто первый», as src/scene/FirstPlayer.tsx: everyone puts a finger on the felt and a meeple of their colour stands
 * under it; after 1.5 s without changes the lamp's spot runs round the meeples, slowing down, and stops on one —
 * burst, sparks, the first-player token. The same gesture deals the turn order and splits into teams.
 */

private enum class Pick(val option: String, val title: String) {
    FIRST("Первый", "Кто ходит первым?"), ORDER("Порядок", "Порядок хода"), TEAMS("Команды", "Делимся на команды"),
}
private enum class Phase { WAIT, SPIN, DONE }
private data class Finger(val id: Long, val at: Offset, val color: String)
private val teamColors = listOf("#D23A2A", "#2F6FD0", "#F2C230", "#8A4FC8")

/** Spin path: positions round the circle and delays, ending exactly on [winner] (spinPath in firstPlayer.ts). */
internal fun spinPath(n: Int, winner: Int, steps: Int): List<Pair<Int, Long>> {
    if (n < 2) return listOf(winner to 0L)
    val total = steps - ((steps - 1 - winner) % n + n) % n
    return List(total) { i ->
        val t = i.toFloat() / maxOf(1, total - 1)
        ((winner - (total - 1 - i) + n * 100) % n) to (70 + 330 * t * t).roundToInt().toLong()
    }
}

@Composable
internal fun FirstPlayerTool(back: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(Pick.FIRST) }
    var teams by rememberSaveable { mutableIntStateOf(2) }
    var fingers by remember { mutableStateOf(emptyList<Finger>()) }
    var live by remember { mutableStateOf(emptySet<Long>()) }
    var phase by remember { mutableStateOf(Phase.WAIT) }
    var lit by remember { mutableStateOf<Int?>(null) }
    var winner by remember { mutableStateOf<Int?>(null) }
    var order by remember { mutableStateOf(emptyList<Int>()) }
    var shown by remember { mutableIntStateOf(0) }
    var team by remember { mutableStateOf(emptyList<Int>()) }
    val random = remember { SecureRandom() }
    val view = LocalView.current
    val sfx = rememberRoomSfx()
    fun buzz(strong: Boolean = false) = view.feel(if (strong) Feel.CONFIRM else Feel.TICK)
    // The lamp clicks from meeple to meeple; the clicks rise in pitch as it slows down, coins ring on the choice.
    fun step(i: Int, of: Int) { sfx.play(Sfx.CLICK, .2f, .85f + .45f * i / of.coerceAtLeast(1)); buzz() }
    fun chosen() { sfx.play(Sfx.COINS, .42f); buzz(true) }
    val scope = rememberCoroutineScope()
    var spin by remember { mutableStateOf<Job?>(null) }
    var count by remember { mutableIntStateOf(0) }
    fun reset(keepLive: Boolean = true) {
        spin?.cancel(); spin = null
        phase = Phase.WAIT; lit = null; winner = null; order = emptyList(); shown = 0; team = emptyList()
        fingers = if (keepLive) fingers.filter { it.id in live } else emptyList()
    }

    // The draw itself: the lamp runs round the meeples and stops on the first player (or deals order / teams).
    suspend fun draw(ps: List<Finger>, mode: Pick, teams: Int) {
        if (mode == Pick.TEAMS) {
            repeat(9) { i -> delay(60L + i * 25L); team = assignTeams(ps.size, teams, random); step(i, 9) }
            delay(300); team = assignTeams(ps.size, teams, random); phase = Phase.DONE; chosen()
            return
        }
        val cx = ps.map { it.at.x }.average().toFloat(); val cy = ps.map { it.at.y }.average().toFloat()
        val ring = ps.indices.sortedBy { ((atan2(ps[it].at.y - cy, ps[it].at.x - cx) + PI * 2.5) % (PI * 2)) }
        val ord = randomOrder(ps.size, random)
        val path = spinPath(ps.size, ring.indexOf(ord[0]), 10 + random.nextInt(ps.size))
        path.forEachIndexed { i, (pos, d) -> delay(d); lit = ring[pos]; step(i, path.size) }
        delay(350)
        winner = ord[0]; phase = Phase.DONE; chosen()
        if (mode == Pick.ORDER) {
            order = ord
            ord.indices.forEach { i -> delay(if (i == 0) 250 else 280); shown = i + 1; if (i > 0) step(i, ord.size) }
        }
    }

    // 1.5 s with the same fingers on the felt: the lamp decides. The draw runs in its own job: people lift their
    // fingers as soon as the lamp starts, and that change used to cancel the draw half-way and leave the lamp
    // spinning for ever (owner, 12.12: «Кто первый не работает»).
    LaunchedEffect(live, phase, mode, teams) {
        count = 0
        if (phase != Phase.WAIT || live.size < 2) return@LaunchedEffect
        delay(350)
        // A visible count 3-2-1 before the lamp starts (owner, 12.12: without it the felt looked frozen).
        for (n in 3 downTo 1) { count = n; sfx.play(Sfx.CLICK, .22f, .8f + (3 - n) * .12f); buzz(); delay(600) }
        count = 0
        val ps = fingers
        if (ps.size < 2) return@LaunchedEffect
        phase = Phase.SPIN; buzz()
        spin = scope.launch { draw(ps, mode, teams) }
    }

    PartyShell(mode.title, back) {
        Row(Modifier.token(Token.GROOVE, painted = Modifier.background(Color(0x8C140A04), RoundedCornerShape(22.dp))
            .border(1.dp, Color(0x99D9A443), RoundedCornerShape(22.dp)))
            .padding(3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pick.entries.forEach { m ->
                val on = m == mode
                PartyText(m.option + if (m == Pick.TEAMS && on) " ×$teams" else "", 16,
                    Modifier.then(if (on) Modifier.token(Token.KEY_ON,
                        painted = Modifier.background(Brush.verticalGradient(listOf(Color(0xFFF4D38A), Color(0xFFC9963F))), RoundedCornerShape(18.dp))) else Modifier)
                        .paperPress(role = Role.Tab) { if (m == Pick.TEAMS && mode == Pick.TEAMS) teams = if (teams >= 4) 2 else teams + 1; mode = m; reset() }
                        .padding(horizontal = 14.dp, vertical = 5.dp), if (on) partyInk else Color(0xFFE8C98E))
            }
        }
        val spotOn = phase != Phase.WAIT && (lit ?: winner) != null && mode != Pick.TEAMS && !(mode == Pick.ORDER && phase == Phase.DONE)
        val spot = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
        val spotAlpha by animateFloatAsState(if (spotOn) 1f else 0f, tween(300), label = "spot")
        val target = (if (phase == Phase.SPIN) lit else winner)?.let { fingers.getOrNull(it)?.at }
        val density = LocalDensity.current
        LaunchedEffect(target) { target?.let { spot.animateTo(it - Offset(0f, with(density) { 30.dp.toPx() }), spring(.96f, 520f / .6f)) } }
        Box(Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    e.changes.forEach { c ->
                        val id = c.id.value
                        when {
                            c.pressed && !c.previousPressed -> {
                                if (phase == Phase.DONE && live.isEmpty()) { reset(false) }
                                if (phase == Phase.WAIT && fingers.size < 10) {
                                    val used = fingers.map { it.color }.toSet()
                                    val color = partyColors.firstOrNull { it !in used } ?: partyColors[fingers.size % partyColors.size]
                                    fingers = fingers + Finger(id, c.position, color); live = live + id; buzz()
                                }
                            }
                            c.pressed -> if (phase == Phase.WAIT) fingers = fingers.map { if (it.id == id) it.copy(at = c.position) else it }
                            !c.pressed && c.previousPressed -> {
                                live = live - id
                                if (phase == Phase.WAIT) fingers = fingers.filter { it.id != id }
                            }
                        }
                        c.consume()
                    }
                }
            }
        }) {
            // The lamp darkens the felt only: it fades out towards the tabs so the title and tabs stay lit, with no edge.
            Canvas(Modifier.matchParentSize().layout { m, c ->
                // Wider than the felt box (which has side margins) and past the bottom, so only the top edge exists.
                val extra = 400.dp.roundToPx()
                val p = m.measure(Constraints.fixed(c.maxWidth + 2 * extra, c.maxHeight + extra))
                layout(c.maxWidth, c.maxHeight) { p.place(-extra, 0) }
            }.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                if (spotAlpha > 0f) {
                    drawRect(Brush.radialGradient(0f to Color(0x47FFDC96), .47f to Color(0x1FFFDC96), 1f to Color(0xB8000000),
                        center = spot.value + Offset(400.dp.toPx(), 0f), radius = 150.dp.toPx()), alpha = spotAlpha)
                    drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color(0x00000000), endY = 90.dp.toPx()),
                        size = Size(size.width, 90.dp.toPx()), blendMode = BlendMode.DstOut)
                }
            }
            fingers.forEachIndexed { i, f ->
                val color = if (mode == Pick.TEAMS && team.isNotEmpty()) teamColors[team.getOrElse(i) { 0 } % 4] else f.color
                FingerMeeple(f.at, journalColor(color), phase, lit == i && phase == Phase.SPIN, mode != Pick.TEAMS && winner == i,
                    phase == Phase.DONE && mode == Pick.FIRST && winner != i, mode == Pick.FIRST,
                    if (mode == Pick.ORDER && order.isNotEmpty()) order.indexOf(i).takeIf { it in 0 until shown } else null)
            }
            Countdown(count, Modifier.align(Alignment.Center))
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PartyText(when {
                    phase == Phase.SPIN -> if (mode == Pick.TEAMS) "Делим…" else "Лампа выбирает…"
                    phase == Phase.DONE -> "Коснись сукна — разыграть заново"
                    fingers.isEmpty() -> "Все кладут по пальцу на сукно"
                    fingers.size == 1 -> "Ждём остальных…"
                    else -> "Держите пальцы…"
                }, 22)
                if (phase == Phase.DONE) PartyButton("Ещё раз", Modifier.size(200.dp, 62.dp), red = true) { live = emptySet(); reset(false) }
                else Spacer(Modifier.height(62.dp))
            }
        }
    }
}

/** One meeple under a finger: glowing ring, the figure with its drop-in, light, win burst, token and order medal. */
@Composable
private fun FingerMeeple(at: Offset, color: Color, phase: Phase, lit: Boolean, won: Boolean, out: Boolean, token: Boolean, number: Int?) {
    val pulse = rememberInfiniteTransition(label = "ring").animateFloat(0f, 1f, infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p")
    val drop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drop.animateTo(1f, spring(.45f, 600f)) }
    val scale by animateFloatAsState(if (won) 1.25f else if (lit) 1.12f else 1f, tween(250), label = "s")
    val fade by animateFloatAsState(if (out) .3f else 1f, tween(400), label = "o")
    val burst = remember { Animatable(0f) }
    LaunchedEffect(won) { if (won) burst.animateTo(1f, tween(900, easing = LinearOutSlowInEasing)) else burst.snapTo(0f) }
    val density = LocalDensity.current
    val px = with(density) { 1.dp.toPx() }
    Box(Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }) {
        // A real-size canvas around the finger. The old zero-size canvas inside an alpha layer rendered its glow as a
        // solid black disc on the S24 (owner, 12.12: «чёрный круг»).
        Canvas(Modifier.offset((-180).dp, (-260).dp).size(360.dp, 360.dp)) {
          translate(180 * px, 260 * px) {
            val waiting = phase == Phase.WAIT
            val r = 46 * px * (if (waiting) 1f + .08f * pulse.value else 1f)
            val a = if (waiting) .85f - .3f * pulse.value else .35f
            for (k in 3 downTo 1) drawCircle(color.copy(alpha = a * .18f * fade), r, Offset.Zero, style = Stroke((3 + k * 5) * px))
            drawCircle(color.copy(alpha = a * fade), r, Offset.Zero, style = Stroke(3 * px))
            if (lit || won) drawCircle(Brush.radialGradient(listOf(Color(0x99FFDC8C), Color(0x00FFDC8C)), Offset(0f, -80 * px), 70 * px), 70 * px, Offset(0f, -80 * px), alpha = fade)
            if (burst.value in .001f..0.999f) {
                val b = burst.value
                drawCircle(Color(0xFFFFE3A3).copy(alpha = .9f * (1 - b) * fade), 50 * px * (.2f + 3f * b), Offset(0f, -60 * px), style = Stroke(3 * px))
                repeat(12) { k ->
                    val ang = k / 12f * 2 * PI.toFloat(); val rr = (90 + (k % 3) * 22) * px * b
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6D8), Color(0xFFF2B84B), Color(0x00F2B84B))),
                        4 * px * (1 - .8f * b), Offset(cos(ang) * rr, -60 * px + sin(ang) * rr), alpha = (1 - b) * fade)
                }
            }
          }
        }
        if (token) {
            val t = remember { Animatable(0f) }
            LaunchedEffect(won) { if (won) { delay(100); t.animateTo(1f, spring(.45f, 500f)) } else t.snapTo(0f) }
            if (won) PartyArt(R.drawable.play_first_token, Modifier.offset((-40).dp, (-20).dp).size(80.dp).graphicsLayer {
                alpha = t.value.coerceIn(0f, 1f); translationY = -40 * px * (1 - t.value); scaleX = 1.3f - .3f * t.value; scaleY = scaleX })
        }
        ImageMeeple(color, Modifier.offset((-42).dp, (-128).dp).size(84.dp, 96.dp).graphicsLayer {
            alpha = fade * drop.value.coerceIn(0f, 1f)
            val s = scale * (1.3f - .3f * drop.value)
            scaleX = s; scaleY = s
            translationY = -40 * px * (1 - drop.value) + (if (won) -6 * px else 0f)
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f)
        })
        number?.let { n ->
            Box(Modifier.offset((-21).dp, (-170).dp).size(42.dp), contentAlignment = Alignment.Center) {
                ReliefArt(Relief.MEDAL, Modifier.matchParentSize())
                PartyText("${n + 1}", 21, color = Color(0xFF4A2A08), face = "kurale_regular")
            }
        }
    }
}


/** Big gold 3-2-1 in the middle of the felt: each number swells in and fades. */
@Composable
private fun Countdown(n: Int, modifier: Modifier) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(n) { if (n > 0) { pop.snapTo(0f); pop.animateTo(1f, tween(560, easing = LinearOutSlowInEasing)) } }
    if (n > 0) PartyText("$n", 96, modifier.graphicsLayer {
        val t = pop.value
        scaleX = 1.5f - .5f * t; scaleY = scaleX
        alpha = if (t < .25f) t / .25f else 1f - (t - .25f) / .75f * .7f
    }, Color(0xFFFFE3A3), "kurale_regular")
}

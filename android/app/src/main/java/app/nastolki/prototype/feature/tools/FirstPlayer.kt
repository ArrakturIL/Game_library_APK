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
import androidx.compose.ui.layout.onGloballyPositioned
import app.nastolki.prototype.R
import app.nastolki.prototype.feature.tools.first3d.FirstFelt
import app.nastolki.prototype.feature.tools.first3d.LocalFirstTable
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
    var place by remember { mutableFloatStateOf(0f) }
    var ring by remember { mutableStateOf(emptyList<Int>()) }
    val random = remember { SecureRandom() }
    val view = LocalView.current
    val sfx = rememberRoomSfx()
    fun buzz(strong: Boolean = false) = view.feel(if (strong) Feel.CONFIRM else Feel.TICK)
    // The lamp clicks from meeple to meeple; the clicks rise in pitch as it slows down, coins ring on the choice.
    fun step(i: Int, of: Int, loud: Float = .2f) { sfx.play(Sfx.CLICK, loud, .85f + .45f * i / of.coerceAtLeast(1)); buzz() }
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
            // Shuffled like cards: a quick riffle that runs out of breath.
            repeat(11) { i -> delay((45 + 3.2 * i * i + random.nextInt(18)).toLong()); team = assignTeams(ps.size, teams, random); step(i, 11, .24f - .01f * i) }
            delay(420); team = assignTeams(ps.size, teams, random); phase = Phase.DONE; chosen()
            return
        }
        val cx = ps.map { it.at.x }.average().toFloat(); val cy = ps.map { it.at.y }.average().toFloat()
        ring = ps.indices.sortedBy { ((atan2(ps[it].at.y - cy, ps[it].at.x - cx) + PI * 2.5) % (PI * 2)) }
        val ord = randomOrder(ps.size, random)
        val miss = (.2f + .24f * random.nextFloat()) * if (random.nextBoolean()) 1f else -1f
        val run = LampRun(ps.size, ring.indexOf(ord[0]), laps = maxOf(2, 11 / ps.size), miss)
        var from = 0L
        var t = 0f
        while (t < run.length) {
            withFrameNanos { now -> if (from == 0L) from = now; t = (now - from) / 1e9f }
            place = run.at(t)
            val near = ring[run.nearest(t)]
            if (near != lit) {
                // Fast passes tick lightly, the last slow ones fall like drops.
                val slow = 1f / (1f + kotlin.math.abs(run.speed(t)) * .35f)
                lit = near; sfx.play(Sfx.CLICK, .12f + .2f * slow, .85f + .5f * slow); buzz()
            }
        }
        delay(120)
        winner = ord[0]; phase = Phase.DONE; chosen()
        if (mode == Pick.ORDER) {
            order = ord
            ord.indices.forEach { i -> delay(if (i == 0) 320L else maxOf(150L, 330L - i * 28L) + random.nextInt(50)); shown = i + 1; if (i > 0) step(i, ord.size) }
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
        for (n in 3 downTo 1) { count = n; sfx.play(Sfx.CLICK, .22f, .8f + (3 - n) * .12f); buzz(); delay(COUNT_BEATS[3 - n]) }
        count = 0
        val ps = fingers
        if (ps.size < 2) return@LaunchedEffect
        phase = Phase.SPIN; buzz()
        spin = scope.launch { draw(ps, mode, teams) }
    }

    val table = LocalFirstTable.current
    // The drawn felt and meeples until the 3D one has its first frame, and where there is none.
    val real = table?.takeIf { it.shown }
    PartyShell(mode.title, back, under = { if (table != null) FirstFelt(table) }) {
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
        val spotAlpha by animateFloatAsState(if (spotOn) 1f else 0f, tween(420), label = "spot")
        val lift = with(LocalDensity.current) { 30.dp.toPx() }
        val stops = ring.mapNotNull { fingers.getOrNull(it)?.at }
        val under = lampWay(stops, place)
        val spot = under - Offset(0f, lift)
        if (table != null) SideEffect {
            table.scene.dusk = spotAlpha
            if (stops.isNotEmpty()) table.scene.spot = (under.x + table.shift.x) to (under.y + table.shift.y)
        }
        Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { table?.touchedAt(it) }.pointerInput(Unit) {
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
            if (real == null) Canvas(Modifier.matchParentSize().layout { m, c ->
                // Wider than the felt box (which has side margins) and past the bottom, so only the top edge exists.
                val extra = 400.dp.roundToPx()
                val p = m.measure(Constraints.fixed(c.maxWidth + 2 * extra, c.maxHeight + extra))
                layout(c.maxWidth, c.maxHeight) { p.place(-extra, 0) }
            }.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                if (spotAlpha > 0f) {
                    drawRect(Brush.radialGradient(0f to Color(0x47FFDC96), .47f to Color(0x1FFFDC96), 1f to Color(0xB8000000),
                        center = spot + Offset(400.dp.toPx(), 0f), radius = 150.dp.toPx()), alpha = spotAlpha)
                    drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color(0x00000000), endY = 90.dp.toPx()),
                        size = Size(size.width, 90.dp.toPx()), blendMode = BlendMode.DstOut)
                }
            }
            fingers.forEachIndexed { i, f -> key(f.id) {
                val color = if (mode == Pick.TEAMS && team.isNotEmpty()) teamColors[team.getOrElse(i) { 0 } % 4] else f.color
                FingerMeeple(f.at, journalColor(color), phase == Phase.WAIT, lit == i && phase == Phase.SPIN, mode != Pick.TEAMS && winner == i,
                    phase == Phase.DONE && mode == Pick.FIRST && winner != i, mode == Pick.FIRST,
                    if (spotOn) spot else null,
                    if (mode == Pick.ORDER && order.isNotEmpty()) order.indexOf(i).takeIf { it in 0 until shown } else null, real)
            } }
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

/** Big gold 3-2-1 in the middle of the felt: each number swells in and fades. */
@Composable
private fun Countdown(n: Int, modifier: Modifier) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(n) { if (n > 0) { pop.snapTo(0f); pop.animateTo(1f, tween((COUNT_BEATS[3 - n.coerceIn(1, 3)] * .95f).toInt(), easing = LinearEasing)) } }
    if (n > 0) PartyText("$n", 96, modifier.graphicsLayer {
        val t = pop.value
        // Falls onto the felt, lands and rests there; the last one falls from higher.
        val land = (t / .42f).coerceAtMost(1f)
        val high = if (n == 1) 1.5f else 1f
        scaleX = 1f + high * (1f - land * land) - .1f * sin(PI.toFloat() * ((t - .42f) / .3f).coerceIn(0f, 1f)); scaleY = scaleX
        alpha = if (t < .3f) t / .3f else 1f - ((t - .55f) / .45f).coerceIn(0f, 1f) * .8f
    }, Color(0xFFFFE3A3), "kurale_regular")
}

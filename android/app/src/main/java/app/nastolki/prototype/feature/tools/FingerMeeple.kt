package app.nastolki.prototype.feature.tools

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toArgb
import app.nastolki.prototype.R
import app.nastolki.prototype.feature.tools.first3d.FirstTable
import app.nastolki.prototype.feature.tools.first3d.MeeplePose
import app.nastolki.prototype.feature.tools.first3d.TokenPose
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** The feet are where the pictures turn and stretch. */
private val feet = TransformOrigin(.5f, 1f)

/**
 * One meeple under a finger: glowing ring, the wooden figure with its own weight, its shadow, light, win burst,
 * token and order medal. It lands with a wobble, sways after the finger, flinches from the passing [lamp] and hops
 * for joy when chosen.
 */
@Composable
internal fun FingerMeeple(at: Offset, color: Color, waiting: Boolean, lit: Boolean, won: Boolean, out: Boolean, token: Boolean,
    lamp: Offset?, number: Int?, table: FirstTable? = null) {
    // No two of them move alike.
    val own = remember { Random(at.hashCode()) }
    val beat = remember { 680 + own.nextInt(260) }
    val pulse = rememberInfiniteTransition(label = "ring").animateFloat(0f, 1f,
        infiniteRepeatable(tween(beat, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p")
    val drop = remember { Animatable(0f) }
    val lean = remember { Animatable(own.nextInt(8, 17).toFloat() * if (own.nextBoolean()) 1 else -1) }
    val hop = remember { Animatable(0f) }
    // A jump is seconds in the air and the push it left the felt with.
    val jump = remember { Animatable(0f) }
    var push by remember { mutableFloatStateOf(0f) }
    val px = with(LocalDensity.current) { 1.dp.toPx() }
    // Each movement on its own: a new lean takes over the old one and must not stop the fall or the hop with it.
    val moves = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        moves.launch { drop.animateTo(1f, spring(.42f, 520f)) }
        moves.launch { lean.animateTo(0f, spring(.22f, 190f)) }
    }
    // It lags behind the finger that drags it.
    var before by remember { mutableStateOf(at) }
    LaunchedEffect(at) {
        val pull = (at.x - before.x) / px
        before = at
        if (abs(pull) > .3f) lean.animateTo(0f, spring(.25f, 170f), (lean.velocity - pull * 26f).coerceIn(-260f, 260f))
    }
    // The light comes over it: it flinches away and springs up a little.
    LaunchedEffect(lit) {
        val side = lamp?.let { if (it.x < at.x) 1f else -1f } ?: 1f
        if (lit) {
            moves.launch { hop.animateTo(0f, spring(.5f, 420f), -170f) }
            moves.launch { lean.animateTo(0f, spring(.24f, 210f), side * 130f) }
        }
    }
    LaunchedEffect(won, out) {
        when {
            won -> {
                // Two jumps, the second lower, landing on its feet.
                for (v in floatArrayOf(330f, 210f)) {
                    push = v
                    jump.snapTo(0f)
                    moves.launch { lean.animateTo(0f, spring(.3f, 260f), v * .45f * if (own.nextBoolean()) 1 else -1) }
                    val air = 2 * v / GRAVITY
                    jump.animateTo(air, tween((air * 1000).toInt(), easing = LinearEasing))
                }
            }
            out -> {
                delay(own.nextLong(40, 260))
                lean.animateTo(own.nextInt(5, 11).toFloat() * if (own.nextBoolean()) 1 else -1, spring(.35f, 90f))
            }
            drop.value > .9f -> lean.animateTo(0f, spring(.3f, 160f))
        }
    }
    val scale by animateFloatAsState(if (won) 1.25f else if (lit) 1.12f else 1f, spring(.5f, 300f), label = "s")
    val fade by animateFloatAsState(if (out) .3f else 1f, tween(520), label = "o")
    val burst = remember { Animatable(0f) }
    LaunchedEffect(won) { if (won) burst.animateTo(1f, tween(1250, easing = LinearEasing)) else burst.snapTo(0f) }
    val sparks = remember { List(22) { Spark(own) } }
    val toss = remember { Animatable(0f) }
    LaunchedEffect(won, token) { if (won && token) { delay(420); toss.animateTo(1f, spring(.38f, 260f)) } else toss.snapTo(0f) }
    val air = { (push * jump.value - GRAVITY * jump.value * jump.value / 2).coerceAtLeast(0f) + (-hop.value).coerceAtLeast(0f) }
    // Landing flattens it for a moment, the way wood never does and toys always do.
    val landing = { (drop.value - 1f) * .9f }
    val figure = { scale * (1.3f - .3f * drop.value.coerceAtMost(1f)) }
    val sway = { lean.value + if (waiting) .9f * sin(PI.toFloat() * (pulse.value - .5f)) else 0f }
    if (table != null) {
        val turn = remember { -.30f - .16f * own.nextFloat() }
        Standing(table, { shift ->
            MeeplePose(at.x + shift.x, at.y + shift.y, turn, sway(), (60 * (1f - drop.value).coerceAtLeast(0f) + air()) / 100f,
                figure() * (1f + landing()), figure() * (1f - landing()), color.toArgb(), .5f + .5f * fade,
                (if (waiting) .95f - .3f * pulse.value else if (won || lit) .9f else .45f) * fade * drop.value.coerceIn(0f, 1f),
                if (waiting) 1f + .06f * pulse.value else 1f)
        }) { shift -> if (won && token && toss.value > 0f) TokenPose(at.x + shift.x + 6 * px, at.y + shift.y + 64 * px, toss.value) else null }
    }
    Box(Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }) {
        if (table == null) MeepleShadow(at, lamp, Modifier.offset((-42).dp, (-128).dp).size(84.dp, 96.dp)) { fade * drop.value.coerceIn(0f, 1f) }
        // A real-size canvas around the finger. The old zero-size canvas inside an alpha layer rendered its glow as a
        // solid black disc on the S24 (owner, 12.12: «чёрный круг»).
        Canvas(Modifier.offset((-180).dp, (-260).dp).size(360.dp, 360.dp)) {
            translate(180 * px, 260 * px) {
                if (table == null) ring(color, if (waiting) pulse.value else null, lit || won, fade, px)
                if (burst.value in .001f..0.999f) burst(sparks, burst.value, fade, px)
            }
        }
        if (table == null) {
            // Tossed onto the felt like a coin: it turns in the air and rocks before it lies.
            if (won && token) PartyArt(R.drawable.play_first_token, Modifier.offset((-40).dp, (-20).dp).size(80.dp).graphicsLayer {
                val left = 1f - toss.value
                alpha = (toss.value * 3f).coerceIn(0f, 1f); translationY = -90 * px * left.coerceAtLeast(0f)
                rotationZ = left * -70f; rotationX = left * 160f
                scaleX = 1f + .35f * left; scaleY = scaleX })
            ImageMeeple(color, Modifier.offset((-42).dp, (-128).dp).size(84.dp, 96.dp).graphicsLayer {
                alpha = fade * drop.value.coerceIn(0f, 1f)
                scaleX = figure() * (1f + landing()); scaleY = figure() * (1f - landing())
                translationY = -60 * px * (1f - drop.value).coerceAtLeast(0f) - air() * px
                rotationZ = sway()
                transformOrigin = feet
            })
        }
        number?.let { n ->
            val t = remember(n) { Animatable(0f) }
            LaunchedEffect(n) { t.animateTo(1f, spring(.4f, 320f)) }
            Box(Modifier.offset((-21).dp, if (table == null) (-170).dp else (-146).dp).size(42.dp).graphicsLayer {
                alpha = (t.value * 2.5f).coerceIn(0f, 1f)
                translationY = -46 * px * (1f - t.value); rotationZ = (1f - t.value) * -50f
            }, contentAlignment = Alignment.Center) {
                ReliefArt(Relief.MEDAL, Modifier.matchParentSize())
                PartyText("${n + 1}", 21, color = Color(0xFF4A2A08), face = "kurale_regular")
            }
        }
    }
}

/** Keeps the wooden meeple and the token of the 3D felt where [pose] and [token] say, frame by frame. */
@Composable
private fun Standing(table: FirstTable, pose: (Offset) -> MeeplePose, token: (Offset) -> TokenPose?) {
    val now by rememberUpdatedState(pose)
    val coin by rememberUpdatedState(token)
    val seat = remember(table) { table.scene.take() } ?: return
    LaunchedEffect(table, seat) { snapshotFlow { now(table.shift) }.collect { table.scene.put(seat, it) } }
    LaunchedEffect(table) {
        var mine = false
        snapshotFlow { coin(table.shift) }.collect { if (it != null || mine) table.scene.token = it; mine = it != null }
    }
    DisposableEffect(table, seat) { onDispose { table.scene.put(seat, null); if (coin(table.shift) != null) table.scene.token = null } }
}

private fun DrawScope.ring(color: Color, pulse: Float?, lit: Boolean, fade: Float, px: Float) {
    val r = 46 * px * (1f + .08f * (pulse ?: 0f))
    val a = if (pulse != null) .85f - .3f * pulse else .35f
    for (k in 3 downTo 1) drawCircle(color.copy(alpha = a * .18f * fade), r, Offset.Zero, style = Stroke((3 + k * 5) * px))
    drawCircle(color.copy(alpha = a * fade), r, Offset.Zero, style = Stroke(3 * px))
    if (lit) drawCircle(Brush.radialGradient(listOf(Color(0x99FFDC8C), Color(0x00FFDC8C)), Offset(0f, -80 * px), 70 * px), 70 * px, Offset(0f, -80 * px), alpha = fade)
}

/** dp per second². */
private const val GRAVITY = 1500f

/** The shadow lies away from the lamp; with the lamp off, from the room's own light above. */
@Composable
private fun MeepleShadow(at: Offset, lamp: Offset?, modifier: Modifier, strength: () -> Float) {
    val away = lamp?.let { at - it }
    val px = with(LocalDensity.current) { 1.dp.toPx() }
    Image(painterResource(R.drawable.room_meeple_blank), null, modifier.graphicsLayer {
        val far = away?.let { (it.getDistance() / px / 150f).coerceIn(0f, 1.2f) } ?: .35f
        val side = away?.let { atan2(it.x, abs(it.y) + 40 * px) } ?: .55f
        rotationZ = Math.toDegrees(side.toDouble()).toFloat() * (.4f + .6f * far.coerceAtMost(1f))
        scaleY = .55f + .45f * far
        alpha = .42f * strength()
        transformOrigin = feet
    }.blur(5.dp, BlurredEdgeTreatment.Unbounded), colorFilter = ColorFilter.tint(Color(0xFF04140C)))
}

/** One spark of the win: flies out its own way, slows in the air and falls. */
private class Spark(random: Random) {
    val angle = -PI.toFloat() * (.02f + .96f * random.nextFloat())
    val push = 120f + 190f * random.nextFloat()
    val size = 2.2f + 3.2f * random.nextFloat()
    val life = .55f + .45f * random.nextFloat()
}

private fun DrawScope.burst(sparks: List<Spark>, t: Float, fade: Float, px: Float) {
    val wave = (t / .5f).coerceAtMost(1f).let { 1f - (1f - it) * (1f - it) }
    if (wave < 1f) drawCircle(Color(0xFFFFE3A3).copy(alpha = .8f * (1 - wave) * fade), 50 * px * (.2f + 2.6f * wave), Offset(0f, -60 * px),
        style = Stroke((4f - 3f * wave) * px))
    for (s in sparks) {
        val k = t / s.life
        if (k >= 1f) continue
        val way = s.push * (1f - (1f - k) * (1f - k)) * .62f
        val at = Offset(cos(s.angle) * way * px, (-60 + sin(s.angle) * way + 150 * k * k) * px)
        val r = s.size * (1f - .7f * k) * px
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6D8), Color(0xFFF2B84B), Color(0x00F2B84B)), at, r * 2f), r * 2f, at, alpha = (1 - k * k) * fade)
    }
}

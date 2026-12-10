package app.nastolki.prototype

import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.os.Build
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import app.nastolki.prototype.catalog.CatalogDatabase
import app.nastolki.prototype.catalog.CatalogStore
import app.nastolki.prototype.catalog.LocalCatalog
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val database by lazy { CatalogDatabase.build(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val catalog = CatalogStore(database)
        setContent {
            var showCase by rememberSaveable { mutableStateOf(false) }
            BackHandler(showCase) { showCase = false }
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFE8C380),
                    onPrimary = Color(0xFF321D0B),
                    background = Color(0xFF1B241E),
                    surface = Color(0xFF222F27),
                    onSurface = Color(0xFFF1E8D8),
                ),
            ) {
                if (showCase) CaseDemo() else LocalCatalog(catalog) { showCase = true }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        database.close()
    }
}

@Composable private fun CaseDemo() {
    val motion = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var settling by remember { mutableStateOf<Job?>(null) }
    var latchedSide by remember { mutableFloatStateOf(0f) }
    var muted by remember { mutableStateOf(false) }
    val view = LocalView.current
    val lamp = remember { if (Build.VERSION.SDK_INT >= 33) Api33Lamp() else null }
    val pool = remember { SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build() }
    val slideSound = remember { pool.load(view.context, R.raw.case_slide, 1) }
    val closeSound = remember { pool.load(view.context, R.raw.case_close, 1) }
    val pullArt = remember(view.context.resources) { PaintedPull(view.context.resources) }
    DisposableEffect(pool) { onDispose { pool.release() } }

    fun settle(goal: Float, speed: Float = 0f) {
        settling?.cancel()
        if (abs(motion.value - goal) < .001f && latchedSide == goal) return
        settling = scope.launch {
            motion.animateTo(goal, spring(dampingRatio = .78f, stiffness = 260f),
                initialVelocity = speed.coerceIn(-8f, 8f))
            val reachedNewSide = latchedSide != goal
            latchedSide = goal
            if (!muted && reachedNewSide) {
                pool.play(if (goal == 1f) slideSound else closeSound, .48f, .48f, 1, 0, 1f)
            }
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF23170F))) {
        Image(painterResource(R.drawable.demo_room), null, Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop)
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val p = motion.value.coerceIn(0f, 1f)
            val density = LocalDensity.current
            val layout = with(density) { CaseLayout(maxWidth.toPx(), maxHeight.toPx(), this.density) }
            val caseWidth = with(density) { layout.caseWidth.toDp() }
            val caseHeight = with(density) { layout.caseHeight.toDp() }
            val handleWidth = with(density) { layout.handleWidth.toDp() }
            val handleHeight = with(density) { layout.handleHeight.toDp() }
            val shelfWidth = with(density) { layout.shelfWidth.toDp() }
            Image(
                painterResource(R.drawable.demo_shelves), null,
                Modifier.align(AbsoluteAlignment.CenterLeft)
                    .absoluteOffset { IntOffset(layout.shelfLeft.roundToInt(), 0) }
                    .size(shelfWidth, shelfWidth * (1160f / 1086f)),
                contentScale = ContentScale.FillBounds,
            )
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width * (.85f - .39f * p), size.height * .48f)
                drawRect(Color.Black.copy(alpha = .32f * p))
                if (lamp != null && Build.VERSION.SDK_INT >= 33) {
                    drawIntoCanvas { lamp.draw(it.nativeCanvas, center, size.width, size.height) }
                } else {
                    drawRect(Brush.radialGradient(listOf(Color(0x42FFD28C), Color.Transparent),
                        center, size.width * .72f))
                }
            }
            Box(Modifier.fillMaxSize().clipToBounds().pointerInput(Unit) {
                val geometry = CaseLayout(size.width.toFloat(), size.height.toFloat(), this.density)
                val travelPx = geometry.travel
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!geometry.canGrab(motion.value, down.position.x, down.position.y)) return@awaitEachGesture
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    settling?.cancel()
                    val start = motion.value
                    var last = down.position
                    val moves = kotlinx.coroutines.channels.Channel<Float>(kotlinx.coroutines.channels.Channel.CONFLATED)
                    val mover = scope.launch { for (next in moves) motion.snapTo(next) }
                    val released = drag(down.id) { change ->
                        last = change.position
                        tracker.addPosition(change.uptimeMillis, last)
                        moves.trySend(CaseMotion.drag(start, last.x - down.position.x, travelPx))
                        change.consume()
                    }
                    moves.close()
                    val dx = last.x - down.position.x
                    val current = CaseMotion.drag(start, dx, travelPx)
                    val velocity = try { tracker.calculateVelocity().x } catch (_: IllegalStateException) { 0f }
                    val tapSlop = 8.dp.toPx()
                    scope.launch {
                        mover.cancelAndJoin()
                        motion.snapTo(current)
                        val goal = if (!released) (if (start >= .5f) 1f else 0f)
                            else if (abs(dx) < tapSlop) (if (start >= .5f) 0f else 1f)
                            else CaseMotion.target(current, velocity, travelPx)
                        settle(goal, if (released) -velocity / travelPx else 0f)
                    }
                }
            }) {
                // The pull and case have one position; the viewport clips both at the right edge.
                Image(painterResource(R.drawable.demo_case), null,
                    Modifier.align(AbsoluteAlignment.CenterLeft)
                        .absoluteOffset { IntOffset(layout.left(p).roundToInt(), 0) }
                        .size(caseWidth, caseHeight), contentScale = ContentScale.FillBounds)
                Canvas(
                    Modifier.align(AbsoluteAlignment.TopLeft)
                        .absoluteOffset {
                            IntOffset(
                                layout.handleLeft(p).roundToInt(),
                                (layout.handleCenterY - layout.handleHeight / 2f).roundToInt(),
                            )
                        }
                        .size(handleWidth, handleHeight)
                        .then(if (p < .05f) Modifier.systemGestureExclusion() else Modifier),
                ) {
                    drawIntoCanvas { pullArt.draw(it.nativeCanvas, size.width, size.height) }
                }
            }
            Text("Настолки", Modifier.align(Alignment.TopCenter).padding(top = 22.dp),
                color = Color(0xFFFFDB97), fontSize = 30.sp)
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Compose · проба футляра", color = Color(0xFFFFE2AA), fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = { settle(if (p >= .5f) 0f else 1f) }) {
                        Text(if (p >= .5f) "Закрыть" else "Открыть", color = Color(0xFFFFDB97))
                    }
                    TextButton(onClick = { muted = !muted }) {
                        Text(if (muted) "Звук выкл." else "Звук вкл.", color = Color(0xFFFFDB97))
                    }
                }
            }
        }
    }
}

/** Reuse the brass hardware painted on this very case, rotated onto its side. */
private class PaintedPull(resources: android.content.res.Resources) {
    private val bitmap = BitmapFactory.decodeResource(resources, R.drawable.demo_case)
    private val source = Rect(330, 916, 471, 996)
    private val destination = RectF(0f, 0f, 141f, 80f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val outline = Path().apply {
        moveTo(4f, 14f)
        quadTo(5f, 3f, 17f, 3f)
        lineTo(124f, 3f)
        quadTo(137f, 4f, 139f, 15f)
        lineTo(139f, 34f)
        quadTo(137f, 43f, 128f, 44f)
        lineTo(106f, 44f)
        lineTo(106f, 63f)
        quadTo(105f, 77f, 87f, 78f)
        lineTo(58f, 78f)
        quadTo(42f, 75f, 40f, 63f)
        lineTo(40f, 44f)
        lineTo(14f, 44f)
        quadTo(4f, 43f, 4f, 34f)
        close()
    }

    fun draw(canvas: android.graphics.Canvas, width: Float, height: Float) {
        val save = canvas.save()
        canvas.translate(width, 0f)
        canvas.rotate(90f)
        canvas.scale(height / destination.width(), width / destination.height())
        canvas.clipPath(outline)
        canvas.drawBitmap(bitmap, source, destination, paint)
        canvas.restoreToCount(save)
    }
}

@android.annotation.TargetApi(33)
private class Api33Lamp {
    private val shader = RuntimeShader("""
        uniform float2 center;
        uniform float radius;
        half4 main(float2 xy) {
            float d = distance(xy, center) / radius;
            half a = half((1.0 - smoothstep(0.0, 1.0, d)) * 0.27);
            return half4(1.0, 0.82, 0.55, 1.0) * a;
        }
    """.trimIndent())
    private val paint = Paint().apply { shader = this@Api33Lamp.shader }

    fun draw(canvas: android.graphics.Canvas, center: Offset, width: Float, height: Float) {
        shader.setFloatUniform("center", center.x, center.y)
        shader.setFloatUniform("radius", width * .72f)
        canvas.drawRect(0f, 0f, width, height, paint)
    }
}

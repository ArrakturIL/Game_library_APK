package app.nastolki.prototype.ui

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/**
 * A dust mote: where it hangs, how deep (0 near the wall, 1 near the glass), how bright, and its own slow wander
 * (three sines with unrelated frequencies per axis, so no two motes move alike and none moves in a line).
 */
private class Mote(val x: Float, val y: Float, val depth: Float, val bright: Float, val f: FloatArray, val ph: FloatArray, val fall: Float)

// Seeded so the dust is the same on every start; a real generator (the owner saw motes lined up on a diagonal
// when the "random" numbers were a linear formula of the index).
private val motes = java.util.Random(20261212L).let { rnd ->
    List(140) {
        val depth = rnd.nextFloat().let { it * it * it }    // most motes are far and tiny, a few near and soft
        Mote(rnd.nextFloat(), rnd.nextFloat(), depth, .25f + .75f * rnd.nextFloat() * rnd.nextFloat(),
            FloatArray(6) { .05f + rnd.nextFloat() * .22f }, FloatArray(6) { rnd.nextFloat() * 6.283f },
            (rnd.nextFloat() - .35f) * .006f)
    }
}

/**
 * The lamp over the room: a warm cone that breathes very slightly (a filament, not a bulb on a dimmer), and dust
 * hanging in it. Motes nearer the glass are larger, softer and drift further when the phone tilts; a mote that
 * crosses the middle of the beam catches the light for a moment. Still when animations are off.
 * [lamp]: how much of the drawn cone to show. The 3D room has real lamps and takes only the dust from here.
 */
@Composable
internal fun RoomLight(tilt: State<Offset>, focus: State<Float>, modifier: Modifier = Modifier, lamp: () -> Float = { 1f }) {
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) runCatching { WarmLamp() }.getOrNull() else null }
    val context = LocalContext.current
    val life = LocalLifecycleOwner.current.lifecycle
    var moving by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf(life.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(life) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                active = true
                moving = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
            } else if (event == Lifecycle.Event.ON_PAUSE) active = false
        }
        life.addObserver(observer)
        onDispose { life.removeObserver(observer) }
    }
    var seconds by remember { mutableFloatStateOf(0f) }
    val shown = LocalRoomShown.current
    LaunchedEffect(active, moving, shown) {
        if (active && moving && shown) {
            val first = withFrameMillis { it }
            while (true) {
                delay(33)
                seconds = withFrameMillis { ((it - first) % 600_000) / 1000f }
            }
        }
    }
    Box(modifier) {
        // Keep the light field on its own layer: drifting dust does not invalidate the full-screen shader.
        Canvas(Modifier.matchParentSize().graphicsLayer { alpha = lamp() }) {
            if (lamp() <= 0f) return@Canvas
            val p = focus.value.coerceIn(0f, 1f)
            val ambient = tilt.value
            val t = seconds
            val glow = 1f + .045f * sin(t * 1.1f) + .018f * sin(t * 3.3f + 1f)
            val center = Offset(size.width * (.46f + ambient.x * .045f), size.height * (.19f + .37f * p))
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0x66370700), Color(0xDD0D0704)),
                Offset(size.width * .5f, size.height * .43f), size.height * .73f))
            if (shader != null && Build.VERSION.SDK_INT >= 33) {
                drawIntoCanvas { shader.draw(it.nativeCanvas, center, size, p, glow) }
            } else {
                drawRect(Brush.radialGradient(listOf(Color(0x30FFC677).copy(alpha = .19f * glow), Color.Transparent), center, size.width * .76f))
            }
        }
        if (active && moving) Canvas(Modifier.fillMaxWidth().fillMaxHeight(.62f).graphicsLayer()) {
            val p = focus.value.coerceIn(0f, 1f)
            val t = seconds
            val roomHeight = size.height / .62f
            val lampX = size.width * (.46f + tilt.value.x * .045f)
            for (m in motes) {
                // Hanging in the air: a slow wander in every direction, a very slight settle, wrapping top to bottom.
                val wx = (sin(t * m.f[0] + m.ph[0]) + .6f * sin(t * m.f[1] * 1.7f + m.ph[1]) + .3f * sin(t * m.f[2] * 3.1f + m.ph[2])) * .025f
                val wy = (sin(t * m.f[3] + m.ph[3]) + .6f * sin(t * m.f[4] * 1.9f + m.ph[4]) + .3f * sin(t * m.f[5] * 2.9f + m.ph[5])) * .02f
                val v = (((m.y + wy + t * m.fall) % 1f) + 1f) % 1f
                val y = v * size.height
                if (y > roomHeight * .9f) continue
                val spread = .1f + .36f * v
                val x = lampX + ((m.x - .5f) * 2f * spread + wx) * size.width + tilt.value.x * (2f + m.depth * 10f) * density
                // Visible only inside the beam, brightest on its axis; a mote crossing the light twinkles briefly.
                val inBeam = (1f - abs(x - lampX) / (spread * size.width)).coerceIn(0f, 1f)
                if (inBeam <= 0f) continue
                val glint = ((sin(t * (.5f + m.f[2]) + m.ph[5] * 3f) - .96f) / .04f).coerceIn(0f, 1f) * inBeam
                val alpha = ((.07f + .4f * inBeam * inBeam) * m.bright * (1f - p * .7f) + glint * .45f).coerceAtMost(.8f)
                if (m.depth > .55f) {
                    // Near the glass: out of focus, a soft blur rather than a dot.
                    val r = (2.2f + m.depth * 3.5f) * density
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE2B0).copy(alpha = alpha * .28f), Color.Transparent), Offset(x, y), r), r, Offset(x, y))
                } else {
                    val r = (.35f + m.depth * 1.1f + glint * .5f) * density
                    drawCircle(Color(0xFFFFE6BC).copy(alpha = alpha), r, Offset(x, y))
                }
            }
        }
    }
}

@android.annotation.TargetApi(33)
private class WarmLamp {
    private val shader = RuntimeShader("""
        uniform float2 light;
        uniform float radius;
        uniform float focus;
        uniform float glow;
        half4 main(float2 xy) {
            float2 delta = (xy-light)/radius;
            float d = length(delta * float2(1.08,0.71));
            float beam = 1.0-smoothstep(0.05,1.0,d);
            float edge = 1.0-smoothstep(0.0,0.35,abs(delta.x));
            float a = beam*(0.075+edge*0.065+focus*0.075)*glow;
            return half4(a,a*0.64,a*0.29,a);
        }
    """.trimIndent())
    private val paint = Paint().apply { shader = this@WarmLamp.shader }
    fun draw(canvas: android.graphics.Canvas, light: Offset, size: Size, focus: Float, glow: Float) {
        shader.setFloatUniform("light", light.x, light.y)
        shader.setFloatUniform("radius", size.width * .75f)
        shader.setFloatUniform("focus", focus)
        shader.setFloatUniform("glow", glow)
        canvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}


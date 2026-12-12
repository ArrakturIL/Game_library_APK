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

/** A dust mote: where it drifts from, how deep it hangs (0 near the wall, 1 near the glass), how it sways. */
private class Mote(val x: Float, val y: Float, val depth: Float, val sway: Float, val speed: Float, val phase: Float)

private val motes = List(30) { i ->
    fun r(k: Int) = ((i * 7919 + k * 104729) % 1000) / 1000f
    Mote(r(1), r(2), r(3), .015f + r(4) * .03f, .004f + r(5) * .009f, r(6) * 6.28f)
}

/**
 * The lamp over the room: a warm cone that breathes very slightly (a filament, not a bulb on a dimmer), and dust
 * hanging in it. Motes nearer the glass are larger, softer and drift further when the phone tilts; a mote that
 * crosses the middle of the beam catches the light for a moment. Still when animations are off.
 */
@Composable
internal fun RoomLight(tilt: State<Offset>, focus: State<Float>, modifier: Modifier = Modifier) {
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
    LaunchedEffect(active, moving) {
        if (active && moving) {
            val first = withFrameMillis { it }
            while (true) {
                delay(33)
                seconds = withFrameMillis { ((it - first) % 600_000) / 1000f }
            }
        }
    }
    Box(modifier) {
        // Keep the light field on its own layer: drifting dust does not invalidate the full-screen shader.
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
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
                // Slow fall with a sway; wraps back to the top of the beam.
                val y = ((m.y + t * m.speed) % 1f) * size.height
                val spread = .08f + .34f * (y / size.height)
                val x = lampX + (m.x - .5f) * 2f * spread * size.width + sin(t * .4f + m.phase) * m.sway * size.width +
                    tilt.value.x * (2f + m.depth * 9f) * density
                // Bright in the middle of the cone, fading out at its edges; a short glint when it crosses the axis.
                val inBeam = (1f - abs(x - lampX) / (spread * size.width)).coerceIn(0f, 1f)
                val glint = ((sin(t * .9f + m.phase * 3f) - .93f) / .07f).coerceIn(0f, 1f) * inBeam
                val alpha = ((.06f + .26f * inBeam * inBeam) * (1f - p * .7f) + glint * .5f).coerceAtMost(.85f)
                val radius = (.55f + m.depth * 1.3f + glint * .8f) * density
                if (y > roomHeight * .9f) continue
                drawCircle(Color(0xFFFAD08E).copy(alpha = alpha * .35f), radius * 2.4f, Offset(x, y))
                drawCircle(Color(0xFFFFE2B0).copy(alpha = alpha), radius, Offset(x, y))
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


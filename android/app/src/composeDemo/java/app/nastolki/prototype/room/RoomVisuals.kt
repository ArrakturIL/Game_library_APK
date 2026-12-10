package app.nastolki.prototype.room

import android.content.Context
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.nastolki.prototype.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

internal val roomKurale = FontFamily(Font(R.font.kurale_regular))
internal val roomHand = FontFamily(Font(R.font.bad_script))
internal val roomHandTitle = FontFamily(Font(R.font.marck_script))
internal val roomSerif = FontFamily(Font(R.font.pt_serif), Font(R.font.pt_serif_bold, FontWeight.Bold))

// Material controls (text fields, dialog buttons, snackbars) share the book typeface.
internal val roomTypography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = roomKurale),
        displayMedium = t.displayMedium.copy(fontFamily = roomKurale),
        displaySmall = t.displaySmall.copy(fontFamily = roomKurale),
        headlineLarge = t.headlineLarge.copy(fontFamily = roomKurale),
        headlineMedium = t.headlineMedium.copy(fontFamily = roomKurale),
        headlineSmall = t.headlineSmall.copy(fontFamily = roomKurale),
        titleLarge = t.titleLarge.copy(fontFamily = roomKurale),
        titleMedium = t.titleMedium.copy(fontFamily = roomSerif),
        titleSmall = t.titleSmall.copy(fontFamily = roomSerif),
        bodyLarge = t.bodyLarge.copy(fontFamily = roomSerif),
        bodyMedium = t.bodyMedium.copy(fontFamily = roomSerif),
        bodySmall = t.bodySmall.copy(fontFamily = roomSerif),
        labelLarge = t.labelLarge.copy(fontFamily = roomSerif),
        labelMedium = t.labelMedium.copy(fontFamily = roomSerif),
        labelSmall = t.labelSmall.copy(fontFamily = roomSerif),
    )
}

internal val medalInk = Color(0xFF3A1D06)

internal val goldText = Color(0xFFFFE5A9)
internal val calmIvory = Color(0xFFF3E9D7)
internal val roomTitle = TextStyle(
    color = goldText, fontSize = 24.sp, fontFamily = roomHandTitle, fontWeight = FontWeight.Normal,
    textAlign = TextAlign.Center, shadow = Shadow(Color(0xEE231306), Offset(0f, 2f), 4f),
)
internal val roomCaption = roomTitle.copy(color = calmIvory, fontSize = 13.sp, fontFamily = roomKurale)

internal fun Modifier.roomPlace(rect: RoomRect): Modifier =
    absoluteOffset { IntOffset(rect.left.dp.roundToPx(), rect.top.dp.roundToPx()) }
        .wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true)
        .size(rect.width.coerceAtLeast(0f).dp, rect.height.coerceAtLeast(0f).dp)

@Composable
internal fun RoomArt(resource: Int, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Fit) =
    Image(painterResource(resource), null, modifier, contentScale = scale)

@Composable
internal fun RoomPlaque(title: String, modifier: Modifier = Modifier, brass: Boolean = false) {
    Box(modifier, contentAlignment = Alignment.Center) {
        RoomArt(if (brass) R.drawable.room_nameplate else R.drawable.room_plaque, Modifier.matchParentSize(), ContentScale.FillBounds)
        Text(title, modifier = Modifier.padding(horizontal = 24.dp), style = roomTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun RoomTool(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Int? = null, red: Boolean = false,
    enabled: Boolean = true, mark: String? = null, searchMark: Boolean = false,
    ageBadge: String? = null, ageMark: Boolean = false, selected: Boolean = false, dock: Boolean = false, iconModifier: Modifier = Modifier,
) {
    val touch = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
        .clickable(role = Role.Button, onClick = onClick, enabled = enabled)
    if (icon == null) Box(touch, contentAlignment = Alignment.Center) {
        RoomArt(if (red) R.drawable.room_redbtn else R.drawable.room_plaque, Modifier.matchParentSize(), ContentScale.FillBounds)
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (searchMark) Canvas(Modifier.size(17.dp)) {
                val pen = 1.8.dp.toPx()
                drawCircle(calmIvory, radius = size.width * .32f, center = Offset(size.width * .40f, size.height * .40f),
                    style = Stroke(pen))
                drawLine(calmIvory, Offset(size.width * .65f, size.height * .65f),
                    Offset(size.width * .91f, size.height * .91f), pen, StrokeCap.Round)
            }
            Text(label, style = roomCaption.copy(color = goldText, fontWeight = FontWeight.SemiBold))
        }
    } else Column(touch.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.height(if (mark == null && !dock) 34.dp else 43.dp).width(44.dp), contentAlignment = Alignment.Center) {
            if (ageBadge != null) {
                RoomArt(R.drawable.room_age_token, Modifier.matchParentSize())
                Text(ageBadge, Modifier.offset(y = (-1).dp), style = roomCaption.copy(
                    fontFamily = roomKurale, fontWeight = FontWeight.Normal, fontSize = 15.sp,
                    color = medalInk, shadow = null,
                ), maxLines = 1)
            } else if (dock) {
                RoomArt(R.drawable.room_roundbtn, Modifier.matchParentSize())
                if (icon != R.drawable.room_roundbtn) RoomArt(icon, Modifier.size(23.dp).then(iconModifier))
            } else if (ageMark) AgeArt(Modifier.matchParentSize()) else RoomArt(icon, Modifier.matchParentSize().then(iconModifier))
            mark?.let { Text(it, style = roomTitle.copy(fontSize = 26.sp)) }
        }
        if (selected && ageBadge == null) {
            Box(Modifier.fillMaxWidth().height(19.dp), contentAlignment = Alignment.Center) {
                RoomArt(R.drawable.room_nameplate, Modifier.matchParentSize(), ContentScale.FillBounds)
                Text(label, Modifier.padding(horizontal = 3.dp), style = roomCaption.copy(fontSize = 10.sp, color = goldText),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(label, style = roomCaption.copy(fontSize = 11.sp, color = if (selected) goldText else calmIvory), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun AgeArt(modifier: Modifier = Modifier) {
    // Two sizes cut from the original painted meeple, not a number that looks like a filter value.
    BoxWithConstraints(modifier) {
        val unit = minOf(maxWidth, maxHeight)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            RoomArt(R.drawable.room_meeple_blank, Modifier.offset(x = -unit * .16f).size(unit * .72f))
            RoomArt(R.drawable.room_meeple, Modifier.offset(x = unit * .22f, y = -unit * .01f).size(unit * .46f))
        }
    }
}

@Composable
internal fun rememberRoomTilt(): State<Offset> {
    val context = LocalContext.current
    val life = LocalLifecycleOwner.current.lifecycle
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context, life) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val matrix = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                SensorManager.getOrientation(matrix, orientation)
                val target = Offset((orientation[2] / .48f).coerceIn(-1f, 1f), (orientation[1] / .65f).coerceIn(-1f, 1f))
                tilt.value = tilt.value * .83f + target * .17f
            }
        }
        fun start() {
            val moving = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
            if (sensor != null && moving) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) start()
            if (event == Lifecycle.Event.ON_PAUSE) { manager.unregisterListener(listener); tilt.value = Offset.Zero }
        }
        life.addObserver(observer)
        onDispose { life.removeObserver(observer); manager.unregisterListener(listener) }
    }
    return tilt
}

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
                delay(42)
                seconds = withFrameMillis { ((it - first) % 90000) / 1000f }
            }
        }
    }
    Box(modifier) {
        // Keep the light field on its own layer: drifting dust does not invalidate the full-screen shader.
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
            val p = focus.value.coerceIn(0f, 1f)
            val ambient = tilt.value
            val center = Offset(size.width * (.46f + ambient.x * .045f), size.height * (.19f + .37f * p))
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0x66370700), Color(0xDD0D0704)),
                Offset(size.width * .5f, size.height * .43f), size.height * .73f))
            if (shader != null && Build.VERSION.SDK_INT >= 33) {
                drawIntoCanvas { shader.draw(it.nativeCanvas, center, size, p) }
            } else {
                drawRect(Brush.radialGradient(listOf(Color(0x30FFC677), Color.Transparent), center, size.width * .76f))
            }
        }
        if (active && moving) Canvas(Modifier.fillMaxWidth().fillMaxHeight(.46f).graphicsLayer()) {
            val p = focus.value.coerceIn(0f, 1f)
            val secondsNow = seconds
            val roomHeight = size.height / .46f
            repeat(11) { i ->
                val wave = secondsNow * (.31f + i * .016f) + i * 1.7f
                val x = size.width * (.23f + i * .052f + sin(wave.toDouble()).toFloat() * .032f)
                val y = roomHeight * (.12f + ((i * 17 % 29) / 96f) - (secondsNow * .004f % .08f))
                val sparkle = (.12f + (sin((wave * 2 + PI / 3)) + 1).toFloat() * .10f) * (1f - p * .7f)
                drawCircle(Color(0xFFF8C681).copy(alpha = sparkle), (0.7f + i % 3 * .16f).dp.toPx(), Offset(x, y))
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
        half4 main(float2 xy) {
            float2 delta = (xy-light)/radius;
            float d = length(delta * float2(1.08,0.71));
            float beam = 1.0-smoothstep(0.05,1.0,d);
            float edge = 1.0-smoothstep(0.0,0.35,abs(delta.x));
            float a = beam*(0.075+edge*0.065+focus*0.075);
            return half4(a,a*0.64,a*0.29,a);
        }
    """.trimIndent())
    private val paint = Paint().apply { shader = this@WarmLamp.shader }
    fun draw(canvas: android.graphics.Canvas, light: Offset, size: Size, focus: Float) {
        shader.setFloatUniform("light", light.x, light.y)
        shader.setFloatUniform("radius", size.width * .75f)
        shader.setFloatUniform("focus", focus)
        canvas.drawRect(0f,0f,size.width,size.height,paint)
    }
}

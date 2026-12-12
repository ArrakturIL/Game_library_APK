package app.nastolki.prototype.ui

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
    val tap = roomTap(if (red) Sfx.TOKEN else Sfx.CLICK, .2f)
    val touch = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
        .clickable(role = Role.Button, enabled = enabled) { tap(); onClick() }
    if (icon == null) Box(touch, contentAlignment = Alignment.Center) {
        RoomArt(if (red) R.drawable.room_redbtn else R.drawable.room_plaque, Modifier.matchParentSize(), ContentScale.FillBounds)
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (searchMark) RoomIcon(RoomIcon.SEARCH, calmIvory, Modifier.size(17.dp))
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

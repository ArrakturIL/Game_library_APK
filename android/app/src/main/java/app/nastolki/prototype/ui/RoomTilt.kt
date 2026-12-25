package app.nastolki.prototype.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.exp

/** False while something covers the room: nobody sees it lean, and the cover needs the phone's time. */
internal val LocalRoomLeans = compositionLocalOf { true }

/** False while the room is off the screen altogether (the toolbox table is in front of the camera). */
internal val LocalRoomShown = compositionLocalOf { true }

/** The moving room is drawn at an even 60 a second: a 120 Hz screen gets every second frame, never a mix. */
internal const val ROOM_FRAME_NANOS = 10_000_000L

/**
 * Turns the sensor's uneven steps into movement by the frame. The aim has a little play, so the tremor of a hand
 * holding the phone still does not keep the whole room, its lamps and its shadows moving.
 */
internal class TiltFollower {
    var at = Offset.Zero
        private set
    private var aim = Offset.Zero

    /** True when the room has somewhere to go. */
    fun point(raw: Offset): Boolean {
        aim = Offset(loose(aim.x, raw.x), loose(aim.y, raw.y))
        return aim != at
    }

    /** Moves on by [seconds]; false once it has arrived. */
    fun step(seconds: Float): Boolean {
        val next = at + (aim - at) * (1f - exp(-seconds.coerceIn(0f, .1f) / FOLLOW))
        val arrived = abs(aim.x - next.x) < ARRIVED && abs(aim.y - next.y) < ARRIVED
        at = if (arrived) aim else next
        return !arrived
    }

    fun reset() { aim = Offset.Zero; at = Offset.Zero }

    private fun loose(from: Float, to: Float) = from.coerceIn(to - PLAY, to + PLAY)

    internal companion object {
        /** About a third of a degree. */
        const val PLAY = .012f
        private const val FOLLOW = .30f
        private const val ARRIVED = .0015f
    }
}

/**
 * Never past one, and no wall there: a phone is held just where the lean used to run into its limit, so light and
 * shadows stopped dead and started again with every move of the hand.
 */
internal fun softLean(raw: Float): Float = raw / cbrt(1f + abs(raw * raw * raw))

@Composable
internal fun rememberRoomTilt(): State<Offset> {
    val context = LocalContext.current
    val life = LocalLifecycleOwner.current.lifecycle
    val leans = LocalRoomLeans.current && LocalRoomShown.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    val follower = remember { TiltFollower() }
    val wake = remember { Channel<Unit>(Channel.CONFLATED) }
    DisposableEffect(context, life, leans) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val matrix = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                SensorManager.getOrientation(matrix, orientation)
                if (follower.point(Offset(softLean(orientation[2] / .48f), softLean(orientation[1] / .65f))))
                    wake.trySend(Unit)
            }
        }
        fun start() {
            val moving = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
            // The UI rate is only 15 readings a second: the room moved in visible jerks (owner, 22.12).
            if (leans && sensor != null && moving) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        // Added to a resumed screen, the observer hears ON_RESUME at once.
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) start()
            if (event == Lifecycle.Event.ON_PAUSE) { manager.unregisterListener(listener); follower.reset(); tilt.value = Offset.Zero }
        }
        life.addObserver(observer)
        onDispose { life.removeObserver(observer); manager.unregisterListener(listener) }
    }
    LaunchedEffect(follower) {
        for (ignored in wake) {
            var last = withFrameNanos { it }
            do {
                val now = withFrameNanos { it }
                val going = if (now - last < ROOM_FRAME_NANOS) true
                    else follower.step((now - last) / 1e9f).also { tilt.value = follower.at; last = now }
            } while (going)
        }
    }
    return tilt
}

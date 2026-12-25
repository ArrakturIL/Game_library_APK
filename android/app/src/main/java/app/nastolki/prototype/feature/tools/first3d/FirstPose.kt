package app.nastolki.prototype.feature.tools.first3d

import app.nastolki.prototype.feature.room.case3d.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Where a meeple stands and how it moves this very moment. Lengths in room units, [lean] in degrees. */
internal data class MeeplePose(
    val x: Float, val y: Float, val turn: Float, val lean: Float, val high: Float, val wide: Float, val tall: Float,
    val color: Int, val dim: Float, val ring: Float, val pulse: Float,
)

/** The token on its way to the felt: [way] runs from 0, tossed, to 1, at rest (and a little past it). */
internal data class TokenPose(val x: Float, val y: Float, val way: Float)

/** Half of the feet's width: the meeple rocks on the edge of a foot, not on its middle. */
private const val FOOT = .38f
private const val TOKEN_HALF = .40f

private fun turned(degrees: Float) = degrees * PI.toFloat() / 180f

/** Column-major: standing at [at], turned about the vertical, rocked sideways on the outer foot, stretched. */
internal fun MeeplePose.matrix(at: Vec3): FloatArray {
    val roll = -turned(lean)
    val c = cos(roll); val s = sin(roll)
    val ct = cos(turn); val st = sin(turn)
    // The lower foot stays on the felt.
    val lift = high + abs(s) * FOOT * wide
    // Leaning is seen from the front: first the figure turns, then the whole of it rolls about the way to the viewer.
    return floatArrayOf(
        ct * c * wide, ct * s * wide, -st * wide, 0f,
        -s * tall, c * tall, 0f, 0f,
        st * c * wide, st * s * wide, ct * wide, 0f,
        at.x, at.y + lift, at.z, 1f,
    )
}

/** The token turns over in the air like a coin, rocks as it lands and lies still. */
internal fun TokenPose.matrix(at: Vec3): FloatArray {
    val left = 1f - way
    val tip = if (left > 0f) left * 3f * PI.toFloat() else left * 1.1f
    val c = cos(tip); val s = sin(tip)
    val high = 1.5f * left.coerceAtLeast(0f) * (1f + way) + abs(s) * TOKEN_HALF
    return floatArrayOf(1f, 0f, 0f, 0f, 0f, c, s, 0f, 0f, -s, c, 0f, at.x, at.y + high, at.z, 1f)
}

/** Lying on the felt at [at], [size] times as large. */
internal fun lying(at: Vec3, size: Float) = floatArrayOf(size, 0f, 0f, 0f, 0f, size, 0f, 0f, 0f, 0f, size, 0f, at.x, .006f, at.z, 1f)

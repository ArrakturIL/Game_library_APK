package app.nastolki.prototype.feature.room.case3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The approved "to the toolbox" move (owner, 11.12): turn 90° right, walk to the table, lean over the case,
 * unlatch, the lid springs open. Pure math so it can be tested; units and timings match the video draft and
 * android/tools/build-case-scene.py.
 */
internal object CaseTimeline {
    const val FOV = 50.0
    const val EYE = 1.2f
    const val TABLE_X = 2.05f
    const val TABLE_TOP = .78f
    const val CASE_LENGTH = .56f
    const val CASE_HEIGHT = .075f + .035f
    const val TAP = .45f
    const val TURN_START = .55f
    const val TURN_END = 1.55f
    const val WALK_START = 1.45f
    const val WALK_END = 2.65f
    const val LATCH = 2.75f
    const val LID = 2.95f
    const val END = 4.1f
    const val WALL_DISTANCE = 3f
    const val LID_LIFT = .3f
    const val LID_FALL = .28f
    val LID_UPRIGHT = (PI / 2).toFloat()
    val LID_OPEN = Math.toRadians(176.0).toFloat()
    val LID_BOUNCE = Math.toRadians(7.0).toFloat()

    /** Where the case should sit on screen when the camera stops: its height and centre, as fractions of the view. */
    data class Frame(val caseHeight: Float = 449f / 844f, val centerX: Float = .5f, val centerY: Float = 428f / 844f)

    data class Pose(val eye: Vec3, val forward: Vec3, val up: Vec3)

    fun pose(t: Float, aspect: Float, frame: Frame = Frame()): Pose {
        val turn = ease(clamp((t - TURN_START) / (TURN_END - TURN_START)))
        var q = Quat.IDENTITY.slerp(standing, turn)
        var eye = Vec3(0f, EYE - sin(PI.toFloat() * turn) * .03f, 0f)
        val walk = clamp((t - WALK_START) / (WALK_END - WALK_START))
        if (walk > 0f) {
            val e = ease(walk)
            val end = above(aspect, frame)
            val c1 = Vec3(.9f, EYE + .1f, 0f)
            val c2 = Vec3(TABLE_X - .35f, end.y + .15f, end.z)
            eye = bezier(Vec3(0f, EYE, 0f), c1, c2, end, e)
            q = standing.slerp(leaning, ease(clamp((walk - .08f) / .92f)))
        }
        return Pose(eye, q.rotate(Vec3(0f, 0f, -1f)), q.rotate(Vec3(0f, 1f, 0f)))
    }

    /** Camera right above the case, so the case fills [Frame.caseHeight] of the view at the given spot. */
    fun above(aspect: Float, frame: Frame): Vec3 {
        val half = tan(Math.toRadians(FOV / 2)).toFloat()
        val height = CASE_LENGTH / frame.caseHeight / (2f * half)
        val viewH = 2f * half * height
        // Screen up is +X (towards wall B), screen right is +Z.
        val x = TABLE_X + (frame.centerY - .5f) * viewH
        val z = -(frame.centerX - .5f) * viewH * aspect
        return Vec3(x, TABLE_TOP + .001f + CASE_HEIGHT + height, z)
    }

    /**
     * Where the shelves picture (wall A) lands on screen: corners top-left, top-right, bottom-right, bottom-left as
     * x,y fractions of the view, or null once it has turned out of sight. At t = 0 it fills the view exactly.
     */
    fun wall(t: Float, aspect: Float, frame: Frame = Frame()): FloatArray? {
        val p = pose(t, aspect, frame)
        val half = tan(Math.toRadians(FOV / 2)).toFloat()
        val h = WALL_DISTANCE * half; val w = h * aspect
        val right = cross(p.forward, p.up)
        val corners = listOf(Vec3(-w, EYE + h, -WALL_DISTANCE), Vec3(w, EYE + h, -WALL_DISTANCE),
            Vec3(w, EYE - h, -WALL_DISTANCE), Vec3(-w, EYE - h, -WALL_DISTANCE))
        val out = FloatArray(8)
        corners.forEachIndexed { i, c ->
            val v = c + p.eye * -1f
            val depth = dot(v, p.forward)
            if (depth < .3f) return null
            out[i * 2] = .5f + dot(v, right) / depth / (half * aspect) / 2
            out[i * 2 + 1] = .5f - dot(v, p.up) / depth / half / 2
        }
        if (out.filterIndexed { i, _ -> i % 2 == 0 }.all { it > 1.02f } || out.filterIndexed { i, _ -> i % 2 == 0 }.all { it < -.02f }) return null
        return out
    }

    private fun cross(a: Vec3, b: Vec3) = Vec3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)
    private fun dot(a: Vec3, b: Vec3) = a.x * b.x + a.y * b.y + a.z * b.z

    /**
     * Lid opening angle in radians. Unlatched, it lifts, passes upright, falls back under its own weight and lies
     * open on the table behind the case with a small bounce (owner, 12.12: the upright lid looked flat and off).
     * The way back ([closing]) has no bounce: the lid lifts and falls shut.
     */
    fun lid(t: Float, closing: Boolean = false): Float {
        val x = t - LID
        if (x <= 0f) return 0f
        val up = LID_LIFT; val fall = LID_FALL
        return when {
            x < up -> LID_UPRIGHT * easeOut(x / up)
            x < up + fall -> { val s = (x - up) / fall; LID_UPRIGHT + (LID_OPEN - LID_UPRIGHT) * s * s }
            closing -> LID_OPEN
            else -> { val y = x - up - fall; LID_OPEN - LID_BOUNCE * exp(-6f * y) * abs(sin(PI.toFloat() * y / .16f)) }
        }
    }

    /** When the falling lid touches the table (the knock). */
    val LID_LANDS = LID + LID_LIFT + LID_FALL

    fun latch(t: Float): Float {
        val x = t - LATCH
        if (x <= 0f) return 0f
        val wobble = sin(clamp(x / .25f) * PI.toFloat() * 3) * .12f * (1 - clamp(x / .25f))
        return Math.toRadians(-28.0).toFloat() * easeOut(clamp(x / .12f)) + wobble
    }

    /** How visible the shelves screen still is (it fades its buttons first, then turns away with the wall). */
    fun chrome(t: Float) = 1f - clamp((t - TURN_START + .05f) / .18f)

    /** The real toolbox screen fades in over the last frames, exactly on top of the 3D case. */
    fun reveal(t: Float) = clamp((t - 3.75f) / .35f)

    private val standing = Quat.axis(Vec3(0f, 1f, 0f), -PI.toFloat() / 2) * Quat.axis(Vec3(1f, 0f, 0f), -.18f)
    // Looking straight down, the top of the screen towards wall B (+X).
    private val leaning = Quat.basis(right = Vec3(0f, 0f, 1f), up = Vec3(1f, 0f, 0f), back = Vec3(0f, 1f, 0f))

    fun clamp(x: Float) = min(1f, max(0f, x))
    fun ease(x: Float) = if (x < .5f) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
    fun easeOut(x: Float) = 1 - (1 - x).pow(3)
    private fun bezier(a: Vec3, b: Vec3, c: Vec3, d: Vec3, s: Float): Vec3 {
        val u = 1 - s
        return a * (u * u * u) + b * (3 * s * u * u) + c * (3 * s * s * u) + d * (s * s * s)
    }
}

internal data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun times(k: Float) = Vec3(x * k, y * k, z * k)
}

internal data class Quat(val x: Float, val y: Float, val z: Float, val w: Float) {
    operator fun times(o: Quat) = Quat(
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w,
        w * o.w - x * o.x - y * o.y - z * o.z,
    )

    fun rotate(v: Vec3): Vec3 {
        val r = this * Quat(v.x, v.y, v.z, 0f) * Quat(-x, -y, -z, w)
        return Vec3(r.x, r.y, r.z)
    }

    fun slerp(to: Quat, s: Float): Quat {
        var dot = x * to.x + y * to.y + z * to.z + w * to.w
        val b = if (dot < 0) { dot = -dot; Quat(-to.x, -to.y, -to.z, -to.w) } else to
        if (dot > .9995f) return Quat(x + (b.x - x) * s, y + (b.y - y) * s, z + (b.z - z) * s, w + (b.w - w) * s).normalized()
        val theta = acos(dot); val sinT = sin(theta)
        val ka = sin((1 - s) * theta) / sinT; val kb = sin(s * theta) / sinT
        return Quat(x * ka + b.x * kb, y * ka + b.y * kb, z * ka + b.z * kb, w * ka + b.w * kb)
    }

    private fun normalized(): Quat { val n = sqrt(x * x + y * y + z * z + w * w); return Quat(x / n, y / n, z / n, w / n) }

    companion object {
        val IDENTITY = Quat(0f, 0f, 0f, 1f)
        fun axis(a: Vec3, angle: Float): Quat { val s = sin(angle / 2); return Quat(a.x * s, a.y * s, a.z * s, cos(angle / 2)) }

        /** From the camera's right, up and back (+Z) directions in world space. */
        fun basis(right: Vec3, up: Vec3, back: Vec3): Quat {
            val m00 = right.x; val m10 = right.y; val m20 = right.z
            val m01 = up.x; val m11 = up.y; val m21 = up.z
            val m02 = back.x; val m12 = back.y; val m22 = back.z
            val tr = m00 + m11 + m22
            return when {
                tr > 0 -> { val s = sqrt(tr + 1) * 2; Quat((m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, .25f * s) }
                m00 > m11 && m00 > m22 -> { val s = sqrt(1 + m00 - m11 - m22) * 2; Quat(.25f * s, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s) }
                m11 > m22 -> { val s = sqrt(1 + m11 - m00 - m22) * 2; Quat((m01 + m10) / s, .25f * s, (m12 + m21) / s, (m02 - m20) / s) }
                else -> { val s = sqrt(1 + m22 - m00 - m11) * 2; Quat((m02 + m20) / s, (m12 + m21) / s, .25f * s, (m10 - m01) / s) }
            }
        }
    }
}

internal fun Float.near(other: Float, eps: Float = 1e-3f) = abs(this - other) <= eps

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
    /** The upper edge of the open case over the table. */
    const val CASE_HEIGHT = .075f
    /** How far the camera leans back from straight down: the front of the case and the thickness of the things show. */
    val LEAN = Math.toRadians(22.0).toFloat()
    /** The near side of the case is closer to the eye and comes out wider than its place in the layout. */
    private const val ROOM = .9f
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
    val LID_BOUNCE = Math.toRadians(5.0).toFloat()

    /** Where the case should sit on screen when the camera stops: its height and centre, as fractions of the view. */
    data class Frame(val caseHeight: Float = 449f / 844f, val centerX: Float = .5f, val centerY: Float = 428f / 844f)

    data class Pose(val eye: Vec3, val forward: Vec3, val up: Vec3)

    fun pose(t: Float, aspect: Float, frame: Frame = Frame(), leanX: Float = 0f, leanY: Float = 0f): Pose {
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
        val pose = Pose(eye, q.rotate(Vec3(0f, 0f, -1f)), q.rotate(Vec3(0f, 1f, 0f)))
        val leans = ease(clamp((t - WALK_END) / (END - WALK_END)))
        return if (leans <= 0f || leanX == 0f && leanY == 0f) pose else leaned(pose, distance(frame), leanX * leans, leanY * leans)
    }

    /** The phone leans: the eye moves aside, still looking at the same spot of the case. */
    private fun leaned(p: Pose, away: Float, x: Float, y: Float): Pose {
        val right = p.forward.cross(p.up)
        val eye = p.eye + right * (x.coerceIn(-1f, 1f) * away * .10f) + p.up * (y.coerceIn(-1f, 1f) * away * .05f)
        val forward = (p.eye + p.forward * away + eye * -1f).normalized()
        return Pose(eye, forward, forward.cross(p.up).cross(forward).normalized())
    }

    /** From the eye to the middle of the case when the camera has stopped. */
    private fun distance(frame: Frame) =
        CASE_LENGTH * cos(LEAN) / (frame.caseHeight * ROOM) / (2f * tan(Math.toRadians(FOV / 2)).toFloat())

    /** Camera over the case, so the case fills [Frame.caseHeight] of the view at the given spot. */
    fun above(aspect: Float, frame: Frame): Vec3 {
        val away = distance(frame)
        val viewH = 2f * tan(Math.toRadians(FOV / 2)).toFloat() * away
        // Screen up is +X (towards wall B), screen right is +Z.
        return Vec3(TABLE_X, TABLE_TOP + .001f + CASE_HEIGHT, 0f) + back * away + up * ((frame.centerY - .5f) * viewH) +
            Vec3(0f, 0f, -(frame.centerX - .5f) * viewH * aspect)
    }

    /** Where [v] lands on screen, as x,y fractions of the view. */
    fun onScreen(v: Vec3, p: Pose, aspect: Float): Pair<Float, Float> {
        val half = tan(Math.toRadians(FOV / 2)).toFloat()
        val ray = v + p.eye * -1f
        val depth = ray.dot(p.forward)
        return Pair(.5f + ray.dot(p.forward.cross(p.up)) / depth / (half * aspect) / 2, .5f - ray.dot(p.up) / depth / half / 2)
    }

    /** The way the eye looks through the point [x],[y] of the view; as long as one unit of depth. */
    fun ray(x: Float, y: Float, p: Pose, aspect: Float): Vec3 {
        val half = tan(Math.toRadians(FOV / 2)).toFloat()
        return p.forward + p.forward.cross(p.up) * ((x - .5f) * 2 * half * aspect) + p.up * ((.5f - y) * 2 * half)
    }

    /** A point of the case painting (pixels, 900 wide) at the height [h] over the table. */
    fun inCase(x: Float, y: Float, h: Float) =
        Vec3(TABLE_X - (y - 558.5f) * CASE_PIXEL, TABLE_TOP + .001f + h, (x - 450f) * CASE_PIXEL)

    const val CASE_PIXEL = CASE_LENGTH / 1117f

    /**
     * Where the shelves picture (wall A) lands on screen: corners top-left, top-right, bottom-right, bottom-left as
     * x,y fractions of the view, or null once it has turned out of sight. At t = 0 it fills the view exactly.
     */
    fun wall(t: Float, aspect: Float, frame: Frame = Frame()): FloatArray? {
        val p = pose(t, aspect, frame)
        val half = tan(Math.toRadians(FOV / 2)).toFloat()
        val h = WALL_DISTANCE * half; val w = h * aspect
        val right = p.forward.cross(p.up)
        val corners = listOf(Vec3(-w, EYE + h, -WALL_DISTANCE), Vec3(w, EYE + h, -WALL_DISTANCE),
            Vec3(w, EYE - h, -WALL_DISTANCE), Vec3(-w, EYE - h, -WALL_DISTANCE))
        val out = FloatArray(8)
        corners.forEachIndexed { i, c ->
            val v = c + p.eye * -1f
            val depth = v.dot(p.forward)
            if (depth < .3f) return null
            out[i * 2] = .5f + v.dot(right) / depth / (half * aspect) / 2
            out[i * 2 + 1] = .5f - v.dot(p.up) / depth / half / 2
        }
        if (out.filterIndexed { i, _ -> i % 2 == 0 }.all { it > 1.02f } || out.filterIndexed { i, _ -> i % 2 == 0 }.all { it < -.02f }) return null
        return out
    }

    /**
     * Lid opening angle in radians. Unlatched, it springs up, slows while passing upright (never stops), falls back
     * under its own weight and lands on the table behind the case with one small hop (owner, 12.12: the old lid
     * stopped dead at upright and then dropped, which looked torn). One continuous speed curve, see [lidCurve].
     * The way back ([closing]) has no hop: the lid lifts and falls shut.
     */
    fun lid(t: Float, closing: Boolean = false): Float {
        val x = t - LID
        if (x <= 0f) return 0f
        val span = LID_LIFT + LID_FALL
        if (x < span) return LID_OPEN * sample(x / span)
        if (closing) return LID_OPEN
        val y = x - span
        return LID_OPEN - when {
            y < HOP -> LID_BOUNCE * sin(PI.toFloat() * y / HOP)
            y < HOP + HOP2 -> LID_BOUNCE * .3f * sin(PI.toFloat() * (y - HOP) / HOP2)
            else -> 0f
        }
    }

    private const val HOP = .15f
    private const val HOP2 = .08f

    /**
     * Share of the opening done at s in 0..1: the integral of a speed that eases in over the first tenth (the
     * spring lets go), is quick at both ends and slowest at the top, (1 + .65 cos 2πs).
     */
    private val lidCurve: FloatArray by lazy {
        val n = 256; val out = FloatArray(n + 1); var sum = 0f
        for (i in 1..n) {
            val s = (i - .5f) / n
            val ramp = clamp(s / .1f).let { it * it * (3 - 2 * it) }
            sum += ramp * (1f + .65f * cos(2 * PI.toFloat() * s)) / n
            out[i] = sum
        }
        for (i in out.indices) out[i] /= sum
        out
    }

    private fun sample(s: Float): Float {
        val f = clamp(s) * (lidCurve.size - 1); val i = f.toInt().coerceAtMost(lidCurve.size - 2)
        return lidCurve[i] + (lidCurve[i + 1] - lidCurve[i]) * (f - i)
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
    // Looking down from the viewer's side of the table, the top of the screen towards wall B (+X).
    private val up = Vec3(cos(LEAN), sin(LEAN), 0f)
    private val back = Vec3(-sin(LEAN), cos(LEAN), 0f)
    private val leaning = Quat.basis(right = Vec3(0f, 0f, 1f), up = up, back = back)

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
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun normalized() = this * (1f / sqrt(dot(this)))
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

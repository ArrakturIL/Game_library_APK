package app.nastolki.prototype.feature.room

import app.nastolki.prototype.ui.RoomRect

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal class P3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: P3) = P3(x + o.x, y + o.y, z + o.z)
    operator fun times(k: Float) = P3(x * k, y * k, z * k)
    fun dot(o: P3) = x * o.x + y * o.y + z * o.z
}

/** Unit quaternion; screen axes: x right, y down, z toward the viewer. */
internal class Q(val w: Float, val x: Float, val y: Float, val z: Float) {
    operator fun times(o: Q) = Q(
        w * o.w - x * o.x - y * o.y - z * o.z, w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x, w * o.z + x * o.y - y * o.x + z * o.w,
    )

    fun rotate(v: P3): P3 {
        val tx = 2 * (y * v.z - z * v.y); val ty = 2 * (z * v.x - x * v.z); val tz = 2 * (x * v.y - y * v.x)
        return P3(v.x + w * tx + (y * tz - z * ty), v.y + w * ty + (z * tx - x * tz), v.z + w * tz + (x * ty - y * tx))
    }

    fun slerp(to: Q, t: Float): Q {
        var d = w * to.w + x * to.x + y * to.y + z * to.z
        val s = if (d < 0f) -1f else 1f
        d = abs(d)
        if (d > .9995f) return norm(Q(w + (to.w * s - w) * t, x + (to.x * s - x) * t, y + (to.y * s - y) * t, z + (to.z * s - z) * t))
        val a = acos(d); val k0 = sin((1 - t) * a) / sin(a); val k1 = s * sin(t * a) / sin(a)
        return Q(w * k0 + to.w * k1, x * k0 + to.x * k1, y * k0 + to.y * k1, z * k0 + to.z * k1)
    }

    companion object {
        fun axis(ax: Float, ay: Float, az: Float, angle: Float): Q {
            val s = sin(angle / 2)
            return Q(cos(angle / 2), ax * s, ay * s, az * s)
        }
        private fun norm(q: Q): Q {
            val l = sqrt(q.w * q.w + q.x * q.x + q.y * q.y + q.z * q.z)
            return Q(q.w / l, q.x / l, q.y / l, q.z / l)
        }
    }
}

/** Where the box is: centre on screen (px), height toward the viewer (px), size of one cover width (px), turn. */
internal class BoxPose(val x: Float, val y: Float, val z: Float, val scale: Float, val q: Q)

/**
 * The approved box film (game-box-v3) as plain math, so tests can check it: the spine slides out of the shelf and
 * tips, the box flies on an arc while it turns, and lands lying on the felt with the cover up, tilted back so the
 * spine shows under it; a tiny hop and wobble on landing. Box units: cover width 1, height 1/aspect, thickness [thick].
 */
internal class BoxFlight(
    private val aspect: Float,
    private val thick: Float,
    private val source: RoomRect,
    private val target: RoomRect,
) {
    val w = 1f
    val h = 1f / aspect
    val t = thick

    /** Scale that keeps the lying box (cover plus the visible spine strip) inside the target box. */
    val restScale = min(target.width / w, target.height / (h * cos(TILT) + t * sin(TILT)))
    private val startScale = source.height / w

    fun pose(progress: Float, land: Float, settle: Pair<Float, Float> = 0f to 0f): BoxPose {
        val p = progress.coerceIn(0f, 1f)
        val pull = (p / .30f).coerceIn(0f, 1f)
        val fly = ((p - .22f) / .78f).coerceIn(0f, 1f)
        val e = ease(fly)
        val px = source.centerX; val py = source.centerY - pull * source.height * .18f
        val fx = target.centerX + settle.first; val fy = target.centerY + settle.second
        val cx = (px + fx) / 2; val cy = min(py, fy) - target.height * .55f
        val x = (1 - e) * (1 - e) * px + 2 * e * (1 - e) * cx + e * e * fx
        var y = (1 - e) * (1 - e) * py + 2 * e * (1 - e) * cy + e * e * fy
        val z = pull * source.height * 1.2f * (1 - e) + sin(PI.toFloat() * e) * target.height * .9f
        val tip = Q.axis(1f, 0f, 0f, -.30f * sin(PI.toFloat() * pull * .8f)) * SHELF
        var q = Q.axis(0f, 0f, 1f, -.25f * sin(PI.toFloat() * fly)) * tip.slerp(REST, ease(((fly - .05f) / .9f).coerceIn(0f, 1f)))
        val ts = land.coerceIn(0f, 1f) * .65f
        if (land < 1f && fly >= 1f) {
            y -= abs(sin(ts * 22f)) * exp(-ts * 14f) * target.height * .06f
            q = q * Q.axis(1f, 0f, 0f, sin(ts * 26f) * exp(-ts * 12f) * .06f) * Q.axis(0f, 0f, 1f, sin(ts * 19f) * exp(-ts * 12f) * .035f)
        }
        return BoxPose(x, y, z, startScale + (restScale - startScale) * e, q)
    }

    /** The eight corners of the box at [pose], in screen space before perspective. */
    fun corners(pose: BoxPose): List<P3> = CORNERS.map { (sx, sy, sz) ->
        P3(pose.x, pose.y, pose.z) + pose.q.rotate(P3(sx * w / 2, sy * h / 2, sz * t / 2) * pose.scale)
    }

    companion object {
        val TILT = (38.0 * PI / 180).toFloat()
        /** On the shelf: the spine (+y face) looks at the viewer, the cover's width runs up the shelf. */
        val SHELF = Q.axis(0f, 0f, 1f, (-PI / 2).toFloat()) * Q.axis(1f, 0f, 0f, (PI / 2).toFloat())
        /** On the table: cover toward the viewer, the top edge leaning away. */
        val REST = Q.axis(1f, 0f, 0f, TILT)
        val CORNERS = listOf(
            Triple(-1f, -1f, -1f), Triple(1f, -1f, -1f), Triple(1f, 1f, -1f), Triple(-1f, 1f, -1f),
            Triple(-1f, -1f, 1f), Triple(1f, -1f, 1f), Triple(1f, 1f, 1f), Triple(-1f, 1f, 1f),
        )
        fun ease(x: Float) = if (x < .5f) 4 * x * x * x else 1 - (-2 * x + 2).let { it * it * it } / 2
    }
}

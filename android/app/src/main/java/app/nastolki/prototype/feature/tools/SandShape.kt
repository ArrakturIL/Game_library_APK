package app.nastolki.prototype.feature.tools

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * Geometry of the sand inside the 246 × 500 hourglass picture (same inner profile as src/scene/sand.ts).
 * At rest the sand fills each bulb by volume (a body of revolution); while the glass turns over, each bulb's
 * sand keeps its amount and its surface stays level with the screen, so the sand slides along the glass.
 */

internal const val GLASS_W = 246f
internal const val GLASS_H = 500f
internal const val GLASS_CX = GLASS_W / 2
internal const val GLASS_NECK = 269f

private val profile = listOf(
    118 to 34f, 124 to 52f, 132 to 62f, 145 to 67f, 160 to 68f, 180 to 66f,
    198 to 60f, 212 to 51f, 226 to 39f, 240 to 25f, 252 to 13f, 261 to 7f, 267 to 4.5f,
    271 to 4.5f, 277 to 8f, 286 to 16f, 298 to 29f, 312 to 44f, 328 to 57f, 346 to 66f,
    366 to 70f, 384 to 70f, 398 to 66f, 408 to 57f, 415 to 44f, 420 to 26f, 422 to 12f,
)

internal fun glassHalfWidth(y: Float): Float {
    if (y <= profile.first().first || y >= profile.last().first) return 0f
    val i = profile.indexOfFirst { it.first >= y }.coerceAtLeast(1)
    val (y0, w0) = profile[i - 1]
    val (y1, w1) = profile[i]
    val t = ((y - y0) / (y1 - y0)).coerceIn(0f, 1f)
    return w0 + (w1 - w0) * t * t * (3f - 2f * t)
}

/** One bulb of the glass, rows [top]..[bottom] of the picture. */
internal class SandBulb(val top: Int, val bottom: Int) {
    val depth = bottom - top
    /** Outline of the bulb, clockwise: down the left wall, up the right one. */
    val outline: List<Offset> = buildList {
        for (y in top..bottom) add(Offset(GLASS_CX - glassHalfWidth(y.toFloat()), y.toFloat()))
        for (y in bottom downTo top) add(Offset(GLASS_CX + glassHalfWidth(y.toFloat()), y.toFloat()))
    }
    private val down = volumes(1)
    private val up = volumes(-1)
    val capacity get() = down.last()

    /** Floor of the bulb when gravity points to larger y (g = 1) or smaller y (g = −1). */
    fun floor(g: Int) = if (g == 1) bottom.toFloat() else top.toFloat()
    fun at(g: Int, u: Float) = floor(g) - g * u.coerceIn(0f, depth.toFloat())

    private fun volumes(g: Int) = FloatArray(depth + 1).also { acc ->
        for (i in 1..depth) {
            val w = glassHalfWidth(floor(g) - g * (i - .5f))
            acc[i] = acc[i - 1] + w * w
        }
    }

    /** Height of the sand above the floor that holds [volume]. */
    fun level(g: Int, volume: Float): Float {
        val acc = if (g == 1) down else up
        val v = volume.coerceIn(0f, acc.last())
        if (v <= 0f) return 0f
        val i = acc.indexOfFirst { it >= v }.coerceAtLeast(1)
        return i - 1 + (v - acc[i - 1]) / (acc[i] - acc[i - 1]).coerceAtLeast(1e-4f)
    }

    /** Flat-section area of the part of the bulb where p·n ≥ c. */
    fun area(n: Offset, c: Float): Float {
        var sum = 0f
        for (y in top until bottom) {
            val yc = y + .5f
            val hw = glassHalfWidth(yc)
            val l = GLASS_CX - hw
            val r = GLASS_CX + hw
            val rest = c - n.y * yc
            sum += when {
                abs(n.x) < 1e-5f -> if (rest <= 0f) r - l else 0f
                n.x > 0f -> (r - max(l, rest / n.x)).coerceAtLeast(0f)
                else -> (min(r, rest / n.x) - l).coerceAtLeast(0f)
            }
        }
        return sum
    }

    /** Threshold c so that the sand (p·n ≥ c) has the given flat [target] area. */
    fun threshold(n: Offset, target: Float): Float {
        var lo = outline.minOf { it.x * n.x + it.y * n.y }
        var hi = outline.maxOf { it.x * n.x + it.y * n.y }
        repeat(22) {
            val mid = (lo + hi) / 2
            if (area(n, mid) > target) lo = mid else hi = mid
        }
        return (lo + hi) / 2
    }
}

internal val topBulb = SandBulb(118, 267)
internal val bottomBulb = SandBulb(271, 422)
/** All the sand fills this much of the smaller bulb, as in the PWA. */
internal val sandVolume = min(topBulb.capacity, bottomBulb.capacity) * .72f

/** Part of a polygon on the side p·n ≥ c (Sutherland–Hodgman), and the points where it was cut. */
internal fun clipHalf(poly: List<Offset>, n: Offset, c: Float): Pair<List<Offset>, List<Offset>> {
    val out = ArrayList<Offset>(poly.size + 4)
    val cuts = ArrayList<Offset>(4)
    fun side(p: Offset) = p.x * n.x + p.y * n.y - c
    for (i in poly.indices) {
        val a = poly[i]
        val b = poly[(i + 1) % poly.size]
        val sa = side(a)
        val sb = side(b)
        if (sa >= 0f) out += a
        if ((sa >= 0f) != (sb >= 0f)) {
            val t = sa / (sa - sb)
            val p = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            out += p
            cuts += p
        }
    }
    return out to cuts
}

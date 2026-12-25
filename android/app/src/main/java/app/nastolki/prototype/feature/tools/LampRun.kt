package app.nastolki.prototype.feature.tools

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/**
 * The lamp's run round [n] meeples as one pushed, heavy thing: it slows down by itself, comes to rest a little past
 * the chosen one or a little short of it, hangs there and swings back. Places are counted along the ring; 0 is the
 * meeple it starts from.
 *
 * [winner]: place in the ring; [laps]: whole rounds before it; [miss]: where it hangs, in places from the chosen one.
 */
internal class LampRun(private val n: Int, winner: Int, laps: Int, private val miss: Float) {
    private val end = (laps * n + winner).toFloat()
    private val roll = 1.5f + .16f * end.coerceAtMost(18f)

    /** Seconds until it stands still over the chosen one. */
    val length = roll + SWING

    /** Place at [t] seconds: grows past [n] as it goes round. */
    fun at(t: Float): Float {
        if (n < 2) return 0f
        val hang = end + miss
        if (t < roll) return hang * (1f - (1f - t / roll).coerceIn(0f, 1f).pow(2.6f))
        val s = t - roll
        if (s >= SWING) return end
        // Back to the chosen one: slowly at first, a touch too far, then still.
        val calm = exp(-3.4f * s)
        return end + miss * calm * (cos(4.6f * s) + .74f * sin(4.6f * s)) * (1f - (s / SWING).pow(4))
    }

    fun nearest(t: Float): Int = floor(at(t) + .5f).toInt().mod(n)

    /** Places per second. */
    fun speed(t: Float): Float = (at(t + .02f) - at(t)) / .02f

    private companion object { const val SWING = 1.35f }
}

/** The lamp's way through the [stops], one after another and round again, without corners. */
internal fun lampWay(stops: List<Offset>, place: Float): Offset {
    val n = stops.size
    if (n == 0) return Offset.Zero
    if (n == 1) return stops[0]
    val i = floor(place).toInt()
    val t = place - i
    val a = stops[i.mod(n)]
    val b = stops[(i + 1).mod(n)]
    if (n == 2) {
        // Between two it goes there over one side and back over the other, as a lamp swung in a circle.
        val along = (1f - cos(PI.toFloat() * t)) / 2f
        val gap = b - a
        return a + gap * along + Offset(-gap.y, gap.x) * (.22f * sin(PI.toFloat() * t))
    }
    val before = stops[(i - 1).mod(n)]
    val after = stops[(i + 2).mod(n)]
    val t2 = t * t
    val t3 = t2 * t
    return (a * 2f + (b - before) * t + (before * 2f - a * 5f + b * 4f - after) * t2 + (a * 3f - before - b * 3f + after) * t3) * .5f
}

/** How long each of 3-2-1 stays, ms: hearts beat faster towards the end. */
internal val COUNT_BEATS = longArrayOf(720L, 580L, 430L)

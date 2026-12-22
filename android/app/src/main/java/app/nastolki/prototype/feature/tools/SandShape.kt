package app.nastolki.prototype.feature.tools

import kotlin.math.abs

/*
 * Geometry of the sand inside the hourglass picture (android/tools/hourglass_art.py): two equal bulbs, so it is measured
 * once, from the neck to the floor. The grains themselves live in PartySand.kt; this is only the outline they move inside.
 */

internal const val GLASS_W = 246f
internal const val GLASS_H = 455f
internal const val GLASS_CX = GLASS_W / 2
internal const val GLASS_NECK = GLASS_H / 2
/** From the neck to the floor of a bulb. */
internal const val GLASS_DEEP = 164f

// The last points are the near edge of the round floor.
private val profile = listOf(
    0f to 4.4f, 3f to 4.8f, 8f to 8f, 17f to 16f, 29f to 29f, 43f to 44f, 59f to 57f, 77f to 66f, 97f to 70f, 115f to 70f,
    129f to 67f, 138f to 63f, 148f to 57f, 154f to 51f, 158f to 46f, 161f to 38f, 163f to 24f, GLASS_DEEP to 8f,
)

internal fun glassHalfWidth(at: Float): Float {
    val y = abs(at - GLASS_NECK)
    if (y >= GLASS_DEEP) return 0f
    val i = profile.indexOfFirst { it.first >= y }.coerceAtLeast(1)
    val (y0, w0) = profile[i - 1]
    val (y1, w1) = profile[i]
    // One smooth curve through the measured points: straight or stepped pieces between them would show at the sand's edge.
    fun lean(k: Int): Float {
        val a = profile[(k - 1).coerceAtLeast(0)]
        val b = profile[(k + 1).coerceAtMost(profile.lastIndex)]
        return (b.second - a.second) / (b.first - a.first)
    }
    val span = y1 - y0
    val t = ((y - y0) / span).coerceIn(0f, 1f)
    val t2 = t * t
    val t3 = t2 * t
    return ((2 * t3 - 3 * t2 + 1) * w0 + (t3 - 2 * t2 + t) * span * lean(i - 1) + (3 * t2 - 2 * t3) * w1 +
        (t3 - t2) * span * lean(i)).coerceAtLeast(0f)
}

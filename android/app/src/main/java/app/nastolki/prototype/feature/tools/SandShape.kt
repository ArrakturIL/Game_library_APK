package app.nastolki.prototype.feature.tools


/*
 * Geometry of the sand inside the 246 × 500 hourglass picture (same inner profile as src/scene/sand.ts).
 * The grains themselves live in PartySand.kt; this is only the inner outline they move inside.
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

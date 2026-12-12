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
    val t = ((y - y0) / (y1 - y0)).coerceIn(0f, 1f)
    return w0 + (w1 - w0) * t * t * (3f - 2f * t)
}

package app.nastolki.prototype.feature.tools

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.random.Random

private const val GLASS_WIDTH = 246f
private const val GLASS_HEIGHT = 500f
private const val CENTER = GLASS_WIDTH / 2
private const val NECK = 269f

// Same 246 × 500 asset and inner glass coordinates as src/scene/sand.ts.
private val profile = listOf(
    118 to 34f, 124 to 52f, 132 to 62f, 145 to 67f, 160 to 68f, 180 to 66f,
    198 to 60f, 212 to 51f, 226 to 39f, 240 to 25f, 252 to 13f, 261 to 7f, 267 to 4.5f,
    271 to 4.5f, 277 to 8f, 286 to 16f, 298 to 29f, 312 to 44f, 328 to 57f, 346 to 66f,
    366 to 70f, 384 to 70f, 398 to 66f, 408 to 57f, 415 to 44f, 420 to 26f, 422 to 12f,
)

private fun halfWidth(y: Float): Float {
    if (y < profile.first().first || y > profile.last().first) return 0f
    val i = profile.indexOfFirst { it.first >= y }.coerceAtLeast(1)
    val (y0, w0) = profile[i - 1]
    val (y1, w1) = profile[i]
    val t = ((y - y0) / (y1 - y0)).coerceIn(0f, 1f)
    return w0 + (w1 - w0) * t * t * (3f - 2f * t)
}

private class Bulb(private val range: IntRange, val gravity: Int) {
    val floor = if (gravity == 1) range.last.toFloat() else range.first.toFloat()
    val depth = range.last - range.first
    private val volume = FloatArray(depth + 1).also { acc ->
        for (i in 1..depth) {
            val w = halfWidth(at(i - .5f))
            acc[i] = acc[i - 1] + w * w
        }
    }
    val capacity get() = volume.last()

    fun at(u: Float) = floor - gravity * u.coerceIn(0f, depth.toFloat())

    fun fill(amount: Float): Float {
        val target = amount.coerceIn(0f, capacity)
        if (target == 0f) return 0f
        val i = volume.indexOfFirst { it >= target }
        return i - 1 + (target - volume[i - 1]) / (volume[i] - volume[i - 1])
    }
}

private val normal = Bulb(118..267, 1) to Bulb(271..422, 1)
private val upsideDown = Bulb(271..422, -1) to Bulb(118..267, -1)
private val fullVolume = minOf(normal.first.capacity, normal.second.capacity,
    upsideDown.first.capacity, upsideDown.second.capacity) * .72f
private val grains = Random(811).let { random ->
    List(1100) { Offset(45f + random.nextFloat() * 156f, 117f + random.nextFloat() * 305f) }
}
private val grainColors = listOf(Color(0xFFDAB06A), Color(0xFFA9773C), Color(0xFFF4D494), Color(0xFFBE8C48))

internal fun DrawScope.drawPartySand(remainingFraction: Float, reversed: Boolean, running: Boolean, elapsedMillis: Long) {
    val (upper, lower) = if (reversed) upsideDown else normal
    val px = size.width / GLASS_WIDTH
    val py = size.height / GLASS_HEIGHT
    val fraction = remainingFraction.coerceIn(0f, 1f)
    fun render(bulb: Bulb, portion: Float, upperBulb: Boolean): Float {
        val depth = bulb.fill(fullVolume * portion)
        if (depth < .08f) return bulb.floor
        val steps = ceil(depth).toInt().coerceAtLeast(1)
        val profileWidth = halfWidth(bulb.at(depth))
        val slope = if (upperBulb) -min(14f, depth * .62f) else min(18f, depth * .48f)
        val surface = Array(25) { i ->
            val t = -1f + i / 12f
            val amount = depth + slope * (if (upperBulb) 1f - t * t else 1f - abs(t))
            val y = bulb.at(amount)
            val w = min(profileWidth, halfWidth(y))
            Offset((CENTER + t * w) * px, y * py)
        }
        val sand = Path().apply {
            moveTo(CENTER * px, bulb.floor * py)
            for (i in 0..steps) {
                val y = bulb.at(depth * i / steps)
                lineTo((CENTER - halfWidth(y)) * px, y * py)
            }
            surface.forEach { lineTo(it.x, it.y) }
            for (i in steps downTo 0) {
                val y = bulb.at(depth * i / steps)
                lineTo((CENTER + halfWidth(y)) * px, y * py)
            }
            close()
        }
        clipPath(sand) {
            drawRect(Brush.horizontalGradient(
                .17f to Color(0xFFA66F39), .34f to Color(0xFFC89654), .48f to Color(0xFFE6BF7A),
                .62f to Color(0xFFD3A362), .84f to Color(0xFF986033),
                startX = 0f, endX = size.width,
            ))
            val surfaceY = surface[12].y / py
            val from = minOf(bulb.floor, surfaceY, bulb.at(depth))
            val until = maxOf(bulb.floor, surfaceY, bulb.at(depth))
            grains.forEachIndexed { i, grain ->
                if (grain.y in from..until) drawCircle(
                    grainColors[i % grainColors.size].copy(alpha = .58f),
                    (.38f + (i % 5) * .07f) * px,
                    Offset(grain.x * px, grain.y * py),
                )
            }
            drawPath(Path().apply {
                moveTo(surface.first().x, surface.first().y)
                surface.drop(1).forEach { lineTo(it.x, it.y) }
            }, Color(0xB4FFE4AC), style = Stroke(1.25f * px))
        }
        return surface[12].y / py
    }
    val lowerSurface = render(lower, 1f - fraction, upperBulb = false)
    render(upper, fraction, upperBulb = true)
    if (running && fraction > 0f) {
        repeat(17) { i ->
            val t = ((elapsedMillis / 360f + i * .137f) % 1f + 1f) % 1f
            val x = CENTER + ((i * 11 % 9) - 4) * (.18f + t * .62f)
            val y = NECK + (lowerSurface - NECK) * t * t
            drawCircle(grainColors[(i + 2) % grainColors.size], (.58f + (i % 4) * .18f) * px, Offset(x * px, y * py))
        }
    }
}

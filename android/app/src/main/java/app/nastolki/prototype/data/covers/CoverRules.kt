package app.nastolki.prototype.data.covers

import java.net.URI
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/** Same ARGB sample and weights as the PWA's 24 × 24 canvas. */
internal fun pickCoverColor(pixels: IntArray): Int? {
    var r = 0.0
    var g = 0.0
    var b = 0.0
    var total = 0.0
    for (pixel in pixels) {
        if ((pixel ushr 24) < 128) continue
        val red = pixel ushr 16 and 255
        val green = pixel ushr 8 and 255
        val blue = pixel and 255
        val high = maxOf(red, green, blue)
        val low = minOf(red, green, blue)
        val light = (high + low) / 2.0
        if (light > 235 || light < 20) continue
        val saturation = if (high == 0) 0.0 else (high - low).toDouble() / high
        val weight = .15 + saturation * saturation * 3
        r += red * weight
        g += green * weight
        b += blue * weight
        total += weight
    }
    if (total == 0.0) return null
    return (0xff shl 24) or ((r / total).roundToInt() shl 16) or
        ((g / total).roundToInt() shl 8) or (b / total).roundToInt()
}

internal fun coverInk(color: Int): Int {
    fun linear(byte: Int): Double {
        val channel = byte / 255.0
        return if (channel <= .03928) channel / 12.92 else ((channel + .055) / 1.055).pow(2.4)
    }
    val luma = .2126 * linear(color ushr 16 and 255) +
        .7152 * linear(color ushr 8 and 255) + .0722 * linear(color and 255)
    return if (luma > .32) 0xff2a1a0a.toInt() else 0xfff7e8c8.toInt()
}

internal fun coverThumbnailSize(width: Int, height: Int): Pair<Int, Int> {
    val scale = minOf(1.0, 480.0 / minOf(width, height))
    return (width * scale).roundToInt().coerceAtLeast(1) to
        (height * scale).roundToInt().coerceAtLeast(1)
}

internal enum class CoverRoute { Proxy, Direct }

private val proxyHosts = setOf("geekdo-images.com", "wikimedia.org", "gameupc.com")

internal fun coverRoute(value: String): CoverRoute? {
    if (value.length > 8192) return null
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.ROOT) ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.rawUserInfo != null ||
        uri.port !in listOf(-1, 443) || host.endsWith(".local") || '.' !in host ||
        host.all { it.isDigit() || it == '.' }) return null
    return if (proxyHosts.any { host == it || host.endsWith(".$it") }) CoverRoute.Proxy else CoverRoute.Direct
}

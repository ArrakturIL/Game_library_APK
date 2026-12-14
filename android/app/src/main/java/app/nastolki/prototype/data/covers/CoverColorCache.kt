package app.nastolki.prototype.data.covers

import android.content.Context
import android.graphics.Bitmap

private const val COLOR_CACHE = "box-cover-color-v1"

internal fun persistedCoverColors(context: Context, urls: List<String>): Map<String, Int?> {
    val prefs = context.getSharedPreferences(COLOR_CACHE, Context.MODE_PRIVATE)
    val now = System.currentTimeMillis()
    val result = mutableMapOf<String, Int?>()
    for (url in urls) {
        val value = prefs.getString(coverKey(url), null) ?: continue
        if ((value.substringAfter("retry:").toLongOrNull() ?: 0) > now) result[url] = null
        else if (!value.startsWith("retry:")) result[url] = value.toIntOrNull()
    }
    return result
}

/** Stored separately from thumbnails, so disk eviction does not change a shelf's colors. */
internal fun cachedOrComputeCoverColor(context: Context, url: String): Int? {
    val prefs = context.getSharedPreferences(COLOR_CACHE, Context.MODE_PRIVATE)
    val key = coverKey(url)
    val stored = prefs.getString(key, null)
    if (stored != null && !stored.startsWith("retry:")) return stored.toIntOrNull()
    val now = System.currentTimeMillis()
    if ((stored?.substringAfter("retry:")?.toLongOrNull() ?: 0L) > now) return null
    val bitmap = catalogCover(context, url)
    if (bitmap == null) {
        prefs.edit().putString(key, "retry:${now + 24 * 60 * 60_000L}").apply()
        return null
    }
    val pixels = IntArray(24 * 24)
    val tiny = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
    tiny.getPixels(pixels, 0, 24, 0, 0, 24, 24)
    val color = pickCoverColor(pixels)
    prefs.edit().putString(key, color?.toString().orEmpty()).apply()
    return color
}

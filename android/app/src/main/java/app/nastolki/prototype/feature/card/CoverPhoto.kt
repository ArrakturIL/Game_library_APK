package app.nastolki.prototype.feature.card

import app.nastolki.prototype.data.catalog.NASTOLKI_CLOUD_ORIGIN
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min

private const val COVER_SIZE = 360
private const val MAX_COVER_CHARS = 60_000

internal fun cameraCoverTarget(context: Context): Pair<String, Uri> {
    val directory = File(context.cacheDir, "cover-capture").apply { mkdirs() }
    val path = File.createTempFile("cover-", ".jpg", directory)
    return path.absolutePath to FileProvider.getUriForFile(context, "${context.packageName}.cover-files", path)
}

internal fun loadCoverPhoto(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val short = min(info.size.width, info.size.height)
            val long = maxOf(info.size.width, info.size.height)
            decoder.setTargetSampleSize(maxOf(1, short / 720, long / 2048))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, info) }
        val sample = BitmapFactory.Options().apply { inSampleSize = maxOf(1, min(info.outWidth, info.outHeight) / 720, maxOf(info.outWidth, info.outHeight) / 2048) }
        requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, sample) })
    }
    val side = min(bitmap.width, bitmap.height)
    val square = Bitmap.createBitmap(bitmap, (bitmap.width - side + 1) / 2, (bitmap.height - side + 1) / 2, side, side)
    val scaled = Bitmap.createScaledBitmap(square, COVER_SIZE, COVER_SIZE, true)
    for (quality in listOf(78, 68, 58, 48, 38)) {
        val bytes = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, bytes)
        val url = "data:image/jpeg;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
        if (url.length <= MAX_COVER_CHARS) return url
    }
    throw IllegalArgumentException("Фото получилось слишком тяжёлым.")
}

internal fun decodeLocalCover(value: String): Bitmap? {
    if (!value.startsWith("data:image/") || value.length > MAX_COVER_CHARS) return null
    return runCatching {
        val bytes = Base64.decode(value.substringAfter(',', ""), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

/** Cache thumbnails on demand. Never send a foreign URL directly from the app. */
internal fun catalogCover(context: Context, value: String): Bitmap? {
    if (value.startsWith("data:image/")) return decodeLocalCover(value)
    if (value.length > 1500) return null
    return runCatching {
        val uri = java.net.URI(value)
        val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: return null
        val accepted = listOf("geekdo-images.com", "wikimedia.org", "gameupc.com")
        if (uri.scheme != "https" || uri.userInfo != null || uri.port !in listOf(-1, 443) ||
            accepted.none { host == it || host.endsWith(".$it") }) return null
        val directory = File(context.cacheDir, "covers").apply { mkdirs() }
        val name = java.security.MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
        val cached = File(directory, "$name.webp")
        if (cached.exists()) {
            BitmapFactory.decodeFile(cached.path)?.let { return it }
        }
        val endpoint = NASTOLKI_CLOUD_ORIGIN + "/api/img?u=" + java.net.URLEncoder.encode(value, "UTF-8")
        val http = java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection
        val bytes = try {
            http.instanceFollowRedirects = false
            http.connectTimeout = 8000
            http.readTimeout = 12000
            require(http.responseCode == 200 && http.contentType?.startsWith("image/") == true)
            http.inputStream.use { source ->
                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                while (true) {
                    val length = source.read(buffer)
                    if (length < 0) break
                    require(out.size() + length <= 3 * 1024 * 1024)
                    out.write(buffer, 0, length)
                }
                out.toByteArray()
            }
        } finally {
            http.disconnect()
        }
        val dims = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dims)
        val longest = maxOf(dims.outHeight, dims.outWidth)
        require(longest in 1..8192)
        val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, longest / 480) }
        val image = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
        val scaled = if (maxOf(image.width, image.height) <= 480) image else {
            val scale = 480f / maxOf(image.width, image.height)
            Bitmap.createScaledBitmap(image, (image.width * scale).toInt().coerceAtLeast(1),
                (image.height * scale).toInt().coerceAtLeast(1), true)
        }
        val tmp = File.createTempFile("thumb-", ".webp", directory)
        try {
            tmp.outputStream().use { scaled.compress(Bitmap.CompressFormat.WEBP, 81, it) }
            tmp.renameTo(cached)
        } finally {
            tmp.delete()
        }
        directory.listFiles { _, filename -> filename.endsWith(".webp") && !filename.startsWith("thumb-") }
            ?.sortedByDescending(File::lastModified)?.drop(96)?.forEach { it.delete() }
        scaled
    }.getOrNull()
}

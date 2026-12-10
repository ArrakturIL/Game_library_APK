package app.nastolki.prototype.catalog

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

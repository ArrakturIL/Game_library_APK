package app.nastolki.prototype.data.covers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import app.nastolki.prototype.data.catalog.NASTOLKI_CLOUD_ORIGIN
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val MAX_DOWNLOAD = 12 * 1024 * 1024
private const val CACHE_BYTES = 96L * 1024 * 1024
private const val CACHE_FILES = 640
private const val FAILURE_MS = 30 * 60_000L

private val locks = Array(32) { Any() }
private val diskLock = Any()
private val memory = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}
private val failures = LruCache<String, Long>(1024)

private fun InetAddress.isPublicCoverAddress(): Boolean =
    !isAnyLocalAddress && !isLoopbackAddress && !isLinkLocalAddress && !isSiteLocalAddress &&
        !isMulticastAddress && (address.size != 16 || (address[0].toInt() and 0xfe) != 0xfc) &&
        (address.size != 4 || !((address[0].toInt() and 255) == 100 && (address[1].toInt() and 192) == 64))

private val coverHttp = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(12, TimeUnit.SECONDS)
    .callTimeout(20, TimeUnit.SECONDS)
    .followRedirects(false)
    .dns(object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            Dns.SYSTEM.lookup(hostname).filter(InetAddress::isPublicCoverAddress)
                .ifEmpty { throw UnknownHostException(hostname) }
    }).build()

internal fun coverKey(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

/** Blocking image load, called only on IO. Requests for the same address share memory, disk and failures. */
internal fun catalogCover(context: Context, value: String): Bitmap? {
    val ownPhoto = value.startsWith("data:image/") && value.length <= 60_000
    val route = if (ownPhoto) null else coverRoute(value) ?: return null
    val key = coverKey(value)
    return synchronized(locks[(key.hashCode() and Int.MAX_VALUE) % locks.size]) {
        memory.get(key)?.let { return@synchronized it }
        if ((failures.get(key) ?: 0L) > android.os.SystemClock.elapsedRealtime()) return@synchronized null
        val result = runCatching {
            if (ownPhoto) {
                decode(Base64.decode(value.substringAfter(',', ""), Base64.DEFAULT), thumbnail = false)
            } else {
                val dir = File(context.cacheDir, "covers-v2")
                val file = File(dir, "$key.webp")
                val cached = if (file.isFile) BitmapFactory.decodeFile(file.path) else null
                if (cached != null) {
                    file.setLastModified(System.currentTimeMillis())
                    cached
                } else {
                    val source = if (route == CoverRoute.Proxy) {
                        val endpoint = NASTOLKI_CLOUD_ORIGIN + "/api/img?u=" + URLEncoder.encode(value, "UTF-8")
                        fetchCover(endpoint) ?: fetchCover(value)
                    } else fetchCover(value)
                    source?.let { bitmap ->
                        // A full disk should not stop us displaying the decoded cover.
                        runCatching { storeCover(dir, file, bitmap) }
                        bitmap
                    }
                }
            }
        }.getOrNull()
        if (result == null) failures.put(key, android.os.SystemClock.elapsedRealtime() + FAILURE_MS)
        else memory.put(key, result)
        result
    }
}

private fun fetchCover(value: String): Bitmap? = runCatching {
    var url = value
    val deadline = android.os.SystemClock.elapsedRealtime() + 20_000L
    repeat(3) {
        val call = coverHttp.newCall(Request.Builder().url(url).build())
        val remaining = deadline - android.os.SystemClock.elapsedRealtime()
        if (remaining <= 0) return null
        call.timeout().timeout(remaining, TimeUnit.MILLISECONDS)
        call.execute().use { response ->
            if (response.code in setOf(301, 302, 303, 307, 308)) {
                val location = response.header("Location") ?: return null
                url = URI(url).resolve(location).toString()
                if (coverRoute(url) == null) return null
            } else {
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                if (body.contentType()?.type != "image" || body.contentLength() > MAX_DOWNLOAD) return null
                return decode(body.byteStream().readCover(), thumbnail = true)
            }
        }
    }
    null
}.getOrNull()

private fun InputStream.readCover(): ByteArray = use { source ->
    val buffer = ByteArray(8192)
    val out = ByteArrayOutputStream()
    while (true) {
        val n = source.read(buffer)
        if (n < 0) break
        require(out.size() + n <= MAX_DOWNLOAD)
        out.write(buffer, 0, n)
    }
    out.toByteArray()
}

private fun decode(bytes: ByteArray, thumbnail: Boolean): Bitmap? {
    val dims = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dims)
    if (dims.outWidth !in 1..8192 || dims.outHeight !in 1..8192) return null
    val (w, h) = if (thumbnail) coverThumbnailSize(dims.outWidth, dims.outHeight) else dims.outWidth to dims.outHeight
    val maxEdge = 2048.0 / maxOf(w, h)
    val targetW = if (maxEdge < 1) (w * maxEdge).roundToInt().coerceAtLeast(1) else w
    val targetH = if (maxEdge < 1) (h * maxEdge).roundToInt().coerceAtLeast(1) else h
    val sample = minOf(dims.outWidth / targetW, dims.outHeight / targetH).coerceAtLeast(1)
    val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(sample) }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    return if (targetW == bitmap.width && targetH == bitmap.height) bitmap
        else Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
}

@Suppress("DEPRECATION")
private fun storeCover(dir: File, target: File, bitmap: Bitmap) = synchronized(diskLock) {
    dir.mkdirs()
    val tmp = File.createTempFile("thumb-", ".tmp", dir)
    try {
        if (tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP, 86, it) }) tmp.renameTo(target)
    } finally {
        tmp.delete()
    }
    var bytes = 0L
    dir.listFiles { _, name -> name.endsWith(".webp") }?.sortedByDescending(File::lastModified)
        ?.forEachIndexed { index, file ->
            bytes += file.length()
            if (index >= CACHE_FILES || bytes > CACHE_BYTES) file.delete()
        }
}

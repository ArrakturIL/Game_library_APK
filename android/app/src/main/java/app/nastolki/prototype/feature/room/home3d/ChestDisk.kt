package app.nastolki.prototype.feature.room.home3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import app.nastolki.prototype.data.covers.coverKey
import java.io.File

/**
 * Finished boxes on the phone: painting a shelf takes far longer than reading it back, and the same boxes were painted
 * again at every launch (owner, 22.12). A new version of the app starts over, its boxes may look different.
 */
internal object ChestDisk {
    private const val MOST = 900
    private var folder: File? = null

    @Synchronized private fun folder(context: Context): File = folder ?: run {
        val app = context.packageManager.getPackageInfo(context.packageName, 0)
        val name = "boxes-${app.lastUpdateTime}"
        context.cacheDir.listFiles { f -> f.name.startsWith("boxes-") && f.name != name }?.forEach(File::deleteRecursively)
        File(context.cacheDir, name).also { dir ->
            dir.mkdirs()
            dir.listFiles()?.takeIf { it.size > MOST }?.sortedBy(File::lastModified)?.take(MOST / 3)?.forEach(File::delete)
            folder = dir
        }
    }

    fun read(context: Context, spec: HomeChestSpec): ChestFinish? = runCatching {
        val base = coverKey(spec.toString())
        val front = File(folder(context), "$base.front").takeIf(File::isFile)?.let { BitmapFactory.decodeFile(it.path) } ?: return null
        // The label is written first: a front without one is a box that has none.
        ChestFinish(front, File(folder(context), "$base.label").takeIf(File::isFile)?.let { BitmapFactory.decodeFile(it.path) ?: return null })
    }.getOrNull()

    @Suppress("DEPRECATION")
    fun write(context: Context, spec: HomeChestSpec, finish: ChestFinish) {
        runCatching {
            val base = coverKey(spec.toString())
            finish.label?.let { save(File(folder(context), "$base.label"), it, Bitmap.CompressFormat.PNG) }
            save(File(folder(context), "$base.front"), finish.front,
                if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP)
        }
    }

    private fun save(target: File, bitmap: Bitmap, format: Bitmap.CompressFormat) {
        val tmp = File.createTempFile("box-", ".tmp", target.parentFile)
        try {
            check(tmp.outputStream().use { bitmap.compress(format, 95, it) } && tmp.renameTo(target))
        } finally {
            tmp.delete()
        }
    }
}

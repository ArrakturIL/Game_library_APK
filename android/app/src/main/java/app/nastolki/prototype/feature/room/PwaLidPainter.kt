package app.nastolki.prototype.feature.room

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import app.nastolki.prototype.ui.RoomRect

/** The landing uses the PWA's square crop and resting projection; the approach still uses the 3D flight. */
internal class PwaLidPainter {
    private val lid = pwaLidCorners()
    private val matrix = Matrix()
    private val path = Path()
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dest = FloatArray(8)
    private val crop = FloatArray(8)

    fun draw(scope: DrawScope, cover: Bitmap, target: RoomRect) = scope.drawIntoCanvas { c ->
        val canvas = c.nativeCanvas
        val scale = target.width / 140f
        for (i in 0 until 8 step 2) {
            dest[i] = target.left + lid[i] * scale
            dest[i + 1] = target.top + lid[i + 1] * scale
        }
        path.rewind()
        path.moveTo(dest[0], dest[1])
        for (i in 2 until 8 step 2) path.lineTo(dest[i], dest[i + 1])
        path.close()
        shadow.maskFilter = BlurMaskFilter(9 * scale, BlurMaskFilter.Blur.NORMAL)
        canvas.save()
        canvas.translate(8 * scale, 10 * scale)
        canvas.drawPath(path, shadow)
        canvas.restore()

        val side = minOf(cover.width, cover.height).toFloat()
        val x = (cover.width - side) / 2
        val y = (cover.height - side) / 2
        crop[0] = x; crop[1] = y
        crop[2] = x + side; crop[3] = y
        crop[4] = x + side; crop[5] = y + side
        crop[6] = x; crop[7] = y + side
        matrix.setPolyToPoly(crop, 0, dest, 0, 4)
        canvas.save()
        canvas.clipPath(path)
        canvas.concat(matrix)
        canvas.drawBitmap(cover, 0f, 0f, paint)
        canvas.restore()
    }
}

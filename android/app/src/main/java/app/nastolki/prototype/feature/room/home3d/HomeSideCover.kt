package app.nastolki.prototype.feature.room.home3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import app.nastolki.prototype.ui.RoomRect

/** Keep the whole printed front visible, including landscape and unusually tall covers. */
internal fun sideCoverBounds(width: Int, height: Int, sourceWidth: Int, sourceHeight: Int): RoomRect {
    val scale = minOf(width.toFloat() / sourceWidth, height.toFloat() / sourceHeight)
    val coverWidth = sourceWidth * scale
    val coverHeight = sourceHeight * scale
    return RoomRect((width - coverWidth) / 2f, (height - coverHeight) / 2f, coverWidth, coverHeight)
}

internal fun sideCoverFinish(photo: Bitmap, color: Int, width: Int, height: Int): Bitmap {
    val face = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val c = Canvas(face)
    c.drawColor(color)
    val b = sideCoverBounds(width, height, photo.width, photo.height)
    c.drawBitmap(photo, null, RectF(b.left, b.top, b.right, b.bottom), Paint(Paint.FILTER_BITMAP_FLAG))
    // Soft shading on the printed cardboard. Filament still lights the
    // actual side walls, lid seam and shelf independently.
    val soft = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0x080F0803, 0x29160802, Shader.TileMode.CLAMP)
    }
    c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), soft)
    return face
}

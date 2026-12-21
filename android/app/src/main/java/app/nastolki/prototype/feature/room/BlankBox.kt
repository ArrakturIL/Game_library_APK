package app.nastolki.prototype.feature.room

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import app.nastolki.prototype.R

/**
 * The PWA's painted box for a game without a cover (#pbox: cream lid, gold frame, cartouche, ornament), taken apart
 * into the faces of the 3D box: each face is straightened out of the one drawing by its four corners.
 */
internal class BlankBox(context: Context, face: Int) {
    private val art = art(context)
    /** The game's colour multiplied in at 40 %, as the PWA's .tint does. */
    private val tint = FloatArray(3) { 1f - TINT + TINT * ((face shr (16 - 8 * it)) and 255) / 255f }

    /** Cardboard for the faces the drawing does not show. */
    val board: Int = (0xFF shl 24) or (channel(0) shl 16) or (channel(1) shl 8) or channel(2)

    private fun channel(i: Int) = (((BOARD shr (16 - 8 * i)) and 255) * tint[i]).toInt()

    fun lid(size: Int): Bitmap = straighten(LID, size, size, 1f)

    /** Painted already in shade, and the box is lit again in the scene: give that shade back first. */
    fun front(width: Int, height: Int): Bitmap = straighten(FRONT, width, height, 1.28f)

    private fun straighten(corners: FloatArray, w: Int, h: Int, gain: Float): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val fw = w.toFloat(); val fh = h.toFloat()
        val map = Matrix().apply { setPolyToPoly(corners, 0, floatArrayOf(0f, 0f, fw, 0f, fw, fh, 0f, fh), 0, 4) }
        Canvas(out).apply {
            drawColor(board)
            drawBitmap(art, map, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(tint[0] * gain, tint[1] * gain, tint[2] * gain, 1f) })
            })
        }
        return out
    }

    companion object {
        const val INK = 0xFF5A2C0C.toInt()
        private const val TINT = .4f
        private const val BOARD = 0xE6C69A
        // Corners in the drawing (440×409): top left, top right, bottom right, bottom left. The site uses the same.
        private val LID = floatArrayOf(19f, 29.5f, 368f, 4.5f, 437f, 308.5f, 64f, 332.5f)
        private val FRONT = floatArrayOf(64f, 335.5f, 437f, 311.5f, 418.5f, 371f, 57.5f, 395f)

        @Volatile private var drawing: Bitmap? = null
        private fun art(context: Context): Bitmap = drawing ?: BitmapFactory.decodeResource(context.resources,
            R.drawable.room_box_blank, BitmapFactory.Options().apply { inScaled = false }).also { drawing = it }
    }
}

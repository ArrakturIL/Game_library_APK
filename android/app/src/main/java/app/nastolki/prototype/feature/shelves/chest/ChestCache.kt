package app.nastolki.prototype.feature.shelves.chest

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.nastolki.prototype.feature.shelves.drawSpineLabel
import app.nastolki.prototype.feature.shelves.spineLabel
import app.nastolki.prototype.ui.pwaHash
import app.nastolki.prototype.ui.roomKurale
import app.nastolki.prototype.feature.shelves.spineWords
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints

/** A grown spine, ready to light: the maps as bitmaps for the GPU, and [baked] for phones without AGSL. */
internal class ChestFace(val maps: ChestMaps, val albedo: Bitmap, val relief: Bitmap, val baked: Bitmap)

/**
 * Spines are grown once per title, colour and size, and kept for the whole run of the app: scrolling back or
 * tilting the phone never regrows them (owner, 18.12: the titles «погружаются каждый раз заново»).
 */
internal object ChestCache {
    private val faces = object : LruCache<String, ChestFace>(48 * 1024) {
        override fun sizeOf(key: String, value: ChestFace) = value.maps.w * value.maps.h * 12 / 1024 + 1
    }

    fun key(title: String, face: Int, w: Int, h: Int) = "$title|$face|$w|$h"

    fun get(key: String): ChestFace? = faces.get(key)

    /** Tests: grow spines right in composition, so a screenshot shows the chests and not the flat boxes. */
    @Volatile var inline = false

    /**
     * Grows a face [w]×[h] px for [title] at [r] px per unit. Heavy (tens of ms): call off the main thread,
     * with [text] from [titleMask], which must be drawn on the main thread (text drawing is not thread-safe:
     * off it, letters of one title leaked into another's spine).
     */
    fun grow(key: String, title: String, face: Int, w: Int, h: Int, r: Float, text: Plane): ChestFace {
        faces.get(key)?.let { return it }
        val maps = chestMaps(pwaHash(title), face, w, h, r, text)
        val albedo = Bitmap.createBitmap(maps.albedo, w, h, Bitmap.Config.ARGB_8888)
        val relief = Bitmap.createBitmap(maps.relief, w, h, Bitmap.Config.ARGB_8888)
        val baked = Bitmap.createBitmap(ChestLight.bake(maps, ChestLight.lamp(w, h), floatArrayOf(w / 2f, h / 2f, h * 16f), r), w, h, Bitmap.Config.ARGB_8888)
        return ChestFace(maps, albedo, relief, baked).also { faces.put(key, it) }
    }

    /** The lid of a box standing face out (side shelves): the title across the plaque, whole words, largest that fits. */
    fun coverMask(title: String, w: Int, h: Int, r: Float, measurer: TextMeasurer, density: Density): Plane {
        val a = chestTextArea(w, h, r)
        val across = (a[2] - a[0]).toInt().coerceAtLeast(1)
        val along = a[3] - a[1]
        fun style(font: Float) = with(density) {
            TextStyle(fontFamily = roomKurale, fontSize = (font * r).toSp(), lineHeight = (font * r * 1.05f).toSp(),
                textAlign = TextAlign.Center, color = Color.White)
        }
        var font = 9f
        var laid = measurer.measure(AnnotatedString(title), style(font), constraints = Constraints(maxWidth = across))
        while (font > 4.5f) {
            val words = spineWords(title).all { measurer.measure(it, style(font), softWrap = false).size.width < across }
            if (words && laid.size.height <= along) break
            font -= .25f
            laid = measurer.measure(AnnotatedString(title.replace("-", "-\u200B")), style(font), constraints = Constraints(maxWidth = across))
        }
        val picture = ImageBitmap(w, h)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), Size(w.toFloat(), h.toFloat())) {
            val at = Offset((w - laid.size.width) / 2f, (a[1] + a[3]) / 2f - laid.size.height / 2f)
            drawText(laid, topLeft = at)
            drawText(laid, topLeft = at, drawStyle = Stroke(width = font * r * .035f))
        }
        val px = IntArray(w * h)
        picture.readPixels(px)
        return Plane(w, h, FloatArray(w * h) { (px[it] ushr 24) / 255f })
    }

    /** The title laid out like every other spine (fit.ts rules), as coverage 0..1 over the face. */
    fun titleMask(title: String, w: Int, h: Int, r: Float, measurer: TextMeasurer, density: Density): Plane {
        val area = chestTextArea(w, h, r)
        val rect = Rect(area[0], area[1], area[2], area[3])
        val label = spineLabel(measurer, density, title, Color.Black, r, rect.height, rect.width)
        val picture = ImageBitmap(w, h)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), Size(w.toFloat(), h.toFloat())) {
            drawSpineLabel(label, rect, r, edge = false)
        }
        val px = IntArray(w * h)
        picture.readPixels(px)
        return Plane(w, h, FloatArray(w * h) { (px[it] ushr 24) / 255f })
    }
}

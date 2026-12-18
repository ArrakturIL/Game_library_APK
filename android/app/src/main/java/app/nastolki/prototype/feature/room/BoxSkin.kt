package app.nastolki.prototype.feature.room

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.Layout
import android.text.StaticLayout
import app.nastolki.prototype.ui.fitSceneFont
import app.nastolki.prototype.feature.shelves.spineTitles
import app.nastolki.prototype.feature.shelves.spineWords
import app.nastolki.prototype.feature.shelves.spineFoil
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.nastolki.prototype.ui.placeholderFontSize
import androidx.core.content.res.ResourcesCompat
import app.nastolki.prototype.R

/**
 * The six pictures of a game box, drawn by code (owner: the spine is never a stretched picture).
 * Proportions: the cover is [aspect] wide per 1 high; the spine is the bottom edge, as long as the cover is wide.
 */
internal class BoxSkin(
    val cover: Bitmap,
    val spine: Bitmap,
    val side: Bitmap,
    val aspect: Float,
) {
    companion object {
        private const val LONG = 512

        fun build(context: Context, title: String, face: Int, ink: Int, picture: Bitmap?, blank: Boolean, thickness: Float): BoxSkin {
            val aspect = picture?.let { (it.width.toFloat() / it.height).coerceIn(.6f, 1.6f) } ?: 1f
            val cw = if (aspect >= 1f) LONG else (LONG * aspect).toInt()
            val ch = if (aspect >= 1f) (LONG / aspect).toInt() else LONG
            val kurale = font(context, R.font.kurale_regular)
            val paper = blank && picture == null
            val body = if (paper) 0xFFD9BF8C.toInt() else face
            val cover = when {
                picture != null -> photoCover(picture, cw, ch)
                paper -> parchment(cw, ch, title, kurale)
                else -> printedCover(cw, ch, face, ink, title, kurale)
            }
            val sw = cw
            val sh = (cw * thickness).toInt().coerceIn(24, LONG)
            return BoxSkin(cover, spine(sw, sh, body, if (paper) 0xFF5A3415.toInt() else ink, title, kurale),
                plain(sh, ch, body), aspect)
        }

        private fun font(context: Context, id: Int): Typeface =
            runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.SERIF

        private fun canvas(w: Int, h: Int): Pair<Bitmap, Canvas> =
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).let { it to Canvas(it) }

        /** Dark pressed edge all round, so the box shows its corners without a modelled bevel. */
        private fun edge(c: Canvas, w: Int, h: Int, alpha: Int = 120) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = alpha shl 24 or 0x150D07 }
            c.drawRect(1.5f, 1.5f, w - 1.5f, h - 1.5f, p)
        }

        private fun photoCover(picture: Bitmap, w: Int, h: Int): Bitmap {
            val (bmp, c) = canvas(w, h)
            c.drawBitmap(picture, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            // Same soft varnish as the PWA lying box: warm at the top left, a touch darker at the bottom right.
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
                shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0x20FFEAC2, 0, 0x220B0604), null, Shader.TileMode.CLAMP)
            })
            edge(c, w, h, 110)
            return bmp
        }

        private fun title(c: Canvas, text: String, face: Typeface, color: Int, cx: Float, cy: Float,
                          width: Float, height: Float, start: Float, minimum: Float, scale: Float, maxLines: Int,
                          foil: Boolean = false) {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; this.color = color }
            fun layout(line: String, font: Float): StaticLayout {
                p.textSize = font * scale
                // A place to break after a hyphen, so «Квест-приклю|чение» is never cut inside the word (owner, 18.12).
                val shown = line.replace("-", "-\u200B")
                return StaticLayout.Builder.obtain(shown, 0, shown.length, p, width.toInt().coerceAtLeast(1))
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false)
                    .setLineSpacing(0f, 1.05f).build()
            }
            fun fits(line: String, font: Float): Boolean {
                p.textSize = font * scale
                if (spineWords(line).any { p.measureText(it) >= width.toInt() }) return false
                val trial = layout(line, font)
                return trial.height <= height && trial.lineCount <= maxLines
            }
            // As on the shelf: whole words; when the full title cannot fit, the main title without its subtitle.
            val titles = spineTitles(text)
            val pick = titles.firstNotNullOfOrNull { line ->
                fitSceneFont(start, minimum) { fits(line, it) }.takeIf { fits(line, it) }?.let { line to it }
            } ?: (titles.last() to minimum)
            val fitted = layout(pick.first, pick.second)
            c.save()
            c.clipRect(cx - width / 2, cy - height / 2, cx + width / 2, cy + height / 2)
            c.translate(cx - width.toInt() / 2f, cy - fitted.height / 2f)
            if (foil) {
                // As drawSpineLabel: a crisp dark edge below, then the gold thickened by a hairline of itself.
                val edge = pick.second * scale * .035f
                c.save(); c.translate(edge * 1.4f, edge * 1.4f)
                p.color = 0xB3000000.toInt(); p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = edge
                fitted.draw(c); c.restore()
                p.color = color
            }
            fitted.draw(c)
            c.restore()
        }

        /** The approved box film (game-box-v3): warm parchment, double gold frame, the title in Kurale (PWA cartouche). */
        private fun parchment(w: Int, h: Int, text: String, kurale: Typeface): Bitmap {
            val (bmp, c) = canvas(w, h)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = RadialGradient(w / 2f, h * .45f, w * .75f, 0xFFF1E1BD.toInt(), 0xFFD9BF8C.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null; p.style = Paint.Style.STROKE; p.color = 0xFFB8892E.toInt()
            p.strokeWidth = w * .01f; c.drawRect(RectF(w * .043f, h * .043f, w * .957f, h * .957f), p)
            p.strokeWidth = w * .004f; c.drawRect(RectF(w * .066f, h * .066f, w * .934f, h * .934f), p)
            title(c, text, kurale, 0xFF5A3415.toInt(), w / 2f, h * .48f, w * (96f / 210f), h * (36f / 210f), placeholderFontSize(text), 9f, w / 210f, 3)
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(w / 2f, h / 2f, w * .74f, intArrayOf(0, 0, 0x40502D0A), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            edge(c, w, h, 90)
            return bmp
        }

        /** Cover not loaded (or none): the box colour with the title in a thin frame, as the PWA shows it. */
        private fun printedCover(w: Int, h: Int, face: Int, ink: Int, text: String, kurale: Typeface): Bitmap {
            val (bmp, c) = canvas(w, h)
            c.drawColor(face)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f; color = ink and 0xB3FFFFFF.toInt() }
            c.drawRect(RectF(w * .06f, h * .06f, w * .94f, h * .94f), p)
            title(c, text, kurale, ink, w / 2f, h / 2f, w * .76f, h * .5f, placeholderFontSize(text), 9f, w / 210f, 3)
            edge(c, w, h)
            return bmp
        }

        /**
         * The spine as the shelf shows it, laid along the texture: the title runs along the long side, the shelf's
         * left-to-right shading runs top to bottom here, and the lid seam sits at a quarter from the left.
         */
        private fun spine(w: Int, h: Int, face: Int, ink: Int, text: String, kurale: Typeface): Bitmap {
            val (bmp, c) = canvas(w, h)
            val dark = blend(face, 0xFF000000.toInt(), .25f)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(face, face, dark), null, Shader.TileMode.CLAMP)
            })
            c.drawRect(w * .26f - 1.5f, 0f, w * .26f + 1.5f, h.toFloat(), Paint().apply { color = 0x6E000000 })
            // Gold-stamped Kurale, the same as the spines on the shelf (owner, 18.12: one font everywhere).
            title(c, text, kurale, spineFoil(Color(ink)).toArgb(), w * .48f, h / 2f, w * .78f, h * .8f, 9.5f, 5.5f, h / 21f, 3, foil = true)
            edge(c, w, h)
            return bmp
        }

        private fun plain(w: Int, h: Int, face: Int): Bitmap {
            val (bmp, c) = canvas(w, h)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
                shader = LinearGradient(0f, 0f, w.toFloat(), 0f, face, blend(face, 0xFF000000.toInt(), .18f), Shader.TileMode.CLAMP)
            })
            edge(c, w, h)
            return bmp
        }

        private fun blend(a: Int, b: Int, t: Float): Int {
            fun ch(s: Int) = (((a shr s) and 255) * (1 - t) + ((b shr s) and 255) * t).toInt() shl s
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }
    }
}

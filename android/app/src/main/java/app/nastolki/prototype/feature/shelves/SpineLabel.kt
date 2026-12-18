package app.nastolki.prototype.feature.shelves

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import app.nastolki.prototype.ui.fitSceneFont
import app.nastolki.prototype.ui.roomKurale
import app.nastolki.prototype.ui.spineFontSize

/** fit.ts floor for spines. */
internal const val SPINE_MIN = 5.5f
/** Only for one long word on a narrow box («Имаджинариум»): smaller letters, but the word stays whole. */
internal const val SPINE_LAST = 4.5f

/**
 * Titles to try on a spine, longest first: the full title, then the main title without the subtitle
 * («Метро 2033. 2-е издание» → «Метро 2033»), used only when the full one cannot fit with whole words even at
 * [SPINE_MIN]: expansions share the main title, so it is a last resort, not a way to make letters bigger.
 */
internal fun spineTitles(title: String): List<String> {
    val full = title.trim().replace(Regex("\\s+"), " ")
    val cut = Regex("[:.,;]\\s|\\s[—–-]\\s|\\s\\(").find(full)?.range?.first
    val main = cut?.let { full.substring(0, it).trim() }
    return listOfNotNull(full, main?.takeIf { it.length >= 3 && it != full })
}

/** Pieces that must never be split across lines: words, and the halves of a hyphenated word. */
internal fun spineWords(text: String): List<String> = text.split(Regex("\\s+|(?<=-)")).filter(String::isNotEmpty)

/** [foil]: a dark box, gold stamped on top; otherwise the letters are pressed into a light box (owner's choice Г, 18.12). */
internal class SpineLabel(val text: TextLayoutResult, val font: Float, val fits: Boolean, val foil: Boolean = false)

/** Gold foil on dark spines. */
internal val SpineGold = Color(0xFFEBC97A)

/**
 * Lays the title out along the front face of the box: whole words only, the font shrinks until every word
 * and every line fits ([fitSceneFont], the same steps as fit.ts); [column] is the face width, [line] its height.
 */
internal fun spineLabel(measurer: TextMeasurer, density: Density, title: String, ink: Color, unit: Float,
    line: Float, column: Float): SpineLabel {
    val foil = ink.luminance() > .5f
    fun style(font: Float) = with(density) {
        TextStyle(color = if (foil) SpineGold else ink, fontFamily = roomKurale,
            fontSize = (font * unit).toSp(), lineHeight = (font * unit * 1.05f).toSp(), textAlign = TextAlign.Center)
    }
    // The line breaker would rather cut «детектив-конс|ультант» than break after the hyphen: give it an explicit place.
    fun layout(text: String, font: Float) =
        measurer.measure(AnnotatedString(text.replace("-", "-\u200B")), style(font), constraints = Constraints(maxWidth = line.toInt().coerceAtLeast(1)))
    fun fits(text: String, font: Float): Boolean {
        // Whole pixels with a pixel to spare: a word exactly as wide as the line still got cut («Имаджинариу|м»).
        val wordsFit = spineWords(text).all { measurer.measure(it, style(font), softWrap = false).size.width < line.toInt() }
        if (!wordsFit) return false
        // By the letters, not the line boxes: cap line of the first line to the descenders of the last.
        val laid = layout(text, font)
        val em = font * unit
        return laid.getLineBaseline(laid.lineCount - 1) + em * .22f - (laid.getLineBaseline(0) - em * .7f) <= column
    }
    val titles = spineTitles(title)
    for (text in titles) {
        val font = fitSceneFont(spineFontSize(text), SPINE_MIN) { fits(text, it) }
        if (fits(text, font)) return SpineLabel(layout(text, font), font, true, foil)
    }
    val last = titles.last()
    val font = fitSceneFont(SPINE_MIN, SPINE_LAST) { fits(last, it) }
    return SpineLabel(layout(last, font), font, fits(last, font), foil)
}

/**
 * Draws [label] across [area] (screen coordinates, read bottom to top like the PWA's vertical-rl + 180°).
 * Centred by the letters themselves, from the cap line of the first line to the baseline of the last,
 * not by the font's line box, which sits lower than the ink and pushed short titles off the middle.
 */
internal fun DrawScope.drawSpineLabel(label: SpineLabel, area: Rect, unit: Float) {
    val text = label.text
    val em = label.font * unit
    val inkTop = text.getLineBaseline(0) - em * .66f
    val inkBottom = text.getLineBaseline(text.lineCount - 1) + em * .06f
    val middle = area.center
    rotate(-90f, middle) {
        clipRect(middle.x - area.height / 2f, middle.y - area.width / 2f - unit,
            middle.x + area.height / 2f, middle.y + area.width / 2f + unit) {
            val at = Offset(middle.x - text.size.width / 2f, middle.y - (inkTop + inkBottom) / 2f)
            // Inside the -90° turn a screen offset (d, d), down and right, is (-d, d) here.
            val d = unit * .35f
            // Kurale has one thin weight: a hairline stroke in the letter colour thickens it for small sizes (owner: «максимально читабельным»).
            val thick = Stroke(width = em * .035f, join = StrokeJoin.Round)
            if (label.foil) {
                // Stamped foil: gold with a crisp dark edge under it, no blur, so small letters stay sharp.
                drawText(text, color = Color.Black.copy(alpha = .7f), topLeft = at + Offset(-d, d), drawStyle = thick)
                drawText(text, topLeft = at)
                drawText(text, topLeft = at, drawStyle = thick)
            } else {
                // Pressed print: a faint light lip below the letters; the ink itself stays full strength.
                drawText(text, color = Color.White.copy(alpha = .3f), topLeft = at + Offset(-d, d))
                drawText(text, topLeft = at)
                drawText(text, topLeft = at, drawStyle = thick)
            }
        }
    }
}

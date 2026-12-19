package app.nastolki.prototype.feature.shelves.chest

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

/**
 * Where the viewer is, for the shelves' perspective: [eye] in root pixels (moves with the phone's tilt) and
 * [distance] from the screen in pixels. Far away, as in the 3D sketch (a long lens), so boxes keep their shape.
 */
internal class ShelfEye(val eye: () -> Offset, val distance: Float)

internal val LocalShelfEye = compositionLocalOf<ShelfEye?> { null }

/** Box depth against its height: 62 to 76, as in the sketch the owner approved. */
private const val DEPTH = 62f / 76f
private val BRASS = Color(0xFFB08038)

/** Per-spine GPU light, or null where AGSL is missing (before Android 13) or does not compile. */
internal class ChestPaint(face: ChestFace) {
    private val shader: RuntimeShader? = if (Build.VERSION.SDK_INT >= 33) runCatching {
        RuntimeShader(ChestLight.SHADER).apply {
            setInputShader("albedo", BitmapShader(face.albedo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
            setInputShader("relief", BitmapShader(face.relief, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
            setFloatUniform("size", face.maps.w.toFloat(), face.maps.h.toFloat())
        }
    }.getOrNull() else null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).also { it.shader = shader }
    private val face = face

    /** Draws the lit front face at the origin; [lamp] and [eye] in the face's own pixels. */
    fun DrawScope.front(lamp: FloatArray, eye: FloatArray, unit: Float) {
        drawIntoCanvas { canvas ->
            val c = canvas.nativeCanvas
            val s = shader
            if (s != null && Build.VERSION.SDK_INT >= 33) {
                s.setFloatUniform("lamp", lamp[0], lamp[1], lamp[2])
                s.setFloatUniform("eye", eye[0], eye[1], eye[2])
                s.setFloatUniform("unit", unit)
                c.save(); c.scale(size.width / face.maps.w, size.height / face.maps.h)
                c.drawRect(0f, 0f, face.maps.w.toFloat(), face.maps.h.toFloat(), paint)
                c.restore()
            } else {
                c.drawBitmap(face.baked, null, android.graphics.RectF(0f, 0f, size.width, size.height), paint)
            }
        }
    }
}

/**
 * The box around the front face, in perspective from [eye] (local pixels): the side turned to the viewer, the lid
 * when the box stands below eye level, brass caps and bands carried round the corners, a soft contact shadow.
 * [openLeft]/[openRight]: no neighbour there, so that side may show in full; otherwise only in the gap.
 */
internal fun DrawScope.chestBody(face: ChestFace, eye: Offset, distance: Float, unit: Float, lampDx: Float,
    openLeft: Boolean, openRight: Boolean) {
    val w = size.width; val h = size.height
    val depth = h * DEPTH
    fun at(x: Float, y: Float, z: Float): Offset {
        val k = distance / (distance + z)
        return Offset(eye.x + (x - eye.x) * k, eye.y + (y - eye.y) * k)
    }
    fun quad(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }
    val side = Color(face.maps.side)
    // Contact shadow: the box sits on the shelf, darkest right under it.
    drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = .55f), Color.Transparent), Offset(w / 2f, h - unit), w * .75f),
        Offset(-unit * 2f, h - unit * 3.5f), androidx.compose.ui.geometry.Size(w + unit * 4f, unit * 5f))
    val cap = unit * 6f
    val band = unit * .9f
    // The side turned to the viewer.
    val leftSide = eye.x < 0f
    val rightSide = eye.x > w
    if (leftSide || rightSide) {
        val x = if (leftSide) 0f else w
        val lit = if ((lampDx < 0f) == leftSide) .72f else .5f
        val gap = unit * 1.2f
        val clipL = if (leftSide && !openLeft) -gap else -w
        val clipR = if (rightSide && !openRight) w + gap else w * 2f
        clipRect(clipL, -h, clipR, h * 2f) {
            drawPath(quad(at(x, 0f, 0f), at(x, 0f, depth), at(x, h, depth), at(x, h, 0f)),
                Brush.linearGradient(listOf(side.scale(lit), side.scale(lit * .7f)), at(x, h / 2f, 0f), at(x, h / 2f, depth)))
            val brass = BRASS.scale(lit + .1f)
            for (y in floatArrayOf(h * .12f, h * .88f))
                drawPath(quad(at(x, y - band, 0f), at(x, y - band, depth), at(x, y + band, depth), at(x, y + band, 0f)), brass)
            for (z in floatArrayOf(0f, depth - cap)) for (y in floatArrayOf(0f, h - cap))
                drawPath(quad(at(x, y, z), at(x, y, z + cap), at(x, y + cap, z + cap), at(x, y + cap, z)), brass)
        }
    }
    // The lid, seen from above when the box stands below the eye: the lamp is right over it, so it is the brightest.
    if (eye.y < 0f) {
        drawPath(quad(at(0f, 0f, 0f), at(w, 0f, 0f), at(w, 0f, depth), at(0f, 0f, depth)),
            Brush.linearGradient(listOf(side.scale(1.3f), side.scale(.95f)), at(w / 2f, 0f, 0f), at(w / 2f, 0f, depth)))
        val brass = BRASS.scale(1.15f)
        for (z in floatArrayOf(0f, depth - cap)) for (x in floatArrayOf(0f, w - cap))
            drawPath(quad(at(x, 0f, z), at(x + cap, 0f, z), at(x + cap, 0f, z + cap), at(x, 0f, z + cap)), brass)
        drawLine(Color(0x66FFE2A8), Offset(0f, 0f), Offset(w, 0f), unit * .4f)
    }
}

private fun Color.scale(k: Float) = Color((red * k).coerceIn(0f, 1f), (green * k).coerceIn(0f, 1f), (blue * k).coerceIn(0f, 1f), alpha)

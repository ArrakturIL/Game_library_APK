package app.nastolki.prototype.feature.tools

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.IntSize
import app.nastolki.prototype.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** What the glass shows this frame. [top] is the share of sand in the bulb that is up on the screen at rest. */
internal class SandFrame(val top: Float, val reversed: Boolean, val running: Boolean, val angle: Float, val settle: Float)

/**
 * Sand drawn over the empty hourglass (src/scene/sand.ts, made livelier): dense grain texture, volume shading
 * and the glass's own highlights over the sand; a funnel above, a heap below that slips now and then; a stream
 * of single grains falling with gravity and splashing on the heap; while the glass turns over the sand slides
 * and stays level with the screen.
 */
internal class SandRenderer(resources: Resources) {
    private val highlights: ImageBitmap = glassHighlights(resources)
    private var grain: ShaderBrush? = null
    private var grainScale = 0f
    private val random = Random(811)
    private val gx = FloatArray(MAX); private val gy = FloatArray(MAX); private val gv = FloatArray(MAX)
    private val gc = IntArray(MAX)
    private var count = 0
    private var clock = 0f
    val busy get() = count > 0

    fun step(dt: Float, frame: SandFrame) {
        clock += dt
        val g = if (frame.reversed) -1 else 1
        if (frame.angle % 180f != 0f) { count = 0; return }
        if (frame.running && frame.top > .0005f) repeat(7) {
            if (count < MAX) {
                gx[count] = GLASS_CX + (random.nextFloat() - .5f) * 1.6f
                gy[count] = GLASS_NECK + g * random.nextFloat() * 6f
                gv[count] = 40f + random.nextFloat() * 40f
                gc[count] = random.nextInt(tones.size)
                count++
            }
        }
        val land = landing
        var i = 0
        while (i < count) {
            gv[i] += 900f * dt
            gy[i] += g * gv[i] * dt
            gx[i] += (random.nextFloat() - .5f) * .4f
            if ((g == 1 && gy[i] >= land) || (g == -1 && gy[i] <= land)) {
                count--; gx[i] = gx[count]; gy[i] = gy[count]; gv[i] = gv[count]; gc[i] = gc[count]
            } else i++
        }
    }

    private var landing = GLASS_NECK

    fun draw(scope: DrawScope, frame: SandFrame) = with(scope) {
        val px = size.width / GLASS_W
        val brush = grain?.takeIf { grainScale == px } ?: grainBrush(px).also { grain = it; grainScale = px }
        val turning = frame.angle % 360f != 0f && frame.angle % 360f != 180f
        val topShare = if (frame.reversed) 1f - frame.top else frame.top
        if (turning) {
            turned(topBulb, topShare, frame, brush, px)
            turned(bottomBulb, 1f - topShare, frame, brush, px)
        } else {
            val g = if (frame.reversed) -1 else 1
            val (upper, lower) = if (frame.reversed) bottomBulb to topBulb else topBulb to bottomBulb
            val vU = sandVolume * frame.top
            val vL = sandVolume - vU
            val lU = upper.level(g, vU)
            val lL = lower.level(g, vL)
            val flowing = frame.running && frame.top > .0005f
            val dip = if (lU > 3f) -min(lU, (if (flowing) 6f else 2f) + 10f * (1f - lU / upper.depth)) * frame.settle else 0f
            // The heap grows steeper, then slips: a slow saw while the sand runs.
            val slip = if (flowing) ((clock / 1.7f) % 1f).let { if (it < .85f) it / .85f else (1f - it) / .15f } else .5f
            val peak = if (vL > 0f) min(14f, 3f + lL * .4f) * (.9f + .2f * slip) * frame.settle else 0f
            if (vU > .5f) resting(upper, g, lU, dip, brush, px)
            landing = if (vL > .5f) resting(lower, g, lL, peak, brush, px) else lower.floor(g)
            if (flowing) stream(g, px)
        }
    }

    /** Sand at rest in [bulb]: from the floor up to [level], surface a funnel (dip < 0) or a heap (dip > 0). */
    private fun DrawScope.resting(bulb: SandBulb, g: Int, level: Float, dip: Float, brush: ShaderBrush, px: Float): Float {
        val surfW = glassHalfWidth(bulb.at(g, level))
        val surface = List(41) { i ->
            val t = -1f + i / 20f
            val u = (level + dip * (if (dip > 0f) 1f - abs(t) else 1f - t * t)).coerceAtLeast(0f)
            val y = bulb.at(g, u)
            Offset(GLASS_CX + t * min(surfW, glassHalfWidth(y).takeIf { it > 0f } ?: surfW), y)
        }
        val path = Path().apply {
            moveTo(GLASS_CX * px, bulb.floor(g) * px)
            val steps = level.toInt().coerceAtLeast(1)
            for (k in 0..steps) bulb.at(g, level * k / steps).let { lineTo((GLASS_CX - glassHalfWidth(it)) * px, it * px) }
            surface.forEach { lineTo(it.x * px, it.y * px) }
            for (k in steps downTo 0) bulb.at(g, level * k / steps).let { lineTo((GLASS_CX + glassHalfWidth(it)) * px, it * px) }
            close()
        }
        paint(path, bulb, surface, brush, px)
        return surface[20].y
    }

    /** Sand in [bulb] while the glass turns: same flat area, surface level with the screen. */
    private fun DrawScope.turned(bulb: SandBulb, share: Float, frame: SandFrame, brush: ShaderBrush, px: Float) {
        val volume = sandVolume * share
        if (volume < .5f) return
        val base = if (frame.reversed) -1 else 1
        val level = bulb.level(base, volume)
        val target = bulb.area(Offset(0f, base.toFloat()), base * bulb.floor(base) - level)
        val a = (frame.angle * PI / 180).toFloat()
        val n = Offset(sin(a), cos(a))
        val c = bulb.threshold(n, target)
        val (poly, cuts) = clipHalf(bulb.outline, n, c)
        if (poly.size < 3) return
        val path = Path().apply {
            moveTo(poly[0].x * px, poly[0].y * px)
            for (k in 1 until poly.size) lineTo(poly[k].x * px, poly[k].y * px)
            close()
        }
        val surface = if (cuts.size == 2) cuts.sortedBy { it.x * n.y - it.y * n.x } else emptyList()
        paint(path, bulb, surface, brush, px)
    }

    private fun DrawScope.paint(path: Path, bulb: SandBulb, surface: List<Offset>, brush: ShaderBrush, px: Float) {
        clipPath(path) {
            drawRect(brush)
            val x0 = (GLASS_CX - 72f) * px
            val x1 = (GLASS_CX + 72f) * px
            val top = bulb.top * px
            val h = bulb.depth * px
            drawRect(Brush.horizontalGradient(0f to Color(0x993C2008), .22f to Color(0x143C2008), .42f to Color(0x1FFFEBBE),
                .7f to Color(0x0D3C2008), 1f to Color(0xA6321A06), startX = x0, endX = x1), Offset(x0, top), Size(x1 - x0, h))
            drawRect(Color(0x12EBE6DC), Offset(x0, top), Size(x1 - x0, h))
            if (surface.size >= 2) {
                val line = Path().apply {
                    moveTo(surface[0].x * px, surface[0].y * px)
                    surface.drop(1).forEach { lineTo(it.x * px, it.y * px) }
                }
                drawPath(line, Color(0x59784B19), style = Stroke(2.2f * px))
                drawPath(line, Color(0xBFFFECBE), style = Stroke(.9f * px))
            }
            drawImage(highlights, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        }
    }

    private fun DrawScope.stream(g: Int, px: Float) {
        val neck = GLASS_NECK * px
        val land = landing * px
        drawRect(Brush.verticalGradient(0f to Color(0xF2D6A658), .5f to Color(0x8CD6A658), 1f to Color(0x40D6A658),
            startY = neck, endY = land), Offset((GLASS_CX - 1f) * px, min(neck, land)), Size(2f * px, abs(land - neck)))
        for (i in 0 until count) {
            drawRect(tones[gc[i]], Offset((gx[i] - .75f) * px, (gy[i] - .75f) * px), Size(1.5f * px, 1.95f * px))
        }
        repeat(3) {
            drawRect(tones[random.nextInt(tones.size)],
                Offset((GLASS_CX + (random.nextFloat() - .5f) * 9f) * px, (landing - g * random.nextFloat() * 2.5f) * px),
                Size(1.2f * px, 1.2f * px))
        }
    }

    private companion object {
        const val MAX = 420
        val tones = listOf(Color(0xFFF1D08A), Color(0xFFE2B567), Color(0xFFC99446), Color(0xFFFBE6B5))

        /** A tile of dense sand: base tone, soft light and dark patches, fine grains close in tone. */
        fun grainBrush(px: Float): ShaderBrush {
            val scale = (px * .9f).coerceAtLeast(1f)
            val s = (128 * scale).toInt()
            val bitmap = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            canvas.drawColor(0xFFD4A257.toInt())
            val random = Random(42)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            repeat(40) {
                val x = random.nextFloat() * s; val y = random.nextFloat() * s
                val r = (6 + random.nextFloat() * 14) * scale
                val tone = if (random.nextBoolean()) 0x59F0C882 else 0x4DAA7332
                paint.shader = RadialGradient(x, y, r, tone, 0, Shader.TileMode.CLAMP)
                canvas.drawCircle(x, y, r, paint)
            }
            paint.shader = null
            val tones = intArrayOf(0xFFE6BC73.toInt(), 0xFFC99347.toInt(), 0xFFDDB066.toInt(),
                0xFFB98540.toInt(), 0xFFEDCB8A.toInt(), 0xFFCFA05A.toInt())
            repeat((128 * 128 * .9f).toInt()) {
                paint.color = tones[random.nextInt(tones.size)]
                val r = (.22f + random.nextFloat() * .3f) * scale
                val x = random.nextFloat() * s; val y = random.nextFloat() * s
                canvas.drawRect(x, y, x + r * 2, y + r * 2, paint)
            }
            return ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
        }

        /** Light, colourless parts of the glass picture as white with alpha: drawn over the sand, it sits behind glass. */
        fun glassHighlights(resources: Resources): ImageBitmap {
            val src = BitmapFactory.decodeResource(resources, R.drawable.play_hourglass_empty,
                BitmapFactory.Options().apply { inScaled = false })
            val px = IntArray(src.width * src.height)
            src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
            for (i in px.indices) {
                val c = px[i]
                val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
                val lum = .3f * r + .59f * g + .11f * b
                val mx = maxOf(r, g, b); val mn = minOf(r, g, b)
                val sat = if (mx > 0) (mx - mn).toFloat() / mx else 0f
                val k = if (sat < .3f) ((lum - 182f) / 55f).coerceIn(0f, 1f) else 0f
                val alpha = (255 * Math.pow(k.toDouble(), 1.3) * .95 * ((c ushr 24) / 255f)).toInt()
                px[i] = (alpha shl 24) or 0xFFFFFF
            }
            return android.graphics.Bitmap.createBitmap(px, src.width, src.height, android.graphics.Bitmap.Config.ARGB_8888)
                .asImageBitmap()
        }
    }
}

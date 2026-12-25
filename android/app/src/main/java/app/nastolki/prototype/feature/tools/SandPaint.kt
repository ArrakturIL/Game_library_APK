package app.nastolki.prototype.feature.tools

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.roundToInt

/** The sand in the air under the neck: from its upper to its lower end, in units from the neck, and how far it has run. */
internal class SandThread {
    var from = 0f
        private set
    var to = 0f
        private set
    var run = 0f
        private set

    /** [flows]: grains are passing the neck. The thread reaches the heap at falling speed and ends the same way. */
    fun step(dt: Float, flows: Boolean) {
        val way = SPEED * dt
        run = (run + way) % 4096f
        when {
            flows && from > 0f -> { from = 0f; to = minOf(to, way) }
            flows -> to = minOf(to + way, LONG)
            to > 0f -> { from += way; to = minOf(to + way, LONG); if (from >= to) { from = 0f; to = 0f } }
        }
    }

    private companion object {
        const val SPEED = 260f
        const val LONG = 160f
    }
}

/** Hands the cells of the automaton to [SAND_SHADER]. Null before Android 13: there the grains are drawn flat, as they were. */
internal class SandPaint private constructor(
    private val cols: Int, private val rows: Int, private val shader: RuntimeShader, private val paint: Paint, private val glints: Bitmap, private val inside: BooleanArray,
    private val originY: Float,
) {
    private val map = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888)
    private val pixels = IntArray(cols * rows)
    private var floorBelow = true
    private val room = spread { if (inside[it]) 1 else 0 }

    /** [grid]: 0 = empty, otherwise which grain lies there. */
    @RequiresApi(33)
    fun cells(grid: ByteArray, up: Boolean) {
        floorBelow = !up
        val taken = spread { if (grid[it].toInt() != 0) 1 else 0 }
        for (i in pixels.indices) {
            val grain = grid[i].toInt()
            // Against a wall half of the neighbourhood is glass: only the cells sand can lie in count.
            val full = if (room[i] == 0) 0 else 255 * taken[i] / room[i]
            pixels[i] = (255 shl 24) or (grain shl 16) or (full shl 8) or if (grain != 0) 255 else 0
        }
        map.setPixels(pixels, 0, cols, 0, 0, cols, rows)
        surface(taken)
        // A shader keeps the picture it was given: the new cells need a new one.
        shader.setInputShader("cells", tiled(map, BitmapShader.FILTER_MODE_NEAREST))
        shader.setInputShader("soft", tiled(map, BitmapShader.FILTER_MODE_LINEAR))
    }

    /** The line the sand ends at in each column of both bulbs, counted from the floor: grains in the air do not belong to it. */
    @RequiresApi(33)
    private fun surface(taken: IntArray) {
        val neck = (GLASS_NECK - originY).toInt()
        val rims = FloatArray(8)
        val lies = IntArray(cols * 2)
        for (bulb in 0..1) {
            val range = if (bulb == 0) 0 until neck else neck until rows
            val rowsUp = if (floorBelow) range.reversed() else range
            val line = FloatArray(cols) { c ->
                var y = Float.NaN
                var open = false
                for (r in rowsUp) {
                    val i = r * cols + c
                    if (!inside[i]) { if (y.isNaN()) continue else break }
                    if (taken[i] * 2 < room[i]) { open = true; break }
                    y = if (floorBelow) r.toFloat() else r + 1f
                }
                // Past the widest place the glass closes over the sand at the sides: there it has no surface.
                if (open) y else Float.NaN
            }
            val first = line.indexOfFirst { !it.isNaN() }
            val last = line.indexOfLast { !it.isNaN() }
            if (first < 0 || last - first < 6) continue
            for (c in first..last) if (line[c].isNaN()) line[c] = line[c - 1]
            val left = (first..first + 3).map { line[it] }.average().toFloat()
            val right = (last - 3..last).map { line[it] }.average().toFloat()
            rims[bulb * 4] = (first + last + 1) / 2f; rims[bulb * 4 + 1] = (last - first + 1) / 2f
            rims[bulb * 4 + 2] = left; rims[bulb * 4 + 3] = right
            val way = if (floorBelow) 1f else -1f
            for (c in 0 until cols) {
                fun at(k: Int) = line[k.coerceIn(first, last)]
                val rise = ((0..6).sumOf { (at(c - 1 - it) - at(c + 1 + it)).toDouble() } / 56).toFloat() * way
                val sunk = ((-3..3).sumOf { at(c + it).toDouble() } / 7 - (left + right) / 2).toFloat() * way / 40f
                lies[bulb * cols + c] = (255 shl 24) or ((rise / 3f + .5f).coerceIn(0f, 1f) * 255).roundToInt().shl(16) or
                    (sunk.coerceIn(0f, 1f) * 255).roundToInt().shl(8)
            }
        }
        shader.setFloatUniform("rims", rims)
        shader.setFloatUniform("neck", neck.toFloat())
        shader.setInputShader("tops", tiled(Bitmap.createBitmap(lies, cols, 2, Bitmap.Config.ARGB_8888), BitmapShader.FILTER_MODE_LINEAR))
    }

    /** False where only a software canvas is at hand (a picture taken of the window): it refuses shaders. */
    fun draw(scope: DrawScope, origin: Offset, down: Offset, thread: SandThread): Boolean = with(scope) {
        if (Build.VERSION.SDK_INT < 33) return false
        var drawn = false
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            if (!canvas.isHardwareAccelerated) return@drawIntoCanvas
            val px = size.width / GLASS_W
            shader.setFloatUniform("origin", origin.x, origin.y)
            shader.setFloatUniform("scale", px)
            shader.setFloatUniform("thread", GLASS_CX - origin.x, thread.from, thread.to, thread.run)
            shader.setFloatUniform("down", down.x, down.y)
            shader.setInputShader("glints", BitmapShader(glints, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
                setLocalMatrix(android.graphics.Matrix().apply { setScale(size.width / glints.width, size.height / glints.height) })
            })
            canvas.drawRect(RectF(origin.x * px, origin.y * px, (origin.x + cols) * px, (origin.y + rows) * px), paint)
            drawn = true
        }
        drawn
    }

    /** How many of the 5 × 5 cells around each one answer [here]. */
    private inline fun spread(here: (Int) -> Int): IntArray {
        val line = IntArray(cols * rows)
        for (r in 0 until rows) for (c in 0 until cols) {
            var sum = 0
            for (k in maxOf(0, c - REACH)..minOf(cols - 1, c + REACH)) sum += here(r * cols + k)
            line[r * cols + c] = sum
        }
        val out = IntArray(cols * rows)
        for (r in 0 until rows) for (k in maxOf(0, r - REACH)..minOf(rows - 1, r + REACH)) {
            for (c in 0 until cols) out[r * cols + c] += line[k * cols + c]
        }
        return out
    }

    companion object {
        private const val REACH = 2

        fun of(cols: Int, rows: Int, origin: Offset, glints: Bitmap, inside: BooleanArray): SandPaint? {
            if (Build.VERSION.SDK_INT < 33) return null
            return runCatching {
                val shader = RuntimeShader(SAND_SHADER)
                shader.setInputShader("walls", tiled(walls(cols, rows, origin, inside), BitmapShader.FILTER_MODE_LINEAR))
                SandPaint(cols, rows, shader, Paint().also { it.shader = shader }, glints, inside, origin.y)
            }.onFailure { Log.w("Sand", "the sand stays flat", it) }.getOrNull()
        }

        @RequiresApi(33)
        private fun tiled(map: Bitmap, filter: Int) =
            BitmapShader(map, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = filter }

        private fun walls(cols: Int, rows: Int, origin: Offset, inside: BooleanArray): Bitmap {
            val out = IntArray(cols * rows)
            for (r in 0 until rows) {
                val half = glassHalfWidth(origin.y + r + .5f)
                for (c in 0 until cols) {
                    val across = ((origin.x + c + .5f - GLASS_CX) / 74f).coerceIn(-1f, 1f)
                    out[r * cols + c] = (255 shl 24) or ((across * .5f + .5f) * 255).roundToInt().shl(16) or
                        (half / 72f * 255).roundToInt().shl(8) or if (inside[r * cols + c]) 255 else 0
                }
            }
            return Bitmap.createBitmap(out, cols, rows, Bitmap.Config.ARGB_8888)
        }
    }
}

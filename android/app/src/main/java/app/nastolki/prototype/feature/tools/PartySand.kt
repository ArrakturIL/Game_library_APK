package app.nastolki.prototype.feature.tools

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.nastolki.prototype.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** What the glass shows this frame. [top] is the share of sand in the bulb that is up on the screen at rest. */
internal class SandFrame(val top: Float, val reversed: Boolean, val running: Boolean, val angle: Float, val settle: Float)

/**
 * Real grains in the hourglass (owner, 12.12: the sand jumped when the glass was turned mid-run, «нужно больше
 * физики»). A falling-sand automaton on a 1-unit grid inside the glass outline: each grain falls along gravity,
 * slides diagonally off others and piles up; gravity turns with the glass, so while it turns over the sand
 * pours along the walls. The neck is a gate that lets grains through only as fast as the timer says, so the
 * time stays exact. Each grain keeps its own tone, which makes the flow visible.
 */
internal class SandRenderer(resources: Resources) {
    private val highlights: ImageBitmap = glassHighlights(resources)
    private val random = Random(811)
    private val grid = ByteArray(COLS * ROWS)
    private val inside = BooleanArray(COLS * ROWS)
    private val shade = FloatArray(COLS * ROWS)
    private val pixels = IntArray(COLS * ROWS)
    private val bitmap = Bitmap.createBitmap(COLS, ROWS, Bitmap.Config.ARGB_8888)
    private val image = bitmap.asImageBitmap()
    private val orders = arrayOfNulls<IntArray>(16)
    private val total: Int
    val grains get() = total
    private val body: SandPaint?
    internal var inTop = 0
        private set
    private var ready = false
    private var sweep = false
    private var dirty = true
    private var stale = true
    private val thread = SandThread()
    private var quiet = 1f
    var busy = false
        private set

    init {
        var top = 0; var bottom = 0
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val x = X0 + c + .5f; val y = Y0 + r + .5f
            val hw = glassHalfWidth(y) - .6f
            val i = r * COLS + c
            inside[i] = hw > 0f && abs(x - GLASS_CX) < hw
            if (inside[i]) {
                if (y < GLASS_NECK) top++ else bottom++
                // Volume shading of a round glass: darker towards the walls, a soft light band left of centre.
                val u = ((x - GLASS_CX) / hw).coerceIn(-1f, 1f)
                shade[i] = .62f + .38f * (1f - u * u) + .1f * (1f - abs(u + .3f) / .5f).coerceAtLeast(0f)
            }
        }
        total = (minOf(top, bottom) * .62f).roundToInt()
        body = SandPaint.of(COLS, ROWS, Offset(X0, Y0), highlights.asAndroidBitmap(), inside)
    }

    /** Something has changed: the next frame looks whether there is sand to move. */
    fun wake() { busy = true }

    fun step(dt: Float, frame: SandFrame) {
        val target = targetTop(frame)
        if (!ready) { fill(frame, target); return }
        val (gx, gy) = gravity(frame.angle)
        val k = ((atan2(gy, gx) / (PI / 4)).roundToInt() + 8) % 8
        val (px, py) = DIRS[k]; val (ax, ay) = DIRS[(k + 1) % 8]; val (bx, by) = DIRS[(k + 7) % 8]
        val upright = px == 0
        val before = inTop
        var moved = 0
        repeat((dt * 240f).roundToInt().coerceIn(1, 6)) {
            // Sweep across each layer alternately one way and the other, or the sand drifts to one side.
            sweep = !sweep
            val o = k * 2 + if (sweep) 1 else 0
            val order = orders[o] ?: buildOrder(k, sweep).also { orders[o] = it }
            // Straight down first: a whole column follows the grain that left it, so the upper sand sinks in the middle.
            for (i in order) if (grid[i].toInt() != 0 && move(i, i % COLS + px, i / COLS + py, target)) moved++
            for (i in order) {
                if (grid[i].toInt() == 0) continue
                val c = i % COLS; val r = i / COLS
                val first = random.nextBoolean()
                if (move(i, c + if (first) ax else bx, r + if (first) ay else by, target) ||
                    move(i, c + if (first) bx else ax, r + if (first) by else ay, target)) moved++
                // Every other grain is round enough to roll on: a heap of sand is flatter than 45°, and none stays on the funnel.
                else if (upright && grid[i].toInt() and 1 == 0) {
                    val side = if (first) 1 else -1
                    if (free(c + side, r) && move(i, c + 2 * side, r + py, target) || free(c - side, r) && move(i, c - 2 * side, r + py, target)) moved++
                }
            }
        }
        // The time was changed or stopped mid-run, or sand is due where it cannot fall by itself: no grain may stay behind.
        val rises = if (gy > 0f) inTop < target else inTop > target
        val pours = inTop != target && (!frame.running || rises)
        if (pours) moved += pour(target, (total * dt / POUR).roundToInt().coerceAtLeast(1), orders[k * 2 + if (sweep) 1 else 0]!!)
        // On a long timer a grain passes only every few frames: the thread holds through such pauses.
        quiet = if (inTop != before) 0f else quiet + dt
        thread.step(dt, (frame.running || pours) && quiet < .25f)
        busy = moved > 0 || thread.to > 0f || (!frame.running && inTop != target)
        if (moved > 0) dirty = true
    }

    fun draw(scope: DrawScope, frame: SandFrame) = with(scope) {
        if (!ready) step(0f, frame)
        if (dirty) {
            if (Build.VERSION.SDK_INT >= 33) body?.cells(grid, up = gravity(frame.angle).second < 0f)
            stale = true; dirty = false
        }
        val (gx, gy) = gravity(frame.angle)
        if (body?.draw(this, Offset(X0, Y0), Offset(gx, gy), thread) == true) return@with
        if (stale) paintGrains(frame)
        val px = size.width / GLASS_W
        val dst = Rect(X0 * px, Y0 * px, (X0 + COLS) * px, (Y0 + ROWS) * px)
        val at = IntOffset(dst.left.roundToInt(), dst.top.roundToInt())
        val sz = IntSize(dst.width.roundToInt(), dst.height.roundToInt())
        drawImage(image, dstOffset = at, dstSize = sz, filterQuality = FilterQuality.Low)
        // The glass's own glints, only where there is sand behind them.
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
            drawImage(highlights, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            drawImage(image, dstOffset = at, dstSize = sz, filterQuality = FilterQuality.Low, blendMode = BlendMode.DstIn)
            canvas.restore()
        }
    }

    /** Grains that should be in the top bulb of the picture now. */
    private fun targetTop(frame: SandFrame) = (total * (if (frame.reversed) 1f - frame.top else frame.top)).roundToInt()

    private fun free(c: Int, r: Int) = c in 0 until COLS && inside[r * COLS + c] && grid[r * COLS + c].toInt() == 0

    /** One grain from [i] to (c, r) if that cell is free; across the neck only towards the timer's amount. */
    private fun move(i: Int, c: Int, r: Int, target: Int): Boolean {
        if (c !in 0 until COLS || r !in 0 until ROWS) return false
        val j = r * COLS + c
        if (!inside[j] || grid[j].toInt() != 0) return false
        val fromTop = Y0 + i / COLS + .5f < GLASS_NECK
        val toTop = Y0 + r + .5f < GLASS_NECK
        if (fromTop != toTop) {
            if (fromTop && inTop <= target) return false
            if (!fromTop && inTop >= target) return false
            inTop += if (fromTop) -1 else 1
        }
        grid[j] = grid[i]; grid[i] = 0
        return true
    }

    /**
     * The neck opens wide: up to [most] grains go over to the bulb where they belong, off the surface of one heap and
     * into the stream over the other. [order] runs from the floor up.
     */
    private fun pour(target: Int, most: Int, order: IntArray): Int {
        val down = inTop > target
        fun upper(i: Int) = Y0 + i / COLS + .5f < GLASS_NECK
        var at = order.size - 1
        var done = 0
        while (done < most && inTop != target) {
            while (at >= 0 && (grid[order[at]].toInt() == 0 || upper(order[at]) != down)) at--
            if (at < 0) break
            var to = -1
            for (attempt in 0 until 12) {
                val c = COLS / 2 + random.nextInt(-STREAM, STREAM)
                val i = random.nextInt(ROWS) * COLS + c
                if (inside[i] && grid[i].toInt() == 0 && upper(i) != down) { to = i; break }
            }
            if (to < 0) to = order.first { grid[it].toInt() == 0 && upper(it) != down }
            grid[to] = grid[order[at]]; grid[order[at]] = 0
            inTop += if (down) -1 else 1
            done++
        }
        return done
    }

    /** Lays the sand at rest for this frame: [target] grains on the floor of the top bulb, the rest in the other. */
    private fun fill(frame: SandFrame, target: Int) {
        grid.fill(0)
        val (gx, gy) = gravity(frame.angle)
        val cells = inside.indices.filter { inside[it] }
        val (top, bottom) = cells.partition { Y0 + it / COLS + .5f < GLASS_NECK }
        // Keys drawn once per cell: a comparator that rolls dice on every call breaks the sort.
        val key = FloatArray(grid.size) { (it % COLS) * gx + (it / COLS) * gy + random.nextFloat() * .8f }
        fun floorFirst(list: List<Int>) = list.sortedByDescending { key[it] }
        floorFirst(top).take(target).forEach { grid[it] = (1 + random.nextInt(GRAINS)).toByte() }
        floorFirst(bottom).take(total - target).forEach { grid[it] = (1 + random.nextInt(GRAINS)).toByte() }
        inTop = target.coerceAtMost(top.size)
        ready = true; dirty = true; busy = false
    }

    /**
     * Cells nearest the floor first, so a grain never moves twice in one pass; across a layer one way or back.
     * Two stable bucket passes (keys are small whole numbers), cheap enough to build mid-flip without a stutter.
     */
    private fun buildOrder(k: Int, back: Boolean): IntArray {
        val (dx, dy) = DIRS[k]
        val side = if (back) -1 else 1
        val cells = inside.indices.filter { inside[it] }.toIntArray()
        val across = buckets(cells) { side * ((it % COLS) * -dy + (it / COLS) * dx) }
        return buckets(across) { -((it % COLS) * dx + (it / COLS) * dy) }
    }

    private inline fun buckets(cells: IntArray, key: (Int) -> Int): IntArray {
        val span = COLS + ROWS
        val count = IntArray(2 * span + 2)
        for (c in cells) count[key(c) + span + 1]++
        for (i in 1 until count.size) count[i] += count[i - 1]
        val out = IntArray(cells.size)
        for (c in cells) out[count[key(c) + span]++] = c
        return out
    }

    private fun paintGrains(frame: SandFrame) {
        val (gx, gy) = gravity(frame.angle)
        val ux = -gx.roundToInt(); val uy = -gy.roundToInt()
        for (i in grid.indices) {
            val g = grid[i].toInt()
            if (g == 0) { pixels[i] = 0; continue }
            val c = i % COLS + ux; val r = i / COLS + uy
            // A grain with open air above it is on the surface and catches the light.
            val open = c !in 0 until COLS || r !in 0 until ROWS || grid[r * COLS + c].toInt() == 0
            val tone = TONES[g % TONES.size]; val k = shade[i] * if (open) 1.12f else 1f
            val red = ((tone shr 16 and 255) * k).toInt().coerceAtMost(255)
            val green = ((tone shr 8 and 255) * k).toInt().coerceAtMost(255)
            val blue = ((tone and 255) * k).toInt().coerceAtMost(255)
            pixels[i] = (255 shl 24) or (red shl 16) or (green shl 8) or blue
        }
        bitmap.setPixels(pixels, 0, COLS, 0, 0, COLS, ROWS)
        stale = false
    }

    private companion object {
        const val X0 = GLASS_CX - 72f
        const val Y0 = GLASS_NECK - GLASS_DEEP
        const val COLS = 144
        const val ROWS = (2 * GLASS_DEEP).toInt()
        const val GRAINS = 126
        /** Seconds for a full bulb to run out when the time is stopped, and half the width of that stream in cells. */
        const val POUR = .7f
        const val STREAM = 9
        // Directions by angle, counter-clockwise from +x, in grid steps (y down).
        val DIRS = listOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
        val TONES = intArrayOf(0xE6BC73, 0xC99347, 0xDDB066, 0xB98540, 0xEDCB8A, 0xCFA05A, 0xD4A257, 0xF1D08A)

        /** Screen-down in the glass's own frame while it is turned by [angle] degrees. */
        fun gravity(angle: Float): Pair<Float, Float> {
            val a = (angle * PI / 180).toFloat()
            return sin(a) to cos(a)
        }

        /** Light, colourless parts of the glass picture as white with alpha: drawn over the sand, it sits behind glass. */
        fun glassHighlights(resources: Resources): ImageBitmap {
            val art = BitmapFactory.decodeResource(resources, R.drawable.play_hourglass_empty,
                BitmapFactory.Options().apply { inScaled = false })
            val src = Bitmap.createScaledBitmap(art, art.width / 2, art.height / 2, true)
            val px = IntArray(src.width * src.height)
            src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
            for (i in px.indices) {
                val c = px[i]
                val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
                val lum = .3f * r + .59f * g + .11f * b
                val mx = maxOf(r, g, b); val mn = minOf(r, g, b)
                val sat = if (mx > 0) (mx - mn).toFloat() / mx else 0f
                // The painted floor lies under the sand, not in front of it.
                val floor = abs((i / src.width + .5f) / src.height * GLASS_H - GLASS_NECK) > GLASS_DEEP - 22f &&
                    abs((i % src.width + .5f) / src.width * GLASS_W - GLASS_CX) < 45f
                val k = if (!floor && sat < .3f) ((lum - 182f) / 55f).coerceIn(0f, 1f) else 0f
                val alpha = (255 * Math.pow(k.toDouble(), 1.3) * .95 * ((c ushr 24) / 255f)).toInt()
                px[i] = (alpha shl 24) or 0xFFFFFF
            }
            return Bitmap.createBitmap(px, src.width, src.height, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    }
}

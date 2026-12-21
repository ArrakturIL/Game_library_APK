package app.nastolki.prototype.feature.room

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LightingColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Draws a [BoxFlight] pose: each visible face is its [BoxSkin] picture mapped in true perspective, shaded by the
 * lamp (upper left, in front), over a soft shadow on the felt that gathers as the box comes down.
 * At rest the cover is drawn at exactly its own colours.
 */
internal class BoxPainter {
    private val matrix = Matrix()
    private val src = FloatArray(8)
    private val dst = FloatArray(8)
    private val face = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }
    private var blur = -1f
    private val light = P3(-.4f, -.75f, .55f).let { it * (1f / sqrt(it.dot(it))) }
    private val restLight = BoxFlight.REST.rotate(P3(0f, 0f, 1f)).dot(light)

    fun draw(scope: DrawScope, flight: BoxFlight, skin: BoxSkin, progress: Float, land: Float) = scope.drawIntoCanvas { c ->
        val canvas = c.nativeCanvas
        val width = scope.size.width; val height = scope.size.height
        val focal = height * 1.5f
        fun project(p: P3, out: FloatArray, at: Int) {
            val k = focal / (focal - p.z)
            out[at] = width / 2 + (p.x - width / 2) * k
            out[at + 1] = height / 2 + (p.y - height / 2) * k
        }
        // Centre the resting box on its place by what it really covers on screen (perspective and the spine strip).
        val rest = flight.pose(1f, 1f)
        val restPts = FloatArray(16).also { flight.corners(rest).forEachIndexed { i, p -> project(p, it, i * 2) } }
        val settle = (rest.x - (restPts.minX() + restPts.maxX()) / 2) to (rest.y - (restPts.minY() + restPts.maxY()) / 2)
        val pose = flight.pose(progress, land, settle)
        val fly = ((progress.coerceIn(0f, 1f) - .22f) / .78f).coerceIn(0f, 1f)
        drawShadow(canvas, flight, settle, pose, fly, ::project)

        val corners = flight.corners(pose)
        val camera = P3(width / 2, height / 2, focal)
        for (f in FACES) {
            val n = pose.q.rotate(f.normal)
            val center = f.corners.fold(P3(0f, 0f, 0f)) { a, i -> a + corners[i] } * .25f
            if ((camera.x - center.x) * n.x + (camera.y - center.y) * n.y + (camera.z - center.z) * n.z <= 0f) continue
            val bmp = when (f.skin) { 0 -> skin.cover; 1 -> skin.spine; else -> skin.side }
            f.corners.forEachIndexed { k, i -> project(corners[i], dst, k * 2) }
            texture(bmp)
            matrix.setPolyToPoly(src, 0, dst, 0, 4)
            // The spine keeps the look it had on the shelf: its lamp is baked into the picture already.
            val lit = (.55f + .45f * max(0f, n.dot(light)) / restLight).coerceIn(if (f.skin == 1) .9f else .45f, 1.12f)
            val m = (255 * min(1f, lit)).toInt(); val add = (255 * max(0f, lit - 1f) * .5f).toInt()
            face.colorFilter = LightingColorFilter(0xFF000000.toInt() or (m shl 16) or (m shl 8) or m, (add shl 16) or (add shl 8) or add)
            canvas.save(); canvas.concat(matrix); canvas.drawBitmap(bmp, 0f, 0f, face); canvas.restore()
        }
    }

    /** The resting footprint, offset away from the lamp; while the box is high it is wider, softer and paler. */
    private fun drawShadow(canvas: android.graphics.Canvas, flight: BoxFlight, settle: Pair<Float, Float>, pose: BoxPose, fly: Float,
                           project: (P3, FloatArray, Int) -> Unit) {
        if (fly <= 0f) return
        val rest = flight.pose(1f, 1f, settle)
        val pts = FloatArray(16).also { flight.corners(rest).forEachIndexed { i, p -> project(p, it, i * 2) } }
        val reach = rest.scale * .06f
        val grow = .78f + .22f * fly
        val cx = (pts.minX() + pts.maxX()) / 2; val cy = (pts.minY() + pts.maxY()) / 2
        val dx = (pose.x - rest.x) * .5f + reach; val dy = (pose.y - rest.y) * .12f + reach * 1.3f
        for (i in 0 until 8) {
            pts[i * 2] = cx + (pts[i * 2] - cx) * grow + dx
            pts[i * 2 + 1] = cy + (pts[i * 2 + 1] - cy) * grow + dy
        }
        val radius = (rest.scale * (.03f + .16f * (1f - fly))).coerceAtLeast(2f)
        if (abs(radius - blur) > .5f) { blur = radius; shadow.maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL) }
        shadow.alpha = (150 * fly * fly).toInt()
        canvas.drawPath(hull(pts), shadow)
    }

    private fun texture(bmp: Bitmap) {
        val w = bmp.width.toFloat(); val h = bmp.height.toFloat()
        src[0] = 0f; src[1] = 0f; src[2] = w; src[3] = 0f; src[4] = w; src[5] = h; src[6] = 0f; src[7] = h
    }

    /** A face: its corners as indexes into [BoxFlight.CORNERS], in the order top-left, top-right, bottom-right, bottom-left of its picture. */
    private class Face(val corners: IntArray, val normal: P3, val skin: Int)

    private companion object {
        val FACES = listOf(
            Face(intArrayOf(4, 5, 6, 7), P3(0f, 0f, 1f), 0),   // cover
            Face(intArrayOf(7, 6, 2, 3), P3(0f, 1f, 0f), 1),   // spine: its top edge touches the cover
            Face(intArrayOf(0, 1, 5, 4), P3(0f, -1f, 0f), 2),
            Face(intArrayOf(5, 1, 2, 6), P3(1f, 0f, 0f), 2),
            Face(intArrayOf(0, 4, 7, 3), P3(-1f, 0f, 0f), 2),
            Face(intArrayOf(1, 0, 3, 2), P3(0f, 0f, -1f), 2),
        )

        fun FloatArray.minX() = (0 until size / 2).minOf { this[it * 2] }
        fun FloatArray.maxX() = (0 until size / 2).maxOf { this[it * 2] }
        fun FloatArray.minY() = (0 until size / 2).minOf { this[it * 2 + 1] }
        fun FloatArray.maxY() = (0 until size / 2).maxOf { this[it * 2 + 1] }
        fun abs(v: Float) = if (v < 0) -v else v

        fun hull(pts: FloatArray): Path {
            val list = (0 until pts.size / 2).map { pts[it * 2] to pts[it * 2 + 1] }.sortedWith(compareBy({ it.first }, { it.second }))
            fun turn(o: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>) =
                (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)
            val lower = ArrayList<Pair<Float, Float>>(); val upper = ArrayList<Pair<Float, Float>>()
            for (q in list) { while (lower.size >= 2 && turn(lower[lower.size - 2], lower.last(), q) <= 0) lower.removeAt(lower.size - 1); lower += q }
            for (q in list.asReversed()) { while (upper.size >= 2 && turn(upper[upper.size - 2], upper.last(), q) <= 0) upper.removeAt(upper.size - 1); upper += q }
            val all = lower.dropLast(1) + upper.dropLast(1)
            return Path().apply { moveTo(all[0].first, all[0].second); for (k in 1 until all.size) lineTo(all[k].first, all[k].second); close() }
        }
    }
}

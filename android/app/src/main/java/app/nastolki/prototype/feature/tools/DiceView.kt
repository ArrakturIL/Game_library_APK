package app.nastolki.prototype.feature.tools

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.CornerPathEffect
import android.graphics.LightingColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Draws [DiceWorld] seen from above at a slant (camera of src/scene/dice3d.ts: fov 32°, at (0, 0.94d, 0.34d)):
 * ivory faces in true perspective with pressed-in pips, a rounded bevel, lamp light from the upper left and
 * soft shadows on the felt. Also sets the table edges from what the screen shows.
 */
internal class DiceView {
    private val faces = DiceWorld.FACE_VALUES.map(::faceBitmap)
    private val matrix = Matrix()
    private val src = floatArrayOf(0f, 0f, S, 0f, S, S, 0f, S)
    private val dst = FloatArray(8)
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bevel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD9C9A2.toInt(); pathEffect = CornerPathEffect(6f) }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8C000000.toInt() }
    private var w = 0f; private var h = 0f
    private val cam = V3(); private val f = V3(); private val r = V3(); private val u = V3()
    private val tanHalf = tan(Math.toRadians(16.0)).toFloat()
    private val light = V3(-.45f, .8f, .4f).let { val l = it.len(); V3(it.x / l, it.y / l, it.z / l) }

    /** Camera and table edges for a canvas of this size. */
    fun resize(world: DiceWorld, width: Float, height: Float) {
        if (width == w && height == h) return
        w = width; h = height
        val aspect = w / h
        val dist = max(15f, 4.8f / 2 / (tanHalf * aspect))
        cam.set(0f, dist * .94f, dist * .34f)
        val t = V3(0f - cam.x, 0f - cam.y, .4f - cam.z).let { val l = it.len(); V3(it.x / l, it.y / l, it.z / l) }
        f.set(t.x, t.y, t.z)
        r.set(-f.z, 0f, f.x).let { val l = it.len(); it.set(it.x / l, 0f, it.z / l) }
        u.set(r.y * f.z - r.z * f.y, r.z * f.x - r.x * f.z, r.x * f.y - r.y * f.x)
        fun hit(nx: Float, ny: Float): V3 {
            val d = V3(f.x + r.x * nx * tanHalf * aspect + u.x * ny * tanHalf, f.y + r.y * nx * tanHalf * aspect + u.y * ny * tanHalf,
                f.z + r.z * nx * tanHalf * aspect + u.z * ny * tanHalf)
            val k = -cam.y / d.y
            return V3(cam.x + d.x * k, 0f, cam.z + d.z * k)
        }
        val tl = hit(-1f, .8f); val bl = hit(-1f, -.62f); val br = hit(1f, -.62f)
        world.xMax = -(max(tl.x, bl.x) + .15f)
        world.zMin = tl.z + .15f
        world.zMax = br.z - .15f
    }

    private fun project(p: V3, out: FloatArray, at: Int) {
        val dx = p.x - cam.x; val dy = p.y - cam.y; val dz = p.z - cam.z
        val z = dx * f.x + dy * f.y + dz * f.z
        val x = dx * r.x + dy * r.y + dz * r.z
        val y = dx * u.x + dy * u.y + dz * u.z
        out[at] = w / 2 + x / z / tanHalf * h / 2
        out[at + 1] = h / 2 - y / z / tanHalf * h / 2
    }

    fun draw(scope: DrawScope, world: DiceWorld) = scope.drawIntoCanvas { c ->
        val canvas = c.nativeCanvas
        val pts = FloatArray(16)
        val blur = (h * .012f).coerceAtLeast(2f)
        if (shadow.maskFilter == null) shadow.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        // Shadows first: the corners dropped onto the felt along the light.
        for (d in world.dice) {
            DiceWorld.CORNERS.forEachIndexed { i, corner ->
                val p = d.q.rotate(corner).let { V3(d.pos.x + it.x, d.pos.y + it.y, d.pos.z + it.z) }
                val k = p.y / light.y
                project(V3(p.x - light.x * k + .06f, 0f, p.z - light.z * k + .06f), pts, i * 2)
            }
            canvas.drawPath(hull(pts), shadow.apply { alpha = (140 * (1f - min(1f, d.pos.y / 6f))).toInt().coerceAtLeast(40) })
        }
        // Far dice first, then each die's silhouette (the rounded bevel) and its visible faces.
        for (d in world.dice.sortedByDescending { dist(it.pos) }) {
            DiceWorld.CORNERS.forEachIndexed { i, corner ->
                project(d.q.rotate(corner).let { V3(d.pos.x + it.x, d.pos.y + it.y, d.pos.z + it.z) }, pts, i * 2)
            }
            bevel.pathEffect = CornerPathEffect(h * .012f)
            canvas.drawPath(hull(pts), bevel)
            DiceWorld.AXES.forEachIndexed { i, axis ->
                val n = d.q.rotate(axis)
                val center = V3(d.pos.x + n.x * DiceWorld.HALF, d.pos.y + n.y * DiceWorld.HALF, d.pos.z + n.z * DiceWorld.HALF)
                if (n.x * (cam.x - center.x) + n.y * (cam.y - center.y) + n.z * (cam.z - center.z) <= 0f) return@forEachIndexed
                face(d, axis).forEachIndexed { k, p -> project(p, dst, k * 2) }
                matrix.setPolyToPoly(src, 0, dst, 0, 4)
                val lit = (.62f + .5f * max(0f, n.dot(light))).coerceAtMost(1.12f)
                val m = (255 * min(1f, lit)).toInt()
                val add = (255 * max(0f, lit - 1f)).toInt()
                facePaint.colorFilter = LightingColorFilter(0xFF000000.toInt() or (m shl 16) or (m shl 8) or m, (add shl 16) or (add shl 8) or add)
                canvas.save(); canvas.concat(matrix); canvas.drawBitmap(faces[i], 0f, 0f, facePaint); canvas.restore()
            }
        }
    }

    private fun dist(p: V3) = (p.x - cam.x).let { it * it } + (p.y - cam.y).let { it * it } + (p.z - cam.z).let { it * it }

    /** Corners of the face on [axis], in the order of the face picture's corners, slightly inset for the bevel. */
    private fun face(d: Die, axis: V3): List<V3> {
        val a = if (axis.x != 0f) V3(0f, 0f, -axis.x) else if (axis.y != 0f) V3(1f, 0f, 0f) else V3(axis.z, 0f, 0f)
        val b = V3(axis.y * a.z - axis.z * a.y, axis.z * a.x - axis.x * a.z, axis.x * a.y - axis.y * a.x)
        val e = DiceWorld.HALF * .93f
        return listOf(-1f to 1f, 1f to 1f, 1f to -1f, -1f to -1f).map { (s, t) ->
            val local = V3(axis.x * DiceWorld.HALF + (a.x * s + b.x * t) * e, axis.y * DiceWorld.HALF + (a.y * s + b.y * t) * e,
                axis.z * DiceWorld.HALF + (a.z * s + b.z * t) * e)
            d.q.rotate(local).let { V3(d.pos.x + it.x, d.pos.y + it.y, d.pos.z + it.z) }
        }
    }

    private companion object {
        const val S = 128f
        val PIPS = mapOf(
            1 to listOf(.5f to .5f), 2 to listOf(.27f to .27f, .73f to .73f), 3 to listOf(.27f to .27f, .5f to .5f, .73f to .73f),
            4 to listOf(.27f to .27f, .73f to .27f, .27f to .73f, .73f to .73f),
            5 to listOf(.27f to .27f, .73f to .27f, .5f to .5f, .27f to .73f, .73f to .73f),
            6 to listOf(.27f to .25f, .73f to .25f, .27f to .5f, .73f to .5f, .27f to .75f, .73f to .75f),
        )

        /** Face picture as in dice3d.ts faceTextures: warm ivory, pits with a light lip at the bottom; 1 is red. */
        fun faceBitmap(value: Int): Bitmap {
            val s = S.toInt()
            val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = RadialGradient(S * .35f, S * .3f, S * .75f, 0xFFFFFCF2.toInt(), 0xFFEADBB8.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(0f, 0f, S, S, S * .16f, S * .16f, p)
            val red = value == 1
            val rad = (if (red) .15f else .085f) * S
            PIPS.getValue(value).forEach { (x, y) ->
                val px = x * S; val py = y * S
                p.shader = RadialGradient(px, py + rad * .25f, rad * 1.1f, 0x99FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
                c.drawCircle(px, py + rad * .18f, rad * 1.08f, p)
                p.shader = RadialGradient(px - rad * .25f, py - rad * .3f, rad,
                    intArrayOf(if (red) 0xFF7E140A.toInt() else 0xFF050505.toInt(), if (red) 0xFFB7271A.toInt() else 0xFF1E1E1E.toInt(),
                        if (red) 0xFFD9584A.toInt() else 0xFF4A4640.toInt()), floatArrayOf(0f, .75f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(px, py, rad, p)
            }
            return bmp
        }

        /** Convex hull of the 8 projected points, as a path. */
        fun hull(pts: FloatArray): android.graphics.Path {
            val list = (0 until 8).map { pts[it * 2] to pts[it * 2 + 1] }.sortedWith(compareBy({ it.first }, { it.second }))
            fun turn(o: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>) =
                (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)
            val lower = ArrayList<Pair<Float, Float>>(); val upper = ArrayList<Pair<Float, Float>>()
            for (q in list) { while (lower.size >= 2 && turn(lower[lower.size - 2], lower.last(), q) <= 0) lower.removeAt(lower.size - 1); lower += q }
            for (q in list.asReversed()) { while (upper.size >= 2 && turn(upper[upper.size - 2], upper.last(), q) <= 0) upper.removeAt(upper.size - 1); upper += q }
            val all = lower.dropLast(1) + upper.dropLast(1)
            return android.graphics.Path().apply {
                moveTo(all[0].first, all[0].second)
                for (k in 1 until all.size) lineTo(all[k].first, all[k].second)
                close()
            }
        }
    }
}

@Suppress("unused")
private fun V3.norm() = sqrt(dot(this))

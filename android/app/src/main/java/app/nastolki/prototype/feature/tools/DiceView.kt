package app.nastolki.prototype.feature.tools

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Draws [DiceWorld] seen from above at a slant (camera of src/scene/dice3d.ts: fov 32°, at (0, 0.94d, 0.34d)):
 * rounded game dice ([DiceMesh], material from [DiceSkin]) lit per vertex with a gloss, pressed-in pips, lamp light from the upper left, a
 * long soft shadow and a tight contact shadow on the felt. Also sets the table edges from what the screen shows.
 */
internal class DiceView(val style: DiceStyle = DiceStyle.RUBY) {
    private val atlas = DiceSkin.atlas(style)
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(atlas, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8C000000.toInt() }
    private val contact = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }
    private val world = FloatArray(VERTS * 3); private val normals = FloatArray(VERTS * 3)
    private val screen = FloatArray(VERTS * 2); private val colors = IntArray(VERTS); private val gloss = IntArray(VERTS)
    private val index = ShortArray(6 * DiceMesh.quads.size)
    private var soft: Bitmap? = null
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
        val target = c.nativeCanvas
        // Hardware canvases draw vertex meshes from Android 10; older phones paint the dice in software.
        if (Build.VERSION.SDK_INT >= 29) paint(target, world)
        else {
            val bmp = soft?.takeIf { it.width == w.toInt() && it.height == h.toInt() }
                ?: Bitmap.createBitmap(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { soft = it }
            bmp.eraseColor(0)
            paint(android.graphics.Canvas(bmp), world)
            target.drawBitmap(bmp, 0f, 0f, null)
        }
    }

    private fun paint(canvas: android.graphics.Canvas, world: DiceWorld) {
        val pts = FloatArray(16)
        val blur = (h * .012f).coerceAtLeast(2f)
        if (shadow.maskFilter == null) shadow.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        if (contact.maskFilter == null) contact.maskFilter = BlurMaskFilter(blur * .35f, BlurMaskFilter.Blur.NORMAL)
        for (d in world.dice) {
            // The long soft shadow along the lamp light, and a tight dark one right under the die on the felt.
            DiceWorld.CORNERS.forEachIndexed { i, corner ->
                val p = d.q.rotate(corner).let { V3(d.pos.x + it.x, d.pos.y + it.y, d.pos.z + it.z) }
                val k = p.y / light.y
                project(V3(p.x - light.x * k + .07f, 0f, p.z - light.z * k + .07f), pts, i * 2)
            }
            canvas.drawPath(hull(pts), shadow.apply { alpha = (110 * (1f - min(1f, d.pos.y / 6f))).toInt().coerceAtLeast(35) })
            val near = (1f - d.pos.y / 1.2f).coerceIn(0f, 1f)
            if (near > 0f) {
                DiceWorld.CORNERS.forEachIndexed { i, corner ->
                    val p = d.q.rotate(V3(corner.x * .92f, corner.y * .92f, corner.z * .92f))
                    project(V3(d.pos.x + p.x, 0f, d.pos.z + p.z), pts, i * 2)
                }
                canvas.drawPath(hull(pts), contact.apply { alpha = (150 * near).toInt() })
            }
        }
        for (d in world.dice.sortedByDescending { dist(it.pos) }) mesh(canvas, d)
    }

    /** One die: lit vertex by vertex (ivory, lamp from the upper left), faces from the atlas, then the gloss. */
    private fun mesh(canvas: android.graphics.Canvas, d: Die) {
        val q = d.q
        var n = 0
        for (v in 0 until VERTS) {
            val lx = DiceMesh.pos[v * 3]; val ly = DiceMesh.pos[v * 3 + 1]; val lz = DiceMesh.pos[v * 3 + 2]
            rot(q, lx, ly, lz); val wx = d.pos.x + rx; val wy = d.pos.y + ry; val wz = d.pos.z + rz
            world[v * 3] = wx; world[v * 3 + 1] = wy; world[v * 3 + 2] = wz
            rot(q, DiceMesh.normal[v * 3], DiceMesh.normal[v * 3 + 1], DiceMesh.normal[v * 3 + 2])
            normals[v * 3] = rx; normals[v * 3 + 1] = ry; normals[v * 3 + 2] = rz
            project(V3(wx, wy, wz), screen, v * 2)
            val diffuse = max(0f, rx * light.x + ry * light.y + rz * light.z)
            val k = min(1f, .46f + .62f * diffuse)
            colors[v] = (255 shl 24) or ((255 * k).toInt() shl 16) or ((251 * k).toInt() shl 8) or (245 * k).toInt()
            // Gloss: Blinn highlight toward the camera.
            var vx = cam.x - wx; var vy = cam.y - wy; var vz = cam.z - wz
            val vl = sqrt(vx * vx + vy * vy + vz * vz); vx /= vl; vy /= vl; vz /= vl
            var hx = light.x + vx; var hy = light.y + vy; var hz = light.z + vz
            val hl = sqrt(hx * hx + hy * hy + hz * hz); hx /= hl; hy /= hl; hz /= hl
            val nh = max(0f, rx * hx + ry * hy + rz * hz)
            val s = (255 * min(1f, style.gloss * .7f * nh.pow(90) + style.sheen * nh.pow(8))).toInt()
            gloss[v] = (255 shl 24) or (s shl 16) or (s shl 8) or s
        }
        // Only triangles that face the camera (a die is convex, so that is the whole depth sort).
        for (f in 0 until 6) {
            val base = f * DiceMesh.PER_FACE
            var t = 0
            while (t < DiceMesh.quads.size) {
                val a = base + DiceMesh.quads[t]; val b = base + DiceMesh.quads[t + 1]; val c = base + DiceMesh.quads[t + 2]
                t += 3
                val nx = normals[a * 3] + normals[b * 3] + normals[c * 3]
                val ny = normals[a * 3 + 1] + normals[b * 3 + 1] + normals[c * 3 + 1]
                val nz = normals[a * 3 + 2] + normals[b * 3 + 2] + normals[c * 3 + 2]
                if (nx * (cam.x - world[a * 3]) + ny * (cam.y - world[a * 3 + 1]) + nz * (cam.z - world[a * 3 + 2]) <= 0f) continue
                index[n++] = a.toShort(); index[n++] = b.toShort(); index[n++] = c.toShort()
            }
        }
        if (n == 0) return
        canvas.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, VERTS * 2, screen, 0, DiceMesh.uv, 0, colors, 0, index, 0, n, facePaint)
        canvas.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, VERTS * 2, screen, 0, null, 0, gloss, 0, index, 0, n, glossPaint)
    }

    private var rx = 0f; private var ry = 0f; private var rz = 0f
    private fun rot(q: Quat, x: Float, y: Float, z: Float) {
        val tx = 2 * (q.y * z - q.z * y); val ty = 2 * (q.z * x - q.x * z); val tz = 2 * (q.x * y - q.y * x)
        rx = x + q.w * tx + (q.y * tz - q.z * ty); ry = y + q.w * ty + (q.z * tx - q.x * tz); rz = z + q.w * tz + (q.x * ty - q.y * tx)
    }

    private fun dist(p: V3) = (p.x - cam.x).let { it * it } + (p.y - cam.y).let { it * it } + (p.z - cam.z).let { it * it }

    companion object {
        private val VERTS = 6 * DiceMesh.PER_FACE
        private val made = java.util.concurrent.ConcurrentHashMap<DiceStyle, DiceView>()
        fun cached(style: DiceStyle): DiceView? = made[style]
        /** Paints the material (a fraction of a second): call off the main thread. */
        fun make(style: DiceStyle): DiceView = made.getOrPut(style) { DiceView(style) }

        /** Convex hull of the 8 projected points, as a path. */
        private fun hull(pts: FloatArray): android.graphics.Path {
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

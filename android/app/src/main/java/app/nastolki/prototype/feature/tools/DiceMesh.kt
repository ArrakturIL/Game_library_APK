package app.nastolki.prototype.feature.tools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A die with really rounded edges (owner, 12.12: the dice looked rough): each face is a grid bent over a rounded
 * box, so the light rolls smoothly over every edge. Positions, normals and texture coordinates in the die's own
 * frame; the texture is a strip of six face pictures in [DiceWorld.FACE_VALUES] order.
 */
internal object DiceMesh {
    const val N = 11
    /** Edge radius as a share of the half size. */
    private const val ROUND = .32f
    const val TILE = 256
    val PER_FACE = N * N
    val pos = FloatArray(6 * PER_FACE * 3)
    val normal = FloatArray(6 * PER_FACE * 3)
    val uv = FloatArray(6 * PER_FACE * 2)
    /** Triangles of one face, as offsets into that face's vertices. */
    val quads: IntArray

    init {
        // Grid lines bunch up towards the edges, where the surface bends.
        val grid = FloatArray(N) { sin(PI / 2 * (-1 + 2.0 * it / (N - 1))).toFloat() }
        DiceWorld.AXES.forEachIndexed { f, n ->
            val a = if (n.x != 0f) V3(0f, 0f, -n.x) else if (n.y != 0f) V3(1f, 0f, 0f) else V3(n.z, 0f, 0f)
            val b = V3(n.y * a.z - n.z * a.y, n.z * a.x - n.x * a.z, n.x * a.y - n.y * a.x)
            for (j in 0 until N) for (i in 0 until N) {
                val s = grid[i]; val t = grid[j]
                val p = floatArrayOf(n.x + a.x * s + b.x * t, n.y + a.y * s + b.y * t, n.z + a.z * s + b.z * t)
                val inner = FloatArray(3) { p[it].coerceIn(-(1 - ROUND), 1 - ROUND) }
                val d = FloatArray(3) { p[it] - inner[it] }
                val len = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
                val v = f * PER_FACE + j * N + i
                for (k in 0..2) {
                    normal[v * 3 + k] = d[k] / len
                    pos[v * 3 + k] = (inner[k] + ROUND * d[k] / len) * DiceWorld.HALF
                }
                uv[v * 2] = (f + .0005f + (s + 1) / 2 * .999f) * TILE
                uv[v * 2 + 1] = (1 - t) / 2 * TILE
            }
        }
        quads = IntArray((N - 1) * (N - 1) * 6).also { q ->
            var k = 0
            for (j in 0 until N - 1) for (i in 0 until N - 1) {
                val v = j * N + i
                q[k++] = v; q[k++] = v + 1; q[k++] = v + N + 1; q[k++] = v; q[k++] = v + N + 1; q[k++] = v + N
            }
        }
    }

    private val PIPS = mapOf(
        1 to listOf(.5f to .5f), 2 to listOf(.27f to .27f, .73f to .73f), 3 to listOf(.27f to .27f, .5f to .5f, .73f to .73f),
        4 to listOf(.27f to .27f, .73f to .27f, .27f to .73f, .73f to .73f),
        5 to listOf(.27f to .27f, .73f to .27f, .5f to .5f, .27f to .73f, .73f to .73f),
        6 to listOf(.27f to .25f, .73f to .25f, .27f to .5f, .73f to .5f, .27f to .75f, .73f to .75f),
    )

    /** The six faces side by side: warm ivory, pips pressed in (dark pit, light lip below), the one is red. */
    fun atlas(): Bitmap {
        val s = TILE.toFloat()
        val bmp = Bitmap.createBitmap(TILE * 6, TILE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        DiceWorld.FACE_VALUES.forEachIndexed { f, value ->
            c.save(); c.translate(f * s, 0f)
            p.shader = RadialGradient(s * .4f, s * .35f, s * .9f, 0xFFFFFDF6.toInt(), 0xFFF1E6CC.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, s, s, p)
            val red = value == 1
            val rad = (if (red) .13f else .082f) * s
            PIPS.getValue(value).forEach { (x, y) ->
                val px = x * s; val py = y * s
                p.shader = RadialGradient(px + rad * .25f, py + rad * .3f, rad * 1.25f, 0xCCFFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
                c.drawCircle(px + rad * .12f, py + rad * .16f, rad * 1.18f, p)
                p.shader = RadialGradient(px - rad * .2f, py - rad * .25f, rad * 1.3f,
                    if (red) intArrayOf(0xFF2A0603.toInt(), 0xFF8F1C10.toInt(), 0xFFC23A2A.toInt())
                    else intArrayOf(0xFF000000.toInt(), 0xFF141210.toInt(), 0xFF3B3631.toInt()),
                    floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(px, py, rad, p)
            }
            c.restore()
        }
        return bmp
    }
}

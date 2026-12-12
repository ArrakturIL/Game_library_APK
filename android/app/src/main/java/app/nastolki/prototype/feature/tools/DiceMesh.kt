package app.nastolki.prototype.feature.tools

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

    val PIPS = mapOf(
        1 to listOf(.5f to .5f), 2 to listOf(.27f to .27f, .73f to .73f), 3 to listOf(.27f to .27f, .5f to .5f, .73f to .73f),
        4 to listOf(.27f to .27f, .73f to .27f, .27f to .73f, .73f to .73f),
        5 to listOf(.27f to .27f, .73f to .27f, .5f to .5f, .27f to .73f, .73f to .73f),
        6 to listOf(.27f to .25f, .73f to .25f, .27f to .5f, .73f to .5f, .27f to .75f, .73f to .75f),
    )

    /** Point on the unit cube for face [f] at s, t in −1..1, the same mapping as the mesh and its texture. */
    fun cubePoint(f: Int, s: Float, t: Float, out: FloatArray) {
        val n = DiceWorld.AXES[f]
        val ax = if (n.x != 0f) 0f else if (n.y != 0f) 1f else n.z
        val az = if (n.x != 0f) -n.x else 0f
        val bx = n.y * az - n.z * 0f; val by = n.z * ax - n.x * az; val bz = n.x * 0f - n.y * ax
        out[0] = n.x + ax * s + bx * t; out[1] = n.y + by * t; out[2] = n.z + az * s + bz * t
    }
}

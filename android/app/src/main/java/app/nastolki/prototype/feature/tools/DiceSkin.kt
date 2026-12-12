package app.nastolki.prototype.feature.tools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * Game dice instead of plain white ones (owner, 12.12): the pattern runs through the die as one piece (it is
 * computed in 3D, so swirls and grain carry over the edges), pips are inlaid metal or pressed paint.
 * [gloss] and [sheen] tune the highlight: resin is glassy, wood is satin.
 */
internal enum class DiceStyle(val title: String, val gloss: Float, val sheen: Float, val swatch: Int) {
    RUBY("Рубин", .9f, .14f, 0xFF9E1622.toInt()),
    OBSIDIAN("Обсидиан", 1f, .1f, 0xFF1A1716.toInt()),
    WALNUT("Орех", .25f, .1f, 0xFF6B3E1E.toInt()),
    IVORY("Кость", .55f, .08f, 0xFFEFE3C6.toInt()),
}

internal object DiceSkin {
    private const val T = DiceMesh.TILE

    fun atlas(style: DiceStyle): Bitmap {
        val px = IntArray(T * 6 * T)
        val p = FloatArray(3)
        for (f in 0 until 6) for (y in 0 until T) for (x in 0 until T) {
            DiceMesh.cubePoint(f, 2f * (x + .5f) / T - 1, 1 - 2f * (y + .5f) / T, p)
            px[y * T * 6 + f * T + x] = body(style, p[0], p[1], p[2])
        }
        val bmp = Bitmap.createBitmap(px, T * 6, T, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(bmp)
        DiceWorld.FACE_VALUES.forEachIndexed { f, value -> c.save(); c.translate(f * T.toFloat(), 0f); pips(c, style, value); c.restore() }
        return bmp
    }

    /** The material at a point of the die. */
    private fun body(style: DiceStyle, x: Float, y: Float, z: Float): Int = when (style) {
        DiceStyle.RUBY -> {
            // Deep red resin with paler swirls drifting through it.
            val n = fbm(x * 1.6f, y * 1.6f, z * 1.6f)
            val swirl = abs(sin((x * 1.1f + y * .6f - z * .8f + n * 3.4f) * 2.6f))
            val vein = smooth(.9f, 1f, swirl)
            val deep = smooth(.25f, .85f, fbm(x * .8f + 7, y * .8f, z * .8f))
            val c = mix(0xFF5C0814.toInt(), 0xFFB3202F.toInt(), deep)
            mix(mix(c, 0xFF8A1220.toInt(), smooth(.5f, .9f, swirl) * .4f), 0xFFF07A7E.toInt(), vein * .55f)
        }
        DiceStyle.OBSIDIAN -> {
            // Black glass with smoky grey clouds and a faint gold vein.
            val n = fbm(x * 2.1f + 3, y * 2.1f, z * 2.1f)
            val smoke = smooth(.45f, .9f, n)
            val vein = smooth(.985f, 1f, abs(sin((x * .7f - y * 1.2f + z * .5f + n * 2.2f) * 2.4f)))
            mix(mix(0xFF0B0A0A.toInt(), 0xFF45403C.toInt(), smoke * .55f), 0xFFD2A64E.toInt(), vein * .8f)
        }
        DiceStyle.WALNUT -> {
            // Walnut: growth rings around a slanted axis, wavy, with fine pores.
            val n = fbm(x * 1.2f, y * 1.2f + 5, z * 1.2f)
            val r = Math.hypot((y * .8f + x * .15f).toDouble(), (z * .9f + .35f).toDouble()).toFloat() * 5.5f + n * 1.4f
            val ring = smooth(.55f, 1f, abs(sin(r * 3.1416f)))
            val pore = fleck(x * 8f, y * 1.2f, z * 1.2f, 40f)
            var c = mix(0xFF85502A.toInt(), 0xFF3E200C.toInt(), ring * .85f)
            c = mix(c, 0xFF9A6236.toInt(), smooth(.6f, .9f, n) * .35f)
            mix(c, 0xFF2E180A.toInt(), smooth(.9f, 1f, pore) * .5f)
        }
        DiceStyle.IVORY -> {
            // Old bone: warm, with faint long streaks.
            val n = fbm(x * 1.4f, y * 6f, z * 1.4f)
            mix(0xFFF6EDD6.toInt(), 0xFFE2D3B0.toInt(), smooth(.45f, .95f, n) * .4f)
        }
    }

    private fun pips(c: Canvas, style: DiceStyle, value: Int) {
        val s = T.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val one = value == 1
        val rad = (if (one && style == DiceStyle.IVORY) .13f else if (one) .12f else .085f) * s
        DiceMesh.PIPS.getValue(value).forEach { (x, y) ->
            val cx = x * s; val cy = y * s
            // The bored hole: a dark rim, a light lip on its lower edge.
            paint.shader = null
            paint.color = 0x55FFFFFF; c.drawCircle(cx + rad * .08f, cy + rad * .12f, rad * 1.1f, paint)
            paint.color = 0xD0000000.toInt(); c.drawCircle(cx, cy, rad * 1.1f, paint)
            paint.shader = when (style) {
                DiceStyle.IVORY -> RadialGradient(cx - rad * .2f, cy - rad * .25f, rad * 1.3f,
                    if (one) intArrayOf(0xFF2A0603.toInt(), 0xFF8F1C10.toInt(), 0xFFC23A2A.toInt())
                    else intArrayOf(0xFF000000.toInt(), 0xFF141210.toInt(), 0xFF3B3631.toInt()),
                    floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)
                // Inlaid gold (brass on walnut): bright where the lamp catches it, upper left.
                else -> RadialGradient(cx - rad * .35f, cy - rad * .4f, rad * 1.6f,
                    if (style == DiceStyle.WALNUT) intArrayOf(0xFFF3D99A.toInt(), 0xFFC0913E.toInt(), 0xFF6E4614.toInt())
                    else intArrayOf(0xFFFFF6CF.toInt(), 0xFFE8B850.toInt(), 0xFF5E3A08.toInt()),
                    floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
            }
            c.drawCircle(cx, cy, rad, paint)
        }
    }

    private fun mix(a: Int, b: Int, k: Float): Int {
        val t = k.coerceIn(0f, 1f)
        fun ch(sh: Int) = (((a shr sh) and 255) + (((b shr sh) and 255) - ((a shr sh) and 255)) * t).toInt()
        return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun smooth(e0: Float, e1: Float, x: Float): Float { val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    private fun fleck(x: Float, y: Float, z: Float, k: Float) = hash(floor(x * k).toInt(), floor(y * k).toInt(), floor(z * k).toInt())

    private fun fbm(x: Float, y: Float, z: Float): Float {
        var sum = 0f; var amp = .5f; var f = 1f
        repeat(4) { sum += amp * noise(x * f, y * f, z * f); amp *= .5f; f *= 2.03f }
        return sum / .9375f
    }

    private fun noise(x: Float, y: Float, z: Float): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt(); val iz = floor(z).toInt()
        val fx = x - ix; val fy = y - iy; val fz = z - iz
        val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy); val w = fz * fz * (3 - 2 * fz)
        fun l(a: Float, b: Float, t: Float) = a + (b - a) * t
        return l(l(l(hash(ix, iy, iz), hash(ix + 1, iy, iz), u), l(hash(ix, iy + 1, iz), hash(ix + 1, iy + 1, iz), u), v),
            l(l(hash(ix, iy, iz + 1), hash(ix + 1, iy, iz + 1), u), l(hash(ix, iy + 1, iz + 1), hash(ix + 1, iy + 1, iz + 1), u), v), w)
    }

    private fun hash(x: Int, y: Int, z: Int): Float {
        var h = x * 374761393 + y * 668265263 + z * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777215f
    }
}

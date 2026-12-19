package app.nastolki.prototype.feature.shelves.chest

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** A float image, row by row: the working surface of the spine generator (height, masks, channels). */
internal class Plane(val w: Int, val h: Int, val v: FloatArray = FloatArray(w * h)) {
    operator fun get(x: Int, y: Int) = v[min(max(y, 0), h - 1) * w + min(max(x, 0), w - 1)]
    operator fun set(x: Int, y: Int, value: Float) { v[y * w + x] = value }
    inline fun fill(f: (x: Int, y: Int) -> Float): Plane {
        var i = 0
        for (y in 0 until h) for (x in 0 until w) v[i++] = f(x, y)
        return this
    }
    fun copy() = Plane(w, h, v.copyOf())
}

/** Small deterministic generator (SplitMix64): the same title always grows the same box, on every phone. */
internal class Seeded(seed: Long) {
    private var s = seed
    fun next(): Float {
        s += -0x61c8864680b583ebL
        var z = s
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        z = z xor (z ushr 31)
        return ((z ushr 40).toFloat() / (1 shl 24).toFloat())
    }
}

/** Value noise on a lattice [cell] pixels apart, smoothly interpolated (like the bicubic upscale in the prototype). */
internal fun smoothNoise(r: Seeded, w: Int, h: Int, cell: Float): Plane {
    val c = max(cell, 1f)
    val gw = (w / c).toInt() + 3
    val gh = (h / c).toInt() + 3
    val grid = FloatArray(gw * gh) { r.next() }
    fun s(t: Float) = t * t * (3 - 2 * t)
    return Plane(w, h).fill { x, y ->
        val fx = x / c; val fy = y / c
        val ix = floor(fx).toInt(); val iy = floor(fy).toInt()
        val tx = s(fx - ix); val ty = s(fy - iy)
        val a = grid[iy * gw + ix]; val b = grid[iy * gw + ix + 1]
        val d = grid[(iy + 1) * gw + ix]; val e = grid[(iy + 1) * gw + ix + 1]
        (a + (b - a) * tx) + ((d + (e - d) * tx) - (a + (b - a) * tx)) * ty
    }
}

/** Sum of noise octaves: [cells] in pixels, with their weights. */
internal fun fbm(r: Seeded, w: Int, h: Int, cells: FloatArray, amps: FloatArray): Plane {
    val out = Plane(w, h)
    for (k in cells.indices) {
        val n = smoothNoise(r, w, h, cells[k])
        for (i in out.v.indices) out.v[i] += n.v[i] * amps[k]
    }
    return out
}

/** Box blur three times over ≈ a Gaussian of the given radius; edges clamp. */
internal fun blur(p: Plane, radius: Float): Plane {
    val rad = max(1, (radius * .87f).toInt())
    var cur = p
    repeat(3) { cur = boxPass(boxPass(cur, rad, true), rad, false) }
    return cur
}

private fun boxPass(p: Plane, rad: Int, horizontal: Boolean): Plane {
    val out = Plane(p.w, p.h)
    val n = 2 * rad + 1
    if (horizontal) for (y in 0 until p.h) {
        var acc = 0f
        for (k in -rad..rad) acc += p[k, y]
        for (x in 0 until p.w) {
            out[x, y] = acc / n
            acc += p[x + rad + 1, y] - p[x - rad, y]
        }
    } else for (x in 0 until p.w) {
        var acc = 0f
        for (k in -rad..rad) acc += p[x, k]
        for (y in 0 until p.h) {
            out[x, y] = acc / n
            acc += p[x, y + rad + 1] - p[x, y - rad]
        }
    }
    return out
}

/** Grows bright areas by [rad] pixels (a square max filter). */
internal fun dilate(p: Plane, rad: Int): Plane {
    val row = Plane(p.w, p.h).fill { x, y -> var m = 0f; for (k in -rad..rad) m = max(m, p[x + k, y]); m }
    return Plane(p.w, p.h).fill { x, y -> var m = 0f; for (k in -rad..rad) m = max(m, row[x, y + k]); m }
}

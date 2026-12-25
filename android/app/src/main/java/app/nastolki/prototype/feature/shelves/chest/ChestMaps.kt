package app.nastolki.prototype.feature.shelves.chest

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The owner's style Г (18.12): a brass-bound chest. Dark board, brass corner caps, rivets and two bands, the
 * title in gold on a dark plaque. Everything is grown from the title, so each game has its own grain.
 *
 * [albedo] has ambient occlusion and the lid seam baked in (they do not depend on the lamp); [relief] carries the
 * surface normal in red/green and the metal mask in blue, for the lamp to be applied live while the phone tilts.
 */
internal class ChestMaps(val w: Int, val h: Int, val albedo: IntArray, val relief: IntArray, val side: Int)

/** Where the title goes on a face [w]×[h] px at [r] px per unit: the plaque, inset from its rim. */
internal fun chestTextArea(w: Int, h: Int, r: Float): FloatArray {
    val cx = w / 2f; val cy = h * .5f
    val across = w - r * 7f; val along = h * .62f
    return floatArrayOf(cx - across / 2f, cy - along / 2f, cx + across / 2f, cy + along / 2f)
}

/** The plaque itself: left, top, right, bottom. */
private fun chestPlaque(w: Int, h: Int, r: Float) = floatArrayOf(r * 2.2f, h * .165f, w - r * 2.2f, h * .835f)

internal fun chestMaps(seed: Long, face: Int, w: Int, h: Int, r: Float, text: Plane): ChestMaps {
    val rnd = Seeded(seed)
    val base = floatArrayOf((face shr 16 and 255) * .75f, (face shr 8 and 255) * .75f, (face and 255) * .75f)
    val board = fbm(rnd, w, h, floatArrayOf(2.2f * r, .9f * r, .33f * r, .11f * r), floatArrayOf(.4f, .3f, .2f, .1f))
    val plaqueTex = fbm(Seeded(seed xor 0x5eed), w, h, floatArrayOf(1.3f * r, .45f * r, .22f * r, .11f * r), floatArrayOf(.3f, .3f, .2f, .2f))
    val cs = r * 6f
    val (px0, py0, px1, py1) = chestPlaque(w, h, r)
    val height = Plane(w, h)
    val metal = Plane(w, h)
    val col = Array(3) { Plane(w, h) }
    val rivetAt = floatArrayOf(r * 2.4f, r * 2.4f, w - r * 2.4f, r * 2.4f, r * 2.4f, h - r * 2.4f, w - r * 2.4f, h - r * 2.4f)
    val brassC = floatArrayOf(176f, 128f, 56f)
    val plaqueC = floatArrayOf(58f, 40f, 26f)
    for (y in 0 until h) for (x in 0 until w) {
        val fx = x + .5f; val fy = y + .5f
        var corner = 0f
        for ((cx, cy) in CORNERS) {
            val ax = abs(fx - cx * w); val ay = abs(fy - cy * h)
            if (ax + ay < cs * 1.45f) corner = max(corner, ((cs - max(ax, ay)) / r * 1.5f).coerceIn(0f, 1f))
        }
        var rivet = 0f
        for (k in 0 until 4) {
            val d = hypot(fx - rivetAt[2 * k], fy - rivetAt[2 * k + 1]) / (r * 1.1f)
            if (d < 1f) rivet = max(rivet, sqrt(1f - d))
        }
        val band = if (abs(fy - h * .12f) < r * .9f || abs(fy - h * .88f) < r * .9f) 1f else 0f
        val pd = min(min(fx - px0, px1 - fx), min(fy - py0, py1 - fy))
        val plaque = (pd / (r * .8f)).coerceIn(0f, 1f)
        val rim = (1f - abs(pd - r * .7f) / (r * .7f)).coerceIn(0f, 1f).pow(1.5f)
        val brass = (corner + band + rim).coerceIn(0f, 1f)
        val b = board[x, y]
        val pt = plaqueTex[x, y]
        for (c in 0..2) {
            var v = base[c] * (.85f + .3f * b)
            v = v * (1 - brass) + brassC[c] * brass
            v = v * (1 - plaque) + plaqueC[c] * (.8f + .4f * pt) * plaque
            col[c][x, y] = v
        }
        height[x, y] = b * .3f + corner * 1.2f + band + rivet * 1.6f + rim * 1.2f + plaque * .5f
        metal[x, y] = (brass + rivet).coerceIn(0f, 1f)
    }
    stampTitle(text, r, height, metal, col)
    return pack(height, metal, col, r, w, h, base)
}

private val CORNERS = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f)
private val GOLD = floatArrayOf(216f, 175f, 89f)

/** fit.ts title, raised in gold: a pressed bed round the letters, a dark halo, then the letters themselves. */
private fun stampTitle(text: Plane, r: Float, height: Plane, metal: Plane, col: Array<Plane>) {
    val soft = blur(text, r * .35f)
    val flat = dilate(text, 2)
    val halo = blur(dilate(text, 3), r * .9f)
    for (i in height.v.indices) {
        val t = text.v[i]
        height.v[i] = height.v[i] * (1 - flat.v[i] * .85f) + soft.v[i] * 1.4f
        metal.v[i] = max(metal.v[i], t)
        for (c in 0..2) col[c].v[i] = col[c].v[i] * (1 - .4f * halo.v[i]) * (1 - t) + GOLD[c] * t
    }
}

private fun pack(height: Plane, metal: Plane, col: Array<Plane>, r: Float, w: Int, h: Int, base: FloatArray): ChestMaps {
    val top = height.v.max().coerceAtLeast(1e-3f)
    val norm = Plane(w, h, FloatArray(w * h) { height.v[it] / top })
    val cave = blur(norm, r * 2f)
    // Slopes per pixel shrink as the texture gets finer: keep the relief the same depth in units.
    val k = r / 3f
    val seam = (h * .80f).toInt()
    val (px0, _, px1, py1) = chestPlaque(w, h, r)
    val albedo = IntArray(w * h)
    val relief = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w + x
        val ao = (1f - (cave.v[i] - norm.v[i]) * 1.6f).coerceIn(.55f, 1f)
        var shade = ao
        // The lid seam runs under the plaque, not across the words.
        val onPlate = x > px0 && x < px1 && y < py1
        if (y >= seam && !onPlate) shade *= .9f
        if (abs(y - seam) < r / 2f && !onPlate) shade *= .45f
        fun ch(c: Int) = (col[c].v[i] * shade).toInt().coerceIn(0, 255)
        albedo[i] = (0xFF shl 24) or (ch(0) shl 16) or (ch(1) shl 8) or ch(2)
        val gx = (height[x + 1, y] - height[x - 1, y]) * .5f * k
        val gy = (height[x, y + 1] - height[x, y - 1]) * .5f * k
        val len = sqrt(gx * gx + gy * gy + 1f)
        val nx = ((-gx / len * .5f + .5f) * 255).toInt().coerceIn(0, 255)
        val ny = ((-gy / len * .5f + .5f) * 255).toInt().coerceIn(0, 255)
        val m = (metal.v[i] * 255).toInt().coerceIn(0, 255)
        relief[i] = (0xFF shl 24) or (nx shl 16) or (ny shl 8) or m
    }
    val side = (0xFF shl 24) or ((base[0] * .8f).toInt() shl 16) or ((base[1] * .8f).toInt() shl 8) or (base[2] * .8f).toInt()
    return ChestMaps(w, h, albedo, relief, side)
}

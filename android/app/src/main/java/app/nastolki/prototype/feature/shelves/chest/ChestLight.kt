package app.nastolki.prototype.feature.shelves.chest

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The cubby lamp on the front face: per-pixel light from the relief map, so the brass glints and the raised gold
 * title catch the light as the phone tilts (the eye moves, the highlights follow). Coordinates are the face's own
 * pixels, y down, z out of the screen towards the viewer.
 *
 * [SHADER] runs on the GPU (AGSL, Android 13+); [bake] is the same formula on the CPU for older phones and tests.
 */
internal object ChestLight {
    const val SHADER = """
uniform shader albedo;
uniform shader relief;
uniform float2 size;
uniform float3 lamp;
uniform float3 eye;
uniform float unit;
half4 main(float2 p) {
    half3 a = albedo.eval(p).rgb;
    half4 rl = relief.eval(p);
    float3 n = float3(rl.r * 2.0 - 1.0, rl.g * 2.0 - 1.0, 0.0);
    n.z = sqrt(max(0.0, 1.0 - dot(n.xy, n.xy)));
    float3 P = float3(p, 0.0);
    float3 toLamp = lamp - P;
    float3 L = normalize(toLamp);
    float3 V = normalize(eye - P);
    float3 H = normalize(L + V);
    float diff = max(dot(n, L), 0.0);
    float spec = max(dot(n, H), 0.0);
    float d = length(toLamp) / (unit * 64.0);
    float fall = 1.0 / (0.55 + d * d * 0.7);
    float metal = rl.b;
    half3 col = a * half(0.30 + 0.80 * diff * fall);
    col += half(metal * pow(spec, 38.0) * 1.3 * fall) * half3(1.0, 0.925, 0.745);
    col += half((1.0 - metal) * pow(spec, 14.0) * 0.22 * fall);
    float e = clamp(min(p.x, size.x - p.x) / (unit * 2.5), 0.0, 1.0);
    col *= half(0.80 + 0.20 * e);
    return half4(clamp(col, 0.0, 1.0), 1.0);
}
"""

    /** Same light as [SHADER], painted once: ARGB pixels. */
    fun bake(maps: ChestMaps, lamp: FloatArray, eye: FloatArray, unit: Float): IntArray {
        val out = IntArray(maps.w * maps.h)
        for (y in 0 until maps.h) for (x in 0 until maps.w) {
            val i = y * maps.w + x
            val rl = maps.relief[i]
            val nx = (rl shr 16 and 255) / 255f * 2 - 1
            val ny = (rl shr 8 and 255) / 255f * 2 - 1
            val nz = sqrt(max(0f, 1 - nx * nx - ny * ny))
            val metal = (rl and 255) / 255f
            val px = x + .5f; val py = y + .5f
            val lx = lamp[0] - px; val ly = lamp[1] - py; val lz = lamp[2]
            val ll = sqrt(lx * lx + ly * ly + lz * lz)
            val vx = eye[0] - px; val vy = eye[1] - py; val vz = eye[2]
            val vl = sqrt(vx * vx + vy * vy + vz * vz)
            var hx = lx / ll + vx / vl; var hy = ly / ll + vy / vl; var hz = lz / ll + vz / vl
            val hl = sqrt(hx * hx + hy * hy + hz * hz); hx /= hl; hy /= hl; hz /= hl
            val diff = max(0f, (nx * lx + ny * ly + nz * lz) / ll)
            val spec = max(0f, nx * hx + ny * hy + nz * hz)
            val d = ll / (unit * 64f)
            val fall = 1f / (.55f + d * d * .7f)
            val lit = .30f + .80f * diff * fall
            val sm = metal * spec.pow(38f) * 1.3f * fall
            val sp = (1 - metal) * spec.pow(14f) * .22f * fall
            val e = (minOf(px, maps.w - px) / (unit * 2.5f)).coerceIn(0f, 1f)
            val edge = .80f + .20f * e
            val a = maps.albedo[i]
            fun ch(v: Int, tint: Float) = (((v / 255f) * lit + sm * tint + sp) * edge * 255f).toInt().coerceIn(0, 255)
            out[i] = (0xFF shl 24) or (ch(a shr 16 and 255, 1f) shl 16) or (ch(a shr 8 and 255, .925f) shl 8) or ch(a and 255, .745f)
        }
        return out
    }

    /** The cubby lamp over a face [w]×[h] px: above its top, a little in front, as in the 3D sketch. */
    fun lamp(w: Int, h: Int, dx: Float = 0f): FloatArray = floatArrayOf(w / 2f + dx, -h * .28f, h * .95f)
}

package app.nastolki.prototype.feature.room.case3d

import app.nastolki.prototype.feature.room.home3d.HomeLampSway
import app.nastolki.prototype.feature.room.home3d.HomeTilt
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Scene
import com.google.android.filament.Texture
import com.google.android.filament.View
import java.nio.ByteBuffer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The lamp over the toolbox table and what brass and glass see of the room around them. */
internal class CaseLight(private val engine: Engine, private val scene: Scene) {
    private val entities = EntityManager.get()
    private val lamp = entities.create()
    private val hearth = entities.create()
    private val sway = HomeLampSway()
    private val mirror = roomInBrass(engine)
    private val indirect: IndirectLight
    private var last = 0L

    init {
        LightManager.Builder(LightManager.Type.SPOT)
            .color(1f, .79f, .54f).intensityCandela(15.6f)
            .position(LAMP.x, LAMP.y, LAMP.z).direction(CaseTimeline.TABLE_X - LAMP.x, CaseTimeline.TABLE_TOP - LAMP.y, -LAMP.z)
            .spotLightCone(.20f, .60f).falloff(4.5f).castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 2048
                constantBias = .0005f
                normalBias = .5f
                blurWidth = 16f
            }).build(engine, lamp)
        LightManager.Builder(LightManager.Type.POINT)
            .color(1f, .6f, .31f).intensityCandela(.8f).position(.6f, 2.2f, -1.2f).falloff(5f).build(engine, hearth)
        scene.addEntity(lamp)
        scene.addEntity(hearth)
        indirect = IndirectLight.Builder().reflections(mirror).irradiance(1, floatArrayOf(.9f, .75f, .57f)).intensity(.5f).build(engine)
        scene.indirectLight = indirect
    }

    /** The lamp hangs on a cord: true while it still follows the phone. */
    fun swing(tilt: HomeTilt, nanos: Long): Boolean {
        val moving = sway.step(tilt, if (last == 0L) 1f / 60f else (nanos - last) / 1e9f)
        last = if (moving) nanos else 0L
        val manager = engine.lightManager
        manager.setPosition(manager.getInstance(lamp), LAMP.x + .1f * sway.y, LAMP.y, LAMP.z + .17f * sway.x)
        return moving
    }

    fun destroy() {
        scene.indirectLight = null
        engine.destroyIndirectLight(indirect)
        engine.destroyTexture(mirror)
        for (id in listOf(lamp, hearth)) { scene.removeEntity(id); engine.destroyEntity(id); entities.destroy(id) }
    }

    companion object {
        /** The same place as in android/tools/build-case-scene.py: behind the leaning lid's edge and to the left, so the lid, the case and the things throw their shadows down and to the right. */
        private val LAMP = Vec3(CaseTimeline.TABLE_X + .75f, 2.25f, -.8f)

        /** Soft shadow edges, and corners the light does not reach. */
        fun prepare(engine: Engine, view: View) {
            view.setShadowType(View.ShadowType.VSM)
            view.vsmShadowOptions = View.VsmShadowOptions().apply {
                lightBleedReduction = .2f
                highPrecision = Texture.isTextureFormatMipmappable(engine, Texture.InternalFormat.RG32F)
            }
            view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
                enabled = true
                radius = .03f
                intensity = 1.2f
                power = 1.2f
                bias = .0005f
                quality = View.QualityLevel.MEDIUM
                lowPassFilter = View.QualityLevel.MEDIUM
                upsampling = View.QualityLevel.HIGH
            }
        }
    }
}

/** One glow seen in polished things: where from, its colour, how bright and how wide. */
private class Glow(from: Vec3, val color: FloatArray, val power: Float, val width: Float) { val from = from.normalized() }

private val GLOWS = listOf(
    Glow(Vec3(.45f, .85f, -.5f), floatArrayOf(1f, .82f, .55f), 3.2f, .10f),
    Glow(Vec3(-.5f, .5f, .7f), floatArrayOf(.9f, .55f, .28f), .8f, .25f),
    Glow(Vec3(0f, -1f, 0f), floatArrayOf(.10f, .20f, .12f), .7f, .7f),
)
private const val MIRROR = 32
private const val MIRROR_LEVELS = 6

/** The room as brass and glass reflect it: the lamp, a warm glow from the shelves, the felt below. Rougher things see it blurred. */
internal fun roomInBrass(engine: Engine): Texture {
    val texture = Texture.Builder().width(MIRROR).height(MIRROR).levels(MIRROR_LEVELS)
        .sampler(Texture.Sampler.SAMPLER_CUBEMAP).format(Texture.InternalFormat.RGBA8).build(engine)
    for (level in 0 until MIRROR_LEVELS) {
        val n = MIRROR shr level
        val pixels = mirrorLevel(n, level / (MIRROR_LEVELS - 1f))
        // Row by row: the Android binding of Filament halves the height it is given once more for every level when it
        // counts the bytes (Texture.cpp, getTextureDataSize), then refuses the picture as too short. One row stays one row.
        val row = n * 4
        for (face in 0 until 6) for (y in 0 until n) {
            val buffer = ByteBuffer.allocateDirect(row).put(pixels, (face * n + y) * row, row).apply { rewind() }
            texture.setImage(engine, level, 0, y, face, n, 1, 1,
                Texture.PixelBufferDescriptor(buffer, Texture.Format.RGBA, Texture.Type.UBYTE))
        }
    }
    return texture
}

/** Six sides of [n]×[n], in the order +X −X +Y −Y +Z −Z. */
internal fun mirrorLevel(n: Int, rough: Float): ByteArray {
    val out = ByteArray(n * n * 4 * 6)
    var k = 0
    for (side in 0 until 6) for (row in 0 until n) for (col in 0 until n) {
        val u = (col + .5f) / n * 2 - 1
        val v = (row + .5f) / n * 2 - 1
        val d = when (side) {
            0 -> Vec3(1f, -v, -u); 1 -> Vec3(-1f, -v, u); 2 -> Vec3(u, 1f, v)
            3 -> Vec3(u, -1f, -v); 4 -> Vec3(u, -v, 1f); else -> Vec3(-u, -v, -1f)
        }.normalized()
        val c = floatArrayOf(.10f, .07f, .05f)
        for (g in GLOWS) {
            val wide = g.width + rough * rough * .9f
            val light = g.power * exp((d.dot(g.from) - 1f) / wide) * min(1f, g.width / wide * 1.6f)
            for (i in 0 until 3) c[i] += g.color[i] * light
        }
        for (i in 0 until 3) out[k++] = max(0, min(255, (c[i] * 127.5f).roundToInt())).toByte()
        out[k++] = 255.toByte()
    }
    return out
}

package app.nastolki.prototype.feature.tools.first3d

import app.nastolki.prototype.feature.room.case3d.Vec3
import app.nastolki.prototype.feature.room.case3d.roomInBrass
import app.nastolki.prototype.feature.room.home3d.HomeLampSway
import app.nastolki.prototype.feature.room.home3d.HomeTilt
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Scene
import com.google.android.filament.Texture
import com.google.android.filament.View

/** The room's even light, and the lamp that chooses: at dusk only the lamp is left. */
internal class FirstLight(private val engine: Engine, private val scene: Scene) {
    private val entities = EntityManager.get()
    private val room = entities.create()
    private val lamp = entities.create()
    private val sway = HomeLampSway()
    private val mirror = roomInBrass(engine)
    private val indirect = IndirectLight.Builder().reflections(mirror).irradiance(1, floatArrayOf(.95f, .85f, .68f))
        .intensity(DAY).build(engine)
    private var last = 0L

    init {
        LightManager.Builder(LightManager.Type.SPOT).color(1f, .86f, .66f).intensityCandela(ROOM)
            .position(ROOM_AT.x, ROOM_AT.y, ROOM_AT.z).direction(-ROOM_AT.x, -ROOM_AT.y, -ROOM_AT.z)
            .spotLightCone(.45f, .8f).falloff(50f).castShadows(true).shadowOptions(shadows(14f)).build(engine, room)
        LightManager.Builder(LightManager.Type.SPOT).color(1f, .84f, .62f).intensityCandela(0f)
            .position(LAMP_AT.x, LAMP_AT.y, LAMP_AT.z).direction(-LAMP_AT.x, .35f - LAMP_AT.y, -LAMP_AT.z)
            .spotLightCone(.12f, .42f).falloff(20f).castShadows(true).shadowOptions(shadows(10f)).build(engine, lamp)
        scene.addEntity(room)
        scene.addEntity(lamp)
        scene.indirectLight = indirect
    }

    private fun shadows(blur: Float) = LightManager.ShadowOptions().apply {
        mapSize = 1024
        constantBias = .0005f
        normalBias = .5f
        blurWidth = blur
    }

    /** [over]: the place on the felt the lamp hangs over. True while the room's light still sways after the phone. */
    fun set(over: Vec3?, dusk: Float, tilt: HomeTilt, nanos: Long): Boolean {
        val moving = sway.step(tilt, if (last == 0L) 1f / 60f else (nanos - last) / 1e9f)
        last = if (moving) nanos else 0L
        val lights = engine.lightManager
        val a = lights.getInstance(room)
        val b = lights.getInstance(lamp)
        lights.setPosition(a, ROOM_AT.x + 2.4f * sway.x, ROOM_AT.y, ROOM_AT.z + 2.4f * sway.y)
        lights.setIntensityCandela(a, ROOM * (1f - dusk))
        lights.setIntensityCandela(b, if (over == null) 0f else LAMP * dusk)
        if (over != null) lights.setPosition(b, over.x + LAMP_AT.x, LAMP_AT.y, over.z + LAMP_AT.z)
        indirect.intensity = DAY + (NIGHT - DAY) * dusk
        return moving
    }

    fun destroy() {
        scene.indirectLight = null
        engine.destroyIndirectLight(indirect)
        engine.destroyTexture(mirror)
        for (id in listOf(room, lamp)) { scene.removeEntity(id); engine.destroyEntity(id); entities.destroy(id) }
    }

    companion object {
        private const val DAY = .40f
        private const val NIGHT = .16f
        private const val ROOM = 780f
        private const val LAMP = 288f
        private val ROOM_AT = Vec3(-5f, 15f, 5f)
        /** From the player's side and the left: the light falls on the faces, the shadows go back and to the right. */
        private val LAMP_AT = Vec3(-2.4f, 5f, 2.4f)

        fun prepare(engine: Engine, view: View) {
            view.setShadowType(View.ShadowType.VSM)
            view.vsmShadowOptions = View.VsmShadowOptions().apply {
                lightBleedReduction = .2f
                highPrecision = Texture.isTextureFormatMipmappable(engine, Texture.InternalFormat.RG32F)
            }
            view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
                enabled = true
                radius = .25f
                intensity = 1.3f
                power = 1.2f
                bias = .002f
                quality = View.QualityLevel.MEDIUM
                lowPassFilter = View.QualityLevel.MEDIUM
                upsampling = View.QualityLevel.HIGH
            }
        }
    }
}

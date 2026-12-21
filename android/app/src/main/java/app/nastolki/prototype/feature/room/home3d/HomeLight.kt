package app.nastolki.prototype.feature.room.home3d

import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.Scene
import com.google.android.filament.View
import kotlin.math.PI
import kotlin.math.abs

/**
 * Where the room's lamp hangs right now, in tilts of the phone. It hangs on a chain: it lags behind the hand,
 * swings past and settles, and the shadows it casts slide with it.
 */
internal class HomeLampSway {
    var x = 0f
        private set
    var y = 0f
        private set
    private var vx = 0f
    private var vy = 0f

    fun push(speed: Float) { vx += speed }

    fun settle(at: HomeTilt) { x = at.x; y = at.y; vx = 0f; vy = 0f }

    /** Moves on by [seconds]; false once the lamp hangs still and no more frames are needed. */
    fun step(at: HomeTilt, seconds: Float): Boolean {
        // Fixed small steps: a slow frame must not blow the spring up.
        var left = seconds.coerceIn(0f, .5f)
        while (left > 0f) {
            val dt = minOf(left, .008f)
            vx += (STIFFNESS * (at.x - x) - DAMPING * vx) * dt
            vy += (STIFFNESS * (at.y - y) - DAMPING * vy) * dt
            x += vx * dt
            y += vy * dt
            left -= dt
        }
        if (abs(at.x - x) + abs(at.y - y) > STILL || abs(vx) + abs(vy) > STILL * 4f) return true
        settle(at)
        return false
    }

    private companion object {
        const val STIFFNESS = 14f
        const val DAMPING = 2.1f
        const val STILL = .004f
    }
}

/** The two lamps whose real shadows fall on the shelves, the boxes and the felt. */
internal class HomeLight(private val engine: Engine, private val scene: Scene) {
    private val entities = EntityManager.get()
    private val manager = engine.lightManager
    private val overhead = entities.create()
    private val low = entities.create()
    private val sway = HomeLampSway()
    private var last = 0L

    init {
        // Over the cabinet: the crown, the shelves and the uprights shade the boxes standing behind them.
        LightManager.Builder(LightManager.Type.SPOT).color(1f, .86f, .66f).intensityCandela(230f / PI.toFloat())
            .direction(-.13f, -.82f, -.55f).falloff(16f).spotLightCone(.5f, 1f).castShadows(true)
            .shadowOptions(shadows(12f)).build(engine, overhead)
        // From the left and low: the objects on the table throw long shadows over the felt.
        LightManager.Builder(LightManager.Type.SPOT).color(1f, .84f, .62f).intensityCandela(900f / PI.toFloat())
            .direction(.805f, -.315f, -.50f).falloff(40f).spotLightCone(.2f, .36f).castShadows(true)
            .shadowOptions(shadows(9f)).build(engine, low)
        place()
        scene.addEntity(overhead)
        scene.addEntity(low)
    }

    private fun shadows(blur: Float) = LightManager.ShadowOptions().apply {
        mapSize = 2048
        blurWidth = blur
        // The blurred map starts a hair away from the object; the last millimetres are traced on screen.
        screenSpaceContactShadows = true
        stepCount = 8
        maxShadowDistance = .08f
    }

    /** Sets the lamp swinging as the room comes into view. */
    fun push() = sway.push(1.1f)

    fun settle(tilt: HomeTilt) { sway.settle(tilt); last = 0L; place() }

    /** True while the lamp is still swinging and the next frame will differ. */
    fun swing(tilt: HomeTilt, nanos: Long): Boolean {
        val seconds = if (last == 0L) 1f / 60f else (nanos - last) / 1e9f
        val moving = sway.step(tilt, seconds)
        last = if (moving) nanos else 0L
        place()
        return moving
    }

    private fun place() {
        manager.setPosition(manager.getInstance(overhead), .7f - 1.3f * sway.x, 4.1f, 2.6f + .5f * sway.y)
        manager.setPosition(manager.getInstance(low), -7f, 1.1f + 1.4f * sway.y, 5f + 2f * sway.x)
    }

    fun destroy() {
        for (id in listOf(overhead, low)) { scene.removeEntity(id); engine.destroyEntity(id); entities.destroy(id) }
    }

    companion object {
        /** Soft shadow edges and darker corners where the light does not reach. */
        fun prepare(view: View) {
            view.setShadowType(View.ShadowType.VSM)
            view.vsmShadowOptions = View.VsmShadowOptions().apply { lightBleedReduction = .3f }
            view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
                enabled = true
                radius = .3f
                intensity = 2.2f
                power = 1.3f
                bias = .002f
                quality = View.QualityLevel.MEDIUM
                lowPassFilter = View.QualityLevel.MEDIUM
                upsampling = View.QualityLevel.HIGH
            }
        }
    }
}

package app.nastolki.prototype.feature.room.home3d

import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.Scene
import com.google.android.filament.Texture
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

/** Counts slow frames while the picture moves; [late] turns true once, when the phone clearly cannot keep up. */
internal class HomePace {
    private var last = 0L
    private var slow = 0
    private var seen = 0
    private var done = false

    fun late(nanos: Long, moving: Boolean): Boolean {
        val gap = if (last == 0L) 0f else (nanos - last) / 1e6f
        last = if (moving) nanos else 0L
        if (done || gap <= 0f) return false
        seen++
        if (gap > SLOW_MS) slow++
        if (seen < WINDOW) return false
        done = slow > WINDOW / 2
        seen = 0
        slow = 0
        return done
    }

    private companion object {
        const val SLOW_MS = 24f
        const val WINDOW = 60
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
            .shadowOptions(shadows(6f)).build(engine, overhead)
        // From the left and low: the objects on the table throw long shadows over the felt.
        LightManager.Builder(LightManager.Type.SPOT).color(1f, .84f, .62f).intensityCandela(1000f / PI.toFloat())
            // A longer falloff also stretches the shadow map's depth, and thin things lose their shadow to its bias.
            .direction(.856f, -.310f, -.413f).falloff(19f).spotLightCone(.23f, .34f).castShadows(true)
            .shadowOptions(shadows(4f)).build(engine, low)
        place()
        scene.addEntity(overhead)
        scene.addEntity(low)
    }

    private fun shadows(blur: Float) = LightManager.ShadowOptions().apply {
        mapSize = 1024
        constantBias = .0005f
        normalBias = .5f
        blurWidth = blur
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

    /** Where the low lamp hangs now. */
    val lamp get() = HomeVector(-7f, .9f + 1.2f * sway.y, 4f + 1.4f * sway.x)

    private fun place() {
        manager.setPosition(manager.getInstance(overhead), .7f - 1.3f * sway.x, 4.1f, 2.6f + .5f * sway.y)
        lamp.let { manager.setPosition(manager.getInstance(low), it.x, it.y, it.z) }
    }

    fun destroy() {
        for (id in listOf(overhead, low)) { scene.removeEntity(id); engine.destroyEntity(id); entities.destroy(id) }
    }

    companion object {
        /** For a phone that cannot keep up: the lamps and their shadows stay, the darkened corners go. */
        fun lighten(view: View) {
            view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply { enabled = false }
        }

        /** Soft shadow edges and darker corners where the light does not reach. */
        fun prepare(engine: Engine, view: View) {
            view.setShadowType(View.ShadowType.VSM)
            view.vsmShadowOptions = View.VsmShadowOptions().apply {
                lightBleedReduction = .15f
                // A tile lies closer to the felt than half floats can tell apart over the lamp's whole reach:
                // its shadow came and went with every move of the lamp (owner, 22.12).
                highPrecision = Texture.isTextureFormatMipmappable(engine, Texture.InternalFormat.RG32F)
            }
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

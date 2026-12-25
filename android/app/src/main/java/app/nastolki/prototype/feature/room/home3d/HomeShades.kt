package app.nastolki.prototype.feature.room.home3d

import com.google.android.filament.Engine
import com.google.android.filament.Scene
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.sqrt

/**
 * Shadows of the things that lie flat on the felt. A tile is so close to the cloth that the shadow map now saw the
 * gap and now lost it, and the whole shadow blinked (owner, 22.12). An unseen twin casts it instead, shrunk towards
 * the lamp: from the lamp it has the very same outline, but it hangs far above the cloth.
 */
internal class HomeShades(private val engine: Engine, private val scene: Scene, private val asset: FilamentAsset) {
    private val transform = engine.transformManager
    private val renderable = engine.renderableManager
    private val twins = mutableMapOf<String, Int>()
    private val models = mutableMapOf<String, FloatArray>()

    private var lift = LIFT

    /** Takes over the shadow of [node] standing at [model]; false when it has no twin and casts its own. */
    fun put(node: String, model: FloatArray): Boolean {
        if (node !in SHADED) return false
        if (node !in models) {
            val id = twins.getOrPut(node) { asset.getFirstEntityByName("Shade_$node") }
            val handle = renderable.getInstance(id)
            if (id == 0 || handle == 0) return false
            for (part in 0 until renderable.getPrimitiveCount(handle)) renderable.getMaterialInstanceAt(handle, part).apply {
                setColorWrite(false)
                setDepthWrite(false)
            }
            renderable.setCastShadows(handle, true)
            renderable.setReceiveShadows(handle, false)
            scene.addEntity(id)
        }
        models[node] = model
        return true
    }

    /** On the felt under an opened game the things lie close to its box, and a high twin would spot the lid. */
    fun lie(slope: Float) { lift = LIFT + (OPEN_LIFT - LIFT) * slope }

    fun remove(node: String) { if (models.remove(node) != null) scene.removeEntity(twins.getValue(node)) }

    /** Follows the [lamp]: the outline holds only as long as both stay on its rays. */
    fun follow(lamp: HomeVector) {
        for ((node, model) in models) transform.setTransform(transform.getInstance(twins.getValue(node)), towards(lamp, model, lift))
    }

    fun clear() { models.keys.toList().forEach(::remove) }

    internal companion object {
        val SHADED = setOf("Age", "Cards", "Played", "Owner", "Die", "Stat_0", "Stat_1", "Stat_2", "Stat_3")
        /** Room units above the thing itself; the felt is some eight units away from the lamp. */
        const val LIFT = .8f
        const val OPEN_LIFT = .22f

        /** [model] scaled about the [lamp] so that its middle comes [lift] closer. */
        fun towards(lamp: HomeVector, model: FloatArray, lift: Float = LIFT): FloatArray {
            val way = HomeVector(model[12], model[13], model[14]) - lamp
            val k = 1f - lift / sqrt(way.dot(way))
            val at = floatArrayOf(lamp.x, lamp.y, lamp.z)
            return FloatArray(16) { i ->
                val row = i % 4
                if (row == 3) model[i] else model[i] * k + if (i >= 12) at[row] * (1f - k) else 0f
            }
        }
    }
}

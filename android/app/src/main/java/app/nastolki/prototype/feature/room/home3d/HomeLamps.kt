package app.nastolki.prototype.feature.room.home3d

import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.Scene

/** A warm emitter per cubby. Small ranges keep adjacent cells dark below their dividers. */
internal class HomeLamps(private val engine: Engine, private val scene: Scene) {
    private val entities = EntityManager.get()
    private val manager = engine.lightManager
    private val ids = IntArray(HOME_CUBBIES) { entities.create() }
    private val inScene = BooleanArray(ids.size)

    init {
        for (id in ids) LightManager.Builder(LightManager.Type.POINT).color(1f, .63f, .31f)
            .intensityCandela(.70f).falloff(.9f).build(engine, id)
    }

    fun update(parts: List<HomeDraw>, projection: HomeProjection) {
        val use = BooleanArray(ids.size)
        for (part in parts) {
            if (!part.node.startsWith("Cubby_")) continue
            val i = part.node.substringAfter('_').toIntOrNull()?.takeIf { it in ids.indices } ?: continue
            val rect = part.rect
            val p = projection.unproject(rect.centerX, rect.top + rect.height * .12f, part.z - .025f)
            manager.setPosition(manager.getInstance(ids[i]), p.x, p.y, p.z)
            if (!inScene[i]) scene.addEntity(ids[i])
            use[i] = true
        }
        for (i in ids.indices) {
            if (inScene[i] && !use[i]) scene.removeEntity(ids[i])
            inScene[i] = use[i]
        }
    }

    fun destroy() {
        for (id in ids) { scene.removeEntity(id); engine.destroyEntity(id); entities.destroy(id) }
    }
}

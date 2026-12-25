package app.nastolki.prototype.feature.room.home3d

import android.graphics.Bitmap
import com.google.android.filament.Engine
import com.google.android.filament.Scene
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.android.TextureHelper
import com.google.android.filament.gltfio.FilamentAsset
import app.nastolki.prototype.ui.RoomRect
import kotlin.math.cos
import kotlin.math.sin

internal data class HomeDraw(
    val node: String,
    val rect: RoomRect,
    val z: Float,
    val depth: Float,
    val light: Float = 1f,
    val angle: Float = 0f,
    val image: Bitmap? = null,
    val normal: Bitmap? = null,
    val metal: Bitmap? = null,
    val lit: Boolean = false,
    /** Belongs to the opened game and comes in with it, see [HomeMove.arriving]. */
    val arrives: Boolean = false,
    val model: HomeModel? = null,
    /** Stands in for something that is still being painted. */
    val bare: Boolean = false,
    /** Moves with the cabinet, whatever the node's name. */
    val staged: Boolean = false,
    /** Lettering: the thing it is written on, or an empty name when its own depth is already right. */
    val on: String? = null,
)

/** Move and reuse a bounded pool; neither layer creation nor texture decoding runs in the render loop. */
internal class HomeMeshes(
    private val engine: Engine, private val scene: Scene, private val asset: FilamentAsset,
) {
    private val transform = engine.transformManager
    private val renderable = engine.renderableManager
    val shades = HomeShades(engine, scene, asset)
    private val seen = mutableMapOf<String, Int>()
    private val active = mutableMapOf<String, HomeDraw>()
    private val bound = mutableMapOf<Pair<String, String>, Pair<Bitmap, Texture>>()
    private val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR,
        TextureSampler.WrapMode.CLAMP_TO_EDGE).apply { anisotropy = 4f }

    fun update(all: List<HomeDraw>, p: HomeProjection) {
        // Lettering without a picture yet is still drawn by Compose.
        val draws = all.filterNot { it.bare && it.image == null }
        val names = draws.mapTo(mutableSetOf(), HomeDraw::node)
        for (previous in (active.keys - names)) {
            scene.removeEntity(seen.getValue(previous))
            active.remove(previous)
            shades.remove(previous)
        }
        draws.firstOrNull { it.node == "Table" }?.let { shades.lie(((it.depth - TABLE_DEPTH) / 1.2f).coerceIn(0f, 1f)) }
        for (d in draws) {
            val id = seen.getOrPut(d.node) { asset.getFirstEntityByName(d.node) }
            if (id == 0) continue
            val handle = renderable.getInstance(id)
            if (handle == 0) continue
            val model = d.model?.m ?: matrix(p, d)
            transform.setTransform(transform.getInstance(id), model)
            val twin = shades.put(d.node, model)
            val prev = active[d.node]
            if (prev == null) {
                // The wall and the table are painted in a channel of their own, before
                // everything. Then the mask claims the depth over them: whatever of a sliding row is behind the mask
                // is never drawn, and the wall and the felt stay. The rest keeps the defaults (channel 2, priority 4).
                if (d.node == "Wall" || d.node == "Table") renderable.setChannel(handle, BACKGROUND)
                if (d.node.startsWith("Mask_")) {
                    renderable.setPriority(handle, 1)
                    renderable.getMaterialInstanceAt(handle, 0).setColorWrite(false)
                }
                // Lettering is never cut by the relief it is written on. Only what goes away with the cabinet can be covered.
                if (d.on != null) {
                    renderable.setPriority(handle, if (d.staged) 4 else 7)
                    renderable.getMaterialInstanceAt(handle, 0).setDepthCulling(d.staged)
                }
                scene.addEntity(id)
                // Under its twin's shadow the thing itself would be dark all over.
                renderable.setCastShadows(handle, d.lit && !twin)
                // Soft (variance) shadows also draw every receiver into the map: a plate that must not cast may not receive.
                renderable.setReceiveShadows(handle, !twin && d.on == null && !d.node.startsWith("Mask_") && (d.lit || !d.arrives))
            }
            if (prev != d) {
                val mat = renderable.getMaterialInstanceAt(handle, 0)
                d.image?.let { bitmap -> bind(d.node, "baseColorMap", bitmap, true) { mat.setParameter("baseColorMap", it, sampler) } }
                d.normal?.let { bitmap -> bind(d.node, "normalMap", bitmap, false) { mat.setParameter("normalMap", it, sampler) } }
                d.metal?.let { bitmap -> bind(d.node, "metallicRoughnessMap", bitmap, false) {
                    mat.setParameter("metallicRoughnessMap", it, sampler)
                } }
                if (d.node.startsWith("Spine_") || d.node.startsWith("Side_") || d.node.startsWith("Label_"))
                    mat.setParameter("baseColorFactor", d.light, d.light, d.light, 1f)
                dim(d, handle)
            }
            active[d.node] = d
        }
    }

    /** The painted objects take all their light from the room's lamps; their colour only evens out how dark the art is. */
    private fun dim(d: HomeDraw, handle: Int) {
        fun paint(part: Int, r: Float, g: Float = r, b: Float = r, alpha: Float = 1f) =
            renderable.getMaterialInstanceAt(handle, part)
                .setParameter("baseColorFactor", r * d.light, g * d.light, b * d.light, alpha)
        // These lie on the sloped felt of an opened game and face the lamp.
        if (d.node.startsWith("Stat_")) return paint(0, .8f)
        if (d.on != null) return renderable.getMaterialInstanceAt(handle, 0).setParameter("baseColorFactor", 1f, 1f, 1f, d.light)
        when (d.node) {
            "Note" -> paint(0, .5f)
            // Its light is how dark it is.
            "Veil" -> renderable.getMaterialInstanceAt(handle, 0).setParameter("baseColorFactor", .003f, .0015f, .0006f, d.light)
            "Drawer" -> { paint(0, 1.35f); paint(1, .30f, .13f, .065f) }
            "Meeple" -> paint(0, .9f)
            "Die" -> paint(0, 1.1f)
            "Age" -> { paint(0, 1.3f); paint(1, .17f, .062f, .029f); paint(2, .72f, .40f, .098f) }
            "Played", "Owner" -> { paint(0, 1.2f); paint(1, .45f, .23f, .063f) }
            "Open_Cover", "Open_Spine", "Open_Body" -> paint(0, 1f)
            // Each card has its own printed face and a narrow stock edge.
            "Cards" -> for (part in 0 until 6 step 2) { paint(part, 1.1f); paint(part + 1, .34f, .29f, .22f) }
            "Weight" -> { paint(0, 1.3f); paint(1, 1.3f) }
            "Hourglass" -> { paint(0, 1.3f); paint(1, 1.3f); paint(2, .74f, .80f, .75f, .19f) }
        }
    }

    private fun matrix(p: HomeProjection, d: HomeDraw): FloatArray {
        val b = d.rect
        val l = p.unproject(b.left, b.top, d.z)
        val r = p.unproject(b.right, b.bottom, d.z)
        val x = r.x - l.x
        val y = l.y - r.y
        val c = cos(d.angle)
        val s = sin(d.angle)
        return floatArrayOf(c * x, s * x, 0f, 0f, -s * y, c * y, 0f, 0f,
            0f, 0f, d.depth, 0f, (l.x + r.x) * .5f, (l.y + r.y) * .5f, d.z, 1f)
    }

    private fun bind(node: String, name: String, bitmap: Bitmap, srgb: Boolean, set: (Texture) -> Unit) {
        val key = node to name
        val current = bound[key]
        if (current?.first === bitmap) return
        val next = Texture.Builder().width(bitmap.width).height(bitmap.height).levels(1)
            .sampler(Texture.Sampler.SAMPLER_2D)
            .format(if (srgb) Texture.InternalFormat.SRGB8_A8 else Texture.InternalFormat.RGBA8).build(engine)
        TextureHelper.setBitmap(engine, next, 0, bitmap)
        set(next)
        bound[key] = bitmap to next
        current?.second?.let(engine::destroyTexture)
    }

    fun clear() {
        shades.clear()
        active.keys.forEach { scene.removeEntity(seen.getValue(it)) }
        bound.values.forEach { engine.destroyTexture(it.second) }
        active.clear()
        bound.clear()
    }

    private companion object {
        const val BACKGROUND = 1
    }
}

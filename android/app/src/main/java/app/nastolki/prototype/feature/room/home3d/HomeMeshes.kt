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
)

/**
 * A row sliding out sticks up over the cabinet unseen, behind the upper [mask]: the lamp above would throw its shadow
 * on the table from nowhere. The crown itself stands in front of the mask and keeps its shadow.
 */
internal fun castsHomeShadow(d: HomeDraw, mask: HomeDraw?) = d.lit &&
    (mask == null || d.z > mask.z || d.rect.top >= mask.rect.bottom || SLIDING.none(d.node::startsWith))

private val SLIDING = listOf("Spine_", "Cubby_", "Beam_")

/** Move and reuse a bounded pool; neither layer creation nor texture decoding runs in the render loop. */
internal class HomeMeshes(
    private val engine: Engine, private val scene: Scene, private val asset: FilamentAsset,
) {
    private val transform = engine.transformManager
    private val renderable = engine.renderableManager
    private val seen = mutableMapOf<String, Int>()
    private val active = mutableMapOf<String, HomeDraw>()
    private val bound = mutableMapOf<Pair<String, String>, Pair<Bitmap, Texture>>()
    private val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR,
        TextureSampler.WrapMode.CLAMP_TO_EDGE).apply { anisotropy = 4f }

    fun update(draws: List<HomeDraw>, p: HomeProjection) {
        val mask = draws.firstOrNull { it.node == "Mask_0" }
        val names = draws.mapTo(mutableSetOf(), HomeDraw::node)
        for (previous in (active.keys - names)) {
            scene.removeEntity(seen.getValue(previous))
            active.remove(previous)
        }
        for (d in draws) {
            val id = seen.getOrPut(d.node) { asset.getFirstEntityByName(d.node) }
            if (id == 0) continue
            val handle = renderable.getInstance(id)
            if (handle == 0) continue
            val model = matrix(p, d)
            transform.setTransform(transform.getInstance(id), model)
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
                scene.addEntity(id)
                renderable.setReceiveShadows(handle, !d.node.startsWith("Mask_"))
            }
            renderable.setCastShadows(handle, castsHomeShadow(d, mask))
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
        when (d.node) {
            "Meeple" -> paint(0, .9f)
            "Die" -> paint(0, 1.1f)
            "Age" -> { paint(0, 1.3f); paint(1, .17f, .062f, .029f); paint(2, .72f, .40f, .098f) }
            "Played", "Owner" -> { paint(0, 1.2f); paint(1, .45f, .23f, .063f) }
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
        active.keys.forEach { scene.removeEntity(seen.getValue(it)) }
        bound.values.forEach { engine.destroyTexture(it.second) }
        active.clear()
        bound.clear()
    }

    private companion object {
        const val BACKGROUND = 1
    }
}

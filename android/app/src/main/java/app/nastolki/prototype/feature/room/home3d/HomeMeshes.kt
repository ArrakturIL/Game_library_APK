package app.nastolki.prototype.feature.room.home3d

import android.graphics.Bitmap
import android.util.Log
import com.google.android.filament.Engine
import com.google.android.filament.MaterialInstance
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

/** Move and reuse a bounded pool; neither layer creation nor texture decoding runs in the render loop. */
internal class HomeMeshes(
    private val engine: Engine, private val scene: Scene, private val asset: FilamentAsset,
    private val feltShadow: MaterialInstance?,
) {
    private val transform = engine.transformManager
    private val contacts by lazy { listOf("Meeple", "Hourglass", "Weight", "Cards", "Age", "Played", "Owner", "Die")
        .associateWith { asset.getFirstEntityByName(it + "Contact") } }
    private val visibleContacts = mutableSetOf<Int>()
    private val renderable = engine.renderableManager
    private val seen = mutableMapOf<String, Int>()
    private val active = mutableMapOf<String, HomeDraw>()
    private val bound = mutableMapOf<Pair<String, String>, Pair<Bitmap, Texture>>()
    private val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR,
        TextureSampler.WrapMode.CLAMP_TO_EDGE).apply { anisotropy = 4f }

    fun update(draws: List<HomeDraw>, p: HomeProjection) {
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
                if (feltShadow != null) {
                    val slot = homeShadowSlot(d.node, renderable.getPrimitiveCount(handle))
                    if (slot != null) optionalFeltShadow({ Log.w(HOME_RENDERER_TAG, "Shadow bind failed: "+d.node, it) }) {
                        renderable.setMaterialInstanceAt(handle, slot, feltShadow)
                    }
                }
                // The wall and the table, with the shadows on its felt, are painted in a channel of their own, before
                // everything. Then the mask claims the depth over them: whatever of a sliding row is behind the mask
                // is never drawn, and the wall and the felt stay. The rest keeps the defaults (channel 2, priority 4).
                if (d.node == "Wall" || d.node == "Table") renderable.setChannel(handle, BACKGROUND)
                if (d.node.startsWith("Mask_")) {
                    renderable.setPriority(handle, 1)
                    renderable.getMaterialInstanceAt(handle, 0).setColorWrite(false)
                }
                scene.addEntity(id)
                renderable.setCastShadows(handle, d.lit)
                renderable.setReceiveShadows(handle, d.lit)
            }
            if (prev != d) {
                val mat = renderable.getMaterialInstanceAt(handle, 0)
                d.image?.let { bitmap -> bind(d.node, "baseColorMap", bitmap, true) { mat.setParameter("baseColorMap", it, sampler) } }
                d.normal?.let { bitmap -> bind(d.node, "normalMap", bitmap, false) { mat.setParameter("normalMap", it, sampler) } }
                d.metal?.let { bitmap -> bind(d.node, "metallicRoughnessMap", bitmap, false) {
                    mat.setParameter("metallicRoughnessMap", it, sampler)
                } }
                if (d.node.startsWith("Spine_") || d.node.startsWith("Side_") ||
                    d.node.startsWith("Label_") || d.node in DIMMABLE)
                    mat.setParameter("baseColorFactor", d.light, d.light, d.light, 1f)
                if (d.node == "Meeple") {
                    // The original maple texture already includes highlights.
                    // Avoid clipping its red grain under both sources of light.
                    paint(mat, .48f * d.light, .18f * d.light)
                }
                if (d.node == "Die") paint(mat, .78f * d.light, .25f * d.light)
                if (d.node == "Age") {
                    paint(mat, .55f * d.light, .28f * d.light)
                    val side = renderable.getMaterialInstanceAt(handle, 1)
                    side.setParameter("baseColorFactor", .17f * d.light, .062f * d.light, .029f * d.light, 1f)
                    val rim = renderable.getMaterialInstanceAt(handle, 2)
                    rim.setParameter("baseColorFactor", .72f * d.light, .40f * d.light, .098f * d.light, 1f)
                }
                if (d.node == "Played" || d.node == "Owner") {
                    paint(mat, .55f * d.light, .29f * d.light)
                    val rim = renderable.getMaterialInstanceAt(handle, 1)
                    rim.setParameter("baseColorFactor", .45f * d.light, .23f * d.light, .063f * d.light, 1f)
                }
                if (d.node == "Cards") {
                    // Each card has its own printed face and a narrow stock edge.
                    for (part in 0 until 6 step 2) {
                        paint(renderable.getMaterialInstanceAt(handle, part), .53f * d.light, .27f * d.light)
                        renderable.getMaterialInstanceAt(handle, part + 1)
                            .setParameter("baseColorFactor", .34f * d.light, .29f * d.light, .22f * d.light, 1f)
                    }
                }
                if (d.node == "Weight") {
                    val rim = renderable.getMaterialInstanceAt(handle, 1)
                    paint(mat, d.light, .53f * d.light)
                    paint(rim, d.light, .53f * d.light)
                }
                if (d.node == "Hourglass") {
                    // The painted RGB already includes highlight; full-strength
                    // live light washed out brass and sand in the neutral APK frame.
                    val sand = renderable.getMaterialInstanceAt(handle, 1)
                    val glass = renderable.getMaterialInstanceAt(handle, 2)
                    paint(mat, .70f * d.light, .30f * d.light)
                    paint(sand, .62f * d.light, .29f * d.light)
                    glass.setParameter("baseColorFactor", .74f * d.light, .80f * d.light, .75f * d.light, .19f)
                }
            }
            active[d.node] = d
        }
        updateContacts(p, active["Table"])
    }

    private fun updateContacts(p: HomeProjection, table: HomeDraw?) {
        for ((name, id) in contacts) {
            if (id == 0) continue
            val matrix = table?.let { felt -> active[name]?.let { homeContactMatrix(p, felt, it) } }
            if (matrix == null) {
                if (visibleContacts.remove(id)) scene.removeEntity(id)
                continue
            }
            transform.setTransform(transform.getInstance(id), matrix)
            if (id !in visibleContacts) {
                val handle = renderable.getInstance(id)
                if (handle == 0) continue
                renderable.setChannel(handle, BACKGROUND)
                renderable.setCastShadows(handle, false)
                renderable.setReceiveShadows(handle, false)
                scene.addEntity(id)
                visibleContacts.add(id)
            }
        }
    }

    private fun paint(material: MaterialInstance, light: Float, emission: Float) {
        material.setParameter("baseColorFactor", light, light, light, 1f)
        material.setParameter("emissiveFactor", emission, emission, emission)
    }

    private fun matrix(p: HomeProjection, d: HomeDraw): FloatArray {
        val b = d.rect
        val l = p.unproject(b.left, b.top, d.z)
        val r = p.unproject(b.right, b.bottom, d.z)
        val x = r.x - l.x
        val y = l.y - r.y
        val c = cos(d.angle)
        val s = sin(d.angle)
        val side = homeSideReveal(d.node, x, y)
        return floatArrayOf(c * x, s * x, 0f, 0f, -s * y, c * y, 0f, 0f,
            -side.first, -side.second, d.depth, 0f, (l.x + r.x) * .5f, (l.y + r.y) * .5f, d.z, 1f)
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
        visibleContacts.forEach { scene.removeEntity(it) }
        visibleContacts.clear()
        active.keys.forEach { scene.removeEntity(seen.getValue(it)) }
        bound.values.forEach { engine.destroyTexture(it.second) }
        active.clear()
        bound.clear()
    }

    private companion object {
        const val BACKGROUND = 1
        val DIMMABLE = setOf("Meeple", "Hourglass", "Weight", "Age", "Cards", "Played", "Owner", "Die")
    }
}

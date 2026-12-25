package app.nastolki.prototype.feature.room.case3d

import android.graphics.Bitmap
import android.opengl.Matrix
import com.google.android.filament.Engine
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.android.TextureHelper
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.abs
import kotlin.math.cos

/** A place on the screen, in fractions of the view. */
internal data class CaseSpot(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * The things of the open case that answer to the screen: tools that tip under a finger, the name plate and the
 * words on the felt of the lid, the round button on the table. They stand where the layout has their places.
 */
internal class CaseThings(private val engine: Engine, private val asset: FilamentAsset, private val lid: CaseHinge) {
    private val tm = engine.transformManager
    private val items = CaseItem.entries.associateWith { Press(CaseHinge(engine, asset.getFirstEntityByName("Item_${it.node}"))) }
    private val spots = mutableMapOf<CasePart, CaseSpot>()
    private val pictures = mutableMapOf<CasePart, Texture>()
    private val fixed = mutableMapOf<CasePart, FloatArray>()

    init {
        CasePart.entries.forEach { hide(it) }
        for (part in listOf(CasePart.WORDS, CasePart.BACK_WORDS)) {
            val rm = engine.renderableManager
            val instance = rm.getInstance(entity(part))
            rm.setCastShadows(instance, false)
            rm.setReceiveShadows(instance, false)
            // Words lie on the felt: a pile a hair higher must not eat them.
            rm.getMaterialInstanceAt(instance, 0).setDepthCulling(false)
            rm.setPriority(instance, 7)
        }
    }

    private fun entity(part: CasePart) = asset.getFirstEntityByName(part.node)

    fun press(item: CaseItem, down: Boolean) { items.getValue(item).aim = if (down) 1f else 0f }

    /** True when the place is new. */
    fun put(part: CasePart, spot: CaseSpot?): Boolean {
        if (spots[part] == spot) return false
        if (spot == null) { spots.remove(part); hide(part) } else spots[part] = spot
        fixed.clear()
        return true
    }

    fun print(part: CasePart, picture: Bitmap) {
        val next = Texture.Builder().width(picture.width).height(picture.height).levels(1)
            .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.SRGB8_A8).build(engine)
        TextureHelper.setBitmap(engine, next, 0, picture)
        val rm = engine.renderableManager
        rm.getMaterialInstanceAt(rm.getInstance(entity(part)), 0).setParameter("baseColorMap", next, TextureSampler(
            TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE))
        pictures.put(part, next)?.let(engine::destroyTexture)
    }

    /** The view or the place of the case has changed: everything is measured again. */
    fun remeasure() = fixed.clear()

    /** Moves the springs on; true while something still moves. */
    fun step(seconds: Float): Boolean = items.values.fold(false) { moving, item -> item.step(seconds) || moving }

    /** Seats the parts for the lid as it is now. [last] is the pose of the camera when it has stopped. */
    fun seat(last: CaseTimeline.Pose, aspect: Float) {
        for ((part, spot) in spots) {
            if (part.printed && part !in pictures) continue
            val place = fixed.getOrPut(part) { measure(part, spot, last, aspect) }
            val world = if (part.onLid) FloatArray(16).also { Matrix.multiplyMM(it, 0, lid.world(), 0, place, 0) } else place
            tm.setTransform(tm.getInstance(entity(part)), world)
        }
    }

    /** One unit of the model becomes the width of its place; on the lid in the lid's own directions. */
    private fun measure(part: CasePart, spot: CaseSpot, last: CaseTimeline.Pose, aspect: Float): FloatArray {
        val ray = CaseTimeline.ray(spot.left + spot.width / 2, spot.top + spot.height / 2, last, aspect)
        val scale = spot.width * 2f * HALF * aspect
        val long = if (part.printed) spot.height / (spot.width * aspect) / cos(CaseTimeline.LEAN) else 1f
        if (!part.onLid) {
            val depth = (CaseTimeline.TABLE_TOP + part.height - last.eye.y) / ray.y
            val at = last.eye + ray * depth
            val s = scale * depth
            return floatArrayOf(0f, 0f, s, 0f, 0f, s, 0f, 0f, -s * long, 0f, 0f, 0f, at.x, at.y, at.z, 1f)
        }
        val inside = FloatArray(16).also { Matrix.invertM(it, 0, lid.world(CaseTimeline.LID_OPEN), 0) }
        val eye = FloatArray(4).also { Matrix.multiplyMV(it, 0, inside, 0, floatArrayOf(last.eye.x, last.eye.y, last.eye.z, 1f), 0) }
        val way = FloatArray(4).also { Matrix.multiplyMV(it, 0, inside, 0, floatArrayOf(ray.x, ray.y, ray.z, 0f), 0) }
        val depth = (part.height - eye[1]) / way[1]
        // The plate is let into the felt between the boards of the lid, it never reaches over them.
        val s = if (part.printed) scale * depth else minOf(scale * depth, IN_LID)
        // The lid leans on its back: up from its felt is down in its own space, away from the viewer is towards its front.
        return floatArrayOf(s, 0f, 0f, 0f, 0f, -s, 0f, 0f, 0f, 0f, -s * long, 0f,
            eye[0] + way[0] * depth, part.height, eye[2] + way[2] * depth, 1f)
    }

    private fun hide(part: CasePart) {
        tm.setTransform(tm.getInstance(entity(part)), FloatArray(16).also { it[13] = -9f; it[15] = 1f })
    }

    fun destroy() = pictures.values.forEach(engine::destroyTexture)

    /** A tool under a finger: its far edge lifts, as when a thing is picked out of its nest. */
    private class Press(val node: CaseHinge) {
        var aim = 0f
        private var at = 0f
        private var speed = 0f

        fun step(seconds: Float): Boolean {
            if (at == aim && speed == 0f) return false
            var left = seconds.coerceIn(0f, .1f)
            while (left > 0f) {
                val dt = minOf(left, .004f)
                speed += ((aim - at) * 700f - speed * 30f) * dt
                at += speed * dt
                left -= dt
            }
            if (abs(aim - at) < .002f && abs(speed) < .02f) { at = aim; speed = 0f }
            node.turn(at * TIP, lift = at * LIFT)
            return true
        }
    }

    private companion object {
        val HALF = kotlin.math.tan(Math.toRadians(CaseTimeline.FOV / 2)).toFloat()
        const val IN_LID = .365f
        const val TIP = .085f
        const val LIFT = .005f
    }
}

/** The tools and where they lie in the case: pixels of its painting with their caption, and the height of their top. */
internal enum class CaseItem(val node: String, val left: Float, val top: Float, val right: Float, val bottom: Float, val height: Float) {
    FIRST("first", 88f, 107f, 436f, 503f, .06f), SCORE("score", 488f, 74f, 810f, 585f, .05f),
    JOURNAL("journal", 84f, 524f, 411f, 971f, .06f), DICE("dice", 503f, 613f, 789f, 756f, .07f),
    GLASS("glass", 476f, 778f, 828f, 973f, .08f);

    private val corners get() = listOf(left to top, right to top, right to bottom, left to bottom)

    /** The part of the screen it takes when the camera has stopped, a little of the felt included; or a part of it, by its [corners]. */
    fun onScreen(aspect: Float, frame: CaseTimeline.Frame, corners: List<Pair<Float, Float>> = this.corners): CaseSpot {
        val pose = CaseTimeline.pose(CaseTimeline.END, aspect, frame)
        val points = corners.map { (x, y) -> CaseTimeline.onScreen(CaseTimeline.inCase(x, y, height), pose, aspect) }
        val x = points.minOf { it.first }
        val y = points.minOf { it.second }
        return CaseSpot(x, y, points.maxOf { it.first } - x, points.maxOf { it.second } - y)
    }
}

/** What the layout puts in place itself. [height]: over the table, or in the lid down from its rim to the felt. */
internal enum class CasePart(val node: String, val onLid: Boolean, val printed: Boolean, val height: Float) {
    PLATE("Plate", true, false, .031f), WORDS("Words", true, true, .028f),
    BACK("Back", false, false, 0f), BACK_WORDS("BackWords", false, true, .002f),
}

/** A part of the model that turns around its own X axis from the place it has in the file. */
internal class CaseHinge(engine: Engine, val entity: Int) {
    private val tm = engine.transformManager
    private val base = FloatArray(16).also { if (entity != 0) tm.getTransform(tm.getInstance(entity), it) }
    private val parent = FloatArray(16).also { m ->
        Matrix.setIdentityM(m, 0)
        val up = if (entity != 0) tm.getParent(tm.getInstance(entity)) else 0
        if (up != 0) tm.getWorldTransform(tm.getInstance(up), m)
    }
    private var angle = 0f

    private fun turned(angle: Float, lift: Float): FloatArray {
        val out = base.copyOf()
        val c = cos(angle); val s = kotlin.math.sin(angle)
        // base * Rx(angle), column-major.
        for (r in 0 until 4) {
            out[4 + r] = base[4 + r] * c + base[8 + r] * s
            out[8 + r] = -base[4 + r] * s + base[8 + r] * c
            out[12 + r] = base[12 + r] + base[4 + r] * lift
        }
        return out
    }

    fun turn(angle: Float, lift: Float = 0f) {
        if (entity == 0) return
        this.angle = angle
        tm.setTransform(tm.getInstance(entity), turned(angle, lift))
    }

    /** Where the part is in the room, as it stands or turned by [open]; the lid opens by a negative angle. */
    fun world(open: Float? = null): FloatArray =
        FloatArray(16).also { Matrix.multiplyMM(it, 0, parent, 0, turned(open?.let { a -> -a } ?: angle, 0f), 0) }

    /** Stretches along the X axis, from the place in the file. */
    fun stretch(k: Float) {
        if (entity == 0) return
        val out = base.copyOf()
        for (r in 0 until 3) out[r] = base[r] * k
        tm.setTransform(tm.getInstance(entity), out)
    }
}

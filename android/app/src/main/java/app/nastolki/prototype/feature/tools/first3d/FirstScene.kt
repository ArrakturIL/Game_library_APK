package app.nastolki.prototype.feature.tools.first3d

import android.content.Context
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import app.nastolki.prototype.feature.room.home3d.HomeTilt
import app.nastolki.prototype.ui.ROOM_FRAME_NANOS
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Colors
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The felt of "Кто ходит первым?" with real wooden meeples under one camera and one lamp
 * (assets/scene/first_room.glb, android/tools/build-first-scene.py). The screen says where the fingers are and how
 * everything moves; this only draws it, and only when something has changed.
 */
internal class FirstScene(context: Context, private val density: Float) : Choreographer.FrameCallback {
    private val engine = Engine.create()
    private val renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val view = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera = engine.createCamera(cameraEntity)
    private val warmChain = engine.createSwapChain(WARM_W, WARM_H, 0L)
    private val assetLoader = AssetLoader(engine, UbershaderProvider(engine), EntityManager.get())
    private val resourceLoader = ResourceLoader(engine)
    private val asset: FilamentAsset
    private val light: FirstLight
    private val grading: ColorGrading
    private var ui: UiHelper? = null
    private var chain: SwapChain? = null
    private val poses = arrayOfNulls<MeeplePose>(SEATS)
    private val taken = BooleanArray(SEATS)
    private var running = false
    private var loading = true
    private var warm = 0
    private var due = 0
    private var drawnAt = 0L
    private var gone = false
    private var firstShown = false

    /** Null until the view has a size. */
    var lens: FirstLens? = null
        private set
    /** Called with the first frame the player can see. */
    var onShown: (() -> Unit)? = null
    var token: TokenPose? = null
        set(value) { if (field != value) { field = value; request() } }
    /** The pixel of the felt the lamp hangs over. */
    var spot: Pair<Float, Float>? = null
        set(value) { if (field != value) { field = value; request() } }
    /** 0: the room's even light; 1: only the lamp over [spot]. */
    var dusk = 0f
        set(value) { if (field != value) { field = value; request() } }
    var tilt = HomeTilt()
        set(value) { if (value.significantFrom(field)) { field = value; request() } }

    init {
        view.scene = scene
        view.camera = camera
        view.antiAliasing = View.AntiAliasing.FXAA
        FirstLight.prepare(engine, view)
        grading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(engine)
        view.colorGrading = grading
        renderer.clearOptions = renderer.clearOptions.apply { clearColor = doubleArrayOf(.01, .03, .02, 1.0); clear = true }
        camera.setExposure(1f)
        asset = load(context)
        val rm = engine.renderableManager
        asset.renderableEntities.forEach { e ->
            val at = rm.getInstance(e)
            val name = asset.getName(e).orEmpty()
            val ring = name.startsWith("Ring")
            // With VSM whatever receives a shadow also throws one: the felt may, it lies below everything.
            rm.setCastShadows(at, !ring && name != "Felt")
            rm.setReceiveShadows(at, !ring)
            if (ring) rm.setPriority(at, 6)
        }
        light = FirstLight(engine, scene)
        look(FirstLens(WARM_W.toFloat(), WARM_H.toFloat(), WARM_H / 915f), Viewport(0, 0, WARM_W, WARM_H))
        request()
    }

    /** A place for one more meeple, or null when all ten are on the felt. */
    fun take(): Int? = taken.indexOfFirst { !it }.takeIf { it >= 0 }?.also { taken[it] = true }

    fun put(seat: Int, pose: MeeplePose?) {
        if (pose == null) taken[seat] = false
        if (poses[seat] == pose) return
        poses[seat] = pose
        request()
    }

    fun request(frames: Int = 2) {
        due = maxOf(due, frames)
        if (!running && !gone) { running = true; Choreographer.getInstance().postFrameCallback(this) }
    }

    fun attach(to: TextureView) {
        detach()
        firstShown = false
        ui = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).also { helper ->
            helper.renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    chain?.let(engine::destroySwapChain)
                    chain = engine.createSwapChain(surface)
                    request()
                }
                override fun onDetachedFromSurface() {
                    chain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
                    chain = null
                }
                override fun onResized(width: Int, height: Int) {
                    look(FirstLens(width.toFloat(), height.toFloat(), density), Viewport(0, 0, width, height))
                    request()
                }
            }
            helper.attachTo(to)
        }
    }

    fun detach() {
        ui?.detach(); ui = null
        chain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
        chain = null
    }

    private fun look(at: FirstLens, port: Viewport) {
        lens = at
        view.viewport = port
        camera.setProjection(FirstLens.FOV.toDouble(), at.width.toDouble() / at.height, 1.0, 90.0, Camera.Fov.VERTICAL)
        camera.lookAt(at.eye.x.toDouble(), at.eye.y.toDouble(), at.eye.z.toDouble(), .0, .0, .0, .0, 1.0, .0)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        if (loading) {
            resourceLoader.asyncUpdateLoad()
            if (resourceLoader.asyncGetLoadProgress() < 1f) return
            asset.releaseSourceData(); loading = false
        }
        if (frameTimeNanos - drawnAt < ROOM_FRAME_NANOS) return
        val warming = warm < WARM_FRAMES
        val into = if (warming) warmChain else chain?.takeIf { ui?.isReadyToRender == true }
        val at = lens
        // Nobody sees it: wait for the view, which asks for frames itself.
        if (into == null || at == null) { stop(); return }
        val swinging = light.set(spot?.let { at.felt(it.first, it.second) }, if (warming) .5f else dusk, tilt, frameTimeNanos)
        seat(at, warming)
        drawnAt = frameTimeNanos
        if (!renderer.beginFrame(into, frameTimeNanos)) return
        renderer.render(view)
        renderer.endFrame()
        if (warming) { warm++; return }
        if (!firstShown) { firstShown = true; Log.i("FirstScene", "shown"); onShown?.invoke() }
        due--
        if (due <= 0 && !swinging) stop()
    }

    private fun stop() { running = false; due = 0; Choreographer.getInstance().removeFrameCallback(this) }

    private fun seat(at: FirstLens, warming: Boolean) {
        for (i in 0 until SEATS) {
            val pose = poses[i]
            if (pose == null) {
                // One of each is drawn while warming up, so that their shaders are ready for the first finger.
                move("Meeple_$i", if (warming && i == 0) lying(at.felt(at.width / 2, at.height / 2), 1f) else AWAY)
                move("Ring_$i", if (warming && i == 0) lying(at.felt(at.width / 2, at.height / 2), 1f) else AWAY)
                continue
            }
            val felt = at.felt(pose.x, pose.y)
            move("Meeple_$i", pose.matrix(felt))
            move("Ring_$i", lying(felt, pose.pulse))
            val c = linear(pose.color)
            paint("Meeple_$i", c[0] * pose.dim, c[1] * pose.dim, c[2] * pose.dim, 1f)
            // Light on dark felt: a shade brighter than the wood of the same colour.
            paint("Ring_$i", glow(c[0]), glow(c[1]), glow(c[2]), pose.ring)
        }
        move("Token", token?.let { it.matrix(at.felt(it.x, it.y)) } ?: if (warming) lying(at.felt(at.width / 2, at.height / 2), 1f) else AWAY)
    }

    private fun move(node: String, to: FloatArray) {
        val tm = engine.transformManager
        val entity = asset.getFirstEntityByName(node)
        if (entity != 0) tm.setTransform(tm.getInstance(entity), to)
    }

    private fun paint(node: String, r: Float, g: Float, b: Float, a: Float) {
        val rm = engine.renderableManager
        val at = rm.getInstance(asset.getFirstEntityByName(node))
        if (at != 0) rm.getMaterialInstanceAt(at, 0).setParameter("baseColorFactor", Colors.RgbaType.LINEAR, r, g, b, a)
    }

    fun destroy() {
        if (gone) return
        gone = true
        stop()
        detach()
        engine.destroySwapChain(warmChain)
        light.destroy()
        assetLoader.destroyAsset(asset)
        resourceLoader.destroy()
        assetLoader.destroy()
        engine.destroyColorGrading(grading)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }

    private fun load(context: Context): FilamentAsset {
        val bytes = context.assets.open("scene/first_room.glb").use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        val loaded = checkNotNull(assetLoader.createAsset(buffer)) { "first_room.glb did not load" }
        resourceLoader.asyncBeginLoad(loaded)
        scene.addEntities(loaded.entities)
        return loaded
    }

    companion object {
        const val SEATS = 10
        private const val WARM_W = 90
        private const val WARM_H = 200
        private const val WARM_FRAMES = 4
        /** Far below the felt, out of every light and view. */
        private val AWAY = FloatArray(16).also { it[0] = .001f; it[5] = .001f; it[10] = .001f; it[13] = -60f; it[15] = 1f }

        private fun linear(argb: Int): FloatArray = FloatArray(3) { i ->
            Colors.toLinear(Colors.RgbType.SRGB, ((argb shr (16 - 8 * i)) and 0xFF) / 255f, 0f, 0f)[0]
        }

        private fun glow(c: Float) = (c * 1.5f + .02f).coerceAtMost(1f)

        init { Filament.init(); Gltfio.init() }
    }
}

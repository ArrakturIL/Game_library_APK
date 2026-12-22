package app.nastolki.prototype.feature.room.case3d

import android.content.Context
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import android.graphics.Bitmap
import app.nastolki.prototype.feature.room.home3d.HomeTilt
import app.nastolki.prototype.ui.ROOM_FRAME_NANOS
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.ToneMapper
import com.google.android.filament.android.TextureHelper
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.Renderer
import com.google.android.filament.SwapChain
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
 * The 3D room behind the toolbox move: wall B, a table under a lamp, the case. Built from assets/scene/case_room.glb
 * (android/tools/build-case-scene.py). The shelves picture itself is not drawn here: Compose draws it on top,
 * pixel-exact, while it is still in view.
 */
internal class CaseScene(context: Context) : Choreographer.FrameCallback {
    private val engine = Engine.create()
    private val renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val view = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera = engine.createCamera(cameraEntity)
    private var ui: UiHelper? = null
    private var swapChain: SwapChain? = null
    /** Off-screen target for the warm-up: nothing in the view tree until the move itself. */
    private val warmChain = engine.createSwapChain(WARM_W, WARM_H, 0L)
    private val assetLoader = AssetLoader(engine, UbershaderProvider(engine), EntityManager.get())
    private val resourceLoader = ResourceLoader(engine)
    private val asset: FilamentAsset
    private val light: CaseLight
    private val colorGrading: ColorGrading
    private val lid: CaseHinge
    private val wallA: CaseHinge
    private var shelvesTexture: Texture? = null
    private val latch: CaseHinge
    private val things: CaseThings
    private var aspect = 412f / 915f
    private var running = false
    private var loading = true
    private var warmFrames = 0
    private val born = System.nanoTime()
    private var full = Viewport(0, 0, 1, 1)
    private var shownOnce = false

    /** Seconds on the [CaseTimeline]; set by Compose every frame. */
    var time = 0f
        set(value) { if (field != value) { field = value; request() } }
    /** True on the way back to the shelves: the lid closes without its landing bounce. */
    var closing = false
    var frame = CaseTimeline.Frame()
        set(value) { if (field != value) { field = value; things.remeasure(); request() } }
    /** How the phone leans over the open case. */
    var tilt = HomeTilt()
        set(value) { if (value.significantFrom(field)) { field = value; request() } }
    /** Frames still to draw; an open case nobody touches costs nothing. */
    private var due = 0
    private var gone = false
    private var drawnAt = 0L

    /**
     * True once textures are uploaded and every material has been drawn at least once, off screen and tiny
     * (shaders compile the same; the emulator's software GPU does not drown in pixels). Loading and the first
     * shader compiles take from a fraction of a second (phone) to seconds (emulator) and block the main thread,
     * so they happen ahead of time and the move starts only after this.
     */
    var ready = false
        private set
    var onReady: (() -> Unit)? = null

    /** Frames drawn into the attached view so far (film mode waits on it). */
    @Volatile var rendered = 0L
        private set

    /** Called once the attached view has shown its first frame. */
    var onShown: (() -> Unit)? = null

    /** False while nobody sees the scene; an active one draws when something in it changes. */
    var active = false
        set(value) { if (field != value) { field = value; if (value) request() } }

    init {
        view.scene = scene
        view.camera = camera
        // Soft, even shadows (owner, 12.12: the DPCF map drew a saw-toothed dark rim round the case).
        CaseLight.prepare(engine, view)
        view.antiAliasing = View.AntiAliasing.FXAA
        // Linear: the shelves picture on wall A (unlit) comes out with exactly the colours of the screen it replaces.
        colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(engine)
        view.colorGrading = colorGrading
        renderer.clearOptions = renderer.clearOptions.apply { clearColor = doubleArrayOf(.04, .024, .016, 1.0); clear = true }
        camera.setExposure(1f)
        asset = loadAsset(context)
        wallA = hinge("WallA")
        val rm = engine.renderableManager
        // With VSM whatever receives a shadow is drawn into the shadow map too: the bulb, left behind by the swaying
        // light, hid half of the table from it (owner, 22.12: a dark band "from nothing").
        val lampParts = setOf("Bulb", "Shade", "Cord")
        val glass = lampParts + "Item_glass.glass"
        asset.renderableEntities.forEach { e ->
            rm.getInstance(e).takeIf { it != 0 }?.let { rm.setCastShadows(it, asset.getName(e) !in glass); rm.setReceiveShadows(it, asset.getName(e) !in lampParts) }
        }
        lid = hinge("LidHinge")
        latch = hinge("LatchPivot")
        things = CaseThings(engine, asset, lid)
        light = CaseLight(engine, scene)
        view.viewport = Viewport(0, 0, WARM_W, WARM_H)
        camera.setProjection(CaseTimeline.FOV, WARM_W.toDouble() / WARM_H, .02, 40.0, Camera.Fov.VERTICAL)
    }

    private fun hinge(name: String) = CaseHinge(engine, asset.getFirstEntityByName(name))

    /** Something has changed: a couple of frames, so that both buffers of the view show it. */
    fun request(frames: Int = 2) { due = maxOf(due, frames); start() }

    fun press(item: CaseItem, down: Boolean) { things.press(item, down); request() }
    fun put(part: CasePart, spot: CaseSpot?) { if (!gone && things.put(part, spot)) request() }
    fun print(part: CasePart, picture: Bitmap) { if (!gone) { things.print(part, picture); request() } }

    /** Shows the scene in [textureView] (the move); [detach] when the view goes away. */
    fun attach(textureView: TextureView) {
        detach()
        shownOnce = false
        ui = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).also { helper ->
            helper.renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    swapChain?.let(engine::destroySwapChain)
                    swapChain = engine.createSwapChain(surface)
                    request()
                }
                override fun onDetachedFromSurface() {
                    swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
                    swapChain = null
                }
                override fun onResized(width: Int, height: Int) {
                    aspect = width.toFloat() / height
                    full = Viewport(0, 0, width, height)
                    // The model's wall A fits a 390×844 screen; stretch it to this one so the picture fills the view.
                    wallA.stretch(aspect / MODEL_ASPECT)
                    things.remeasure()
                    if (ready) useFull()
                    request()
                }
            }
            helper.attachTo(textureView)
        }
    }

    fun detach() {
        ui?.detach(); ui = null
        swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
        swapChain = null
    }

    private fun useFull() {
        view.viewport = full
        camera.setProjection(CaseTimeline.FOV, aspect.toDouble(), .02, 40.0, Camera.Fov.VERTICAL)
    }

    fun start() { if (!running) { running = true; Choreographer.getInstance().postFrameCallback(this) } }

    fun stop() { running = false; Choreographer.getInstance().removeFrameCallback(this) }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        if (loading) {
            resourceLoader.asyncUpdateLoad()
            if (resourceLoader.asyncGetLoadProgress() < 1f) return
            asset.releaseSourceData(); loading = false
        }
        if (ready && !active) { stop(); return }
        // Even 60 frames a second, as in the main room.
        if (ready && !CaseFilm.on && frameTimeNanos - drawnAt < ROOM_FRAME_NANOS) return
        val t = if (ready) time else WARM_POSES[warmFrames % WARM_POSES.size]
        val moving = things.step((frameTimeNanos - drawnAt) / 1e9f) or light.swing(tilt, frameTimeNanos)
        drawnAt = frameTimeNanos
        if (ready && !moving && !CaseFilm.on && due <= 0) { stop(); return }
        val pose = CaseTimeline.pose(t, aspect, frame, tilt.x, tilt.y)
        val c = pose.eye + pose.forward
        camera.lookAt(pose.eye.x.toDouble(), pose.eye.y.toDouble(), pose.eye.z.toDouble(),
            c.x.toDouble(), c.y.toDouble(), c.z.toDouble(), pose.up.x.toDouble(), pose.up.y.toDouble(), pose.up.z.toDouble())
        lid.turn(-CaseTimeline.lid(t, closing))
        latch.turn(CaseTimeline.latch(t))
        things.seat(CaseTimeline.pose(CaseTimeline.END, aspect, frame), aspect)
        val chain = if (ready) swapChain?.takeIf { ui?.isReadyToRender == true } ?: return else warmChain
        if (!renderer.beginFrame(chain, frameTimeNanos)) return
        renderer.render(view); renderer.endFrame()
        if (!ready) {
            if (++warmFrames < WARM_POSES.size * 2) return
            ready = true
            useFull()
            Log.i("CaseScene", "ready in ${(System.nanoTime() - born) / 1_000_000} ms")
            onReady?.invoke()
            return
        }
        if (CaseFilm.on) engine.flushAndWait()
        rendered++
        due--
        if (!shownOnce) { shownOnce = true; onShown?.invoke() }
    }

    /** Puts the screen being left (the shelves) on wall A; null leaves the wall plain. */
    fun setShelves(picture: Bitmap?) {
        val entity = wallA.entity
        if (picture == null || entity == 0) return
        val bitmap = if (picture.config == Bitmap.Config.ARGB_8888) picture else picture.copy(Bitmap.Config.ARGB_8888, false)
        val old = shelvesTexture
        val texture = Texture.Builder().width(bitmap.width).height(bitmap.height).levels(1)
            .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.SRGB8_A8).build(engine)
        TextureHelper.setBitmap(engine, texture, 0, bitmap)
        val rm = engine.renderableManager
        rm.getMaterialInstanceAt(rm.getInstance(entity), 0)
            .setParameter("baseColorMap", texture, TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE))
        shelvesTexture = texture
        request()
        old?.let(engine::destroyTexture)
    }

    fun destroy() {
        gone = true
        stop()
        detach()
        engine.destroySwapChain(warmChain)
        light.destroy()
        assetLoader.destroyAsset(asset)
        resourceLoader.destroy()
        assetLoader.destroy()
        shelvesTexture?.let(engine::destroyTexture)
        things.destroy()
        engine.destroyColorGrading(colorGrading)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }

    private fun loadAsset(context: Context): FilamentAsset {
        val bytes = context.assets.open("scene/case_room.glb").use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        val loaded = checkNotNull(assetLoader.createAsset(buffer)) { "case_room.glb did not load" }
        // Textures decode in the background; doFrame finishes the upload a piece at a time.
        resourceLoader.asyncBeginLoad(loaded)
        scene.addEntities(loaded.entities)
        return loaded
    }

    companion object {
        /** Camera times drawn while warming up, so the lid inside, the lamp and the wall all get their shaders. */
        private const val MODEL_ASPECT = 390f / 844f
        private const val WARM_W = 90
        private const val WARM_H = 200
        private val WARM_POSES = floatArrayOf(0f, 1.2f, 2.2f, CaseTimeline.END)
        init { Filament.init(); Gltfio.init() }
    }
}

package app.nastolki.prototype.feature.room.case3d

import android.content.Context
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import android.graphics.Bitmap
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.ToneMapper
import com.google.android.filament.android.TextureHelper
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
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
    private var target: TextureView? = null
    private var swapChain: SwapChain? = null
    /** Off-screen target for the warm-up: nothing in the view tree until the move itself. */
    private val warmChain = engine.createSwapChain(WARM_W, WARM_H, 0L)
    private val assetLoader = AssetLoader(engine, UbershaderProvider(engine), EntityManager.get())
    private val resourceLoader = ResourceLoader(engine)
    private val asset: FilamentAsset
    private val lights = IntArray(2) { EntityManager.get().create() }
    private val indirect: IndirectLight
    private val colorGrading: ColorGrading
    private val lid: Node
    private val wallA: Node
    private var shelvesTexture: Texture? = null
    private val latch: Node
    private var aspect = 412f / 915f
    private var running = false
    private var loading = true
    private var warmFrames = 0
    private val born = System.nanoTime()
    private var full = Viewport(0, 0, 1, 1)
    private var shownOnce = false

    /** Seconds on the [CaseTimeline]; set by Compose every frame. */
    @Volatile var time = 0f
    /** True on the way back to the shelves: the lid closes without its landing bounce. */
    @Volatile var closing = false
    @Volatile var frame = CaseTimeline.Frame()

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

    /** Renders every frame while true; once [ready], an inactive scene stops asking for frames. */
    var active = false
        set(value) { field = value; if (value) start() }

    init {
        view.scene = scene
        view.camera = camera
        // Soft, even shadows (owner, 12.12: the DPCF map drew a saw-toothed dark rim round the case). VSM with a wide
        // blur and MSAA filters the shadow edge instead of stepping it.
        view.setShadowType(View.ShadowType.VSM)
        view.vsmShadowOptions = View.VsmShadowOptions().apply { msaaSamples = 4; lightBleedReduction = .25f }
        view.antiAliasing = View.AntiAliasing.FXAA
        // Linear: the shelves picture on wall A (unlit) comes out with exactly the colours of the screen it replaces.
        colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(engine)
        view.colorGrading = colorGrading
        renderer.clearOptions = renderer.clearOptions.apply { clearColor = doubleArrayOf(.04, .024, .016, 1.0); clear = true }
        camera.setExposure(1f)
        asset = loadAsset(context)
        wallA = Node(asset.getFirstEntityByName("WallA"))
        val rm = engine.renderableManager
        asset.renderableEntities.forEach { e -> rm.getInstance(e).takeIf { it != 0 }?.let { rm.setCastShadows(it, true); rm.setReceiveShadows(it, true) } }
        lid = Node(asset.getFirstEntityByName("LidHinge"))
        latch = Node(asset.getFirstEntityByName("LatchPivot"))
        LightManager.Builder(LightManager.Type.SPOT)
            .color(1f, .79f, .54f).intensityCandela(11f)
            .position(CaseTimeline.TABLE_X - .05f, 2.55f, .08f).direction(.05f, -1.77f, -.08f)
            .spotLightCone(.25f, .95f).falloff(6f).castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply { mapSize = 2048; blurWidth = 24f })
            .build(engine, lights[0])
        LightManager.Builder(LightManager.Type.POINT)
            .color(1f, .6f, .31f).intensityCandela(.8f).position(.6f, 2.2f, -1.2f).falloff(5f)
            .build(engine, lights[1])
        lights.forEach(scene::addEntity)
        indirect = IndirectLight.Builder().irradiance(1, floatArrayOf(.6f, .5f, .38f)).intensity(.45f).build(engine)
        scene.indirectLight = indirect
        view.viewport = Viewport(0, 0, WARM_W, WARM_H)
        camera.setProjection(CaseTimeline.FOV, WARM_W.toDouble() / WARM_H, .02, 40.0, Camera.Fov.VERTICAL)
    }

    /** Shows the scene in [textureView] (the move); [detach] when the view goes away. */
    fun attach(textureView: TextureView) {
        detach()
        shownOnce = false
        target = textureView
        ui = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).also { helper ->
            helper.renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    swapChain?.let(engine::destroySwapChain)
                    swapChain = engine.createSwapChain(surface)
                }
                override fun onDetachedFromSurface() {
                    swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
                    swapChain = null
                }
                override fun onResized(width: Int, height: Int) {
                    aspect = width.toFloat() / height
                    full = Viewport(0, 0, width, height)
                    // The model's wall A fits a 390×844 screen; stretch it to this one so the picture fills the view.
                    wallA.scaleX(aspect / MODEL_ASPECT)
                    if (ready) useFull()
                }
            }
            helper.attachTo(textureView)
        }
    }

    /** What the attached view shows now, or null. */
    fun snapshot(): Bitmap? = target?.takeIf { it.isAvailable }?.bitmap

    fun detach() {
        target = null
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
        val t = if (ready) time else WARM_POSES[warmFrames % WARM_POSES.size]
        val pose = CaseTimeline.pose(t, aspect, frame)
        val c = pose.eye + pose.forward
        camera.lookAt(pose.eye.x.toDouble(), pose.eye.y.toDouble(), pose.eye.z.toDouble(),
            c.x.toDouble(), c.y.toDouble(), c.z.toDouble(), pose.up.x.toDouble(), pose.up.y.toDouble(), pose.up.z.toDouble())
        lid.rotateX(-CaseTimeline.lid(t, closing))
        latch.rotateX(CaseTimeline.latch(t))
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
        old?.let(engine::destroyTexture)
    }

    fun destroy() {
        stop()
        detach()
        engine.destroySwapChain(warmChain)
        scene.indirectLight = null
        engine.destroyIndirectLight(indirect)
        lights.forEach { engine.destroyEntity(it); EntityManager.get().destroy(it) }
        assetLoader.destroyAsset(asset)
        resourceLoader.destroy()
        assetLoader.destroy()
        shelvesTexture?.let(engine::destroyTexture)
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

    /** A hinge in the model: keeps its place from the file, turns around its local X axis. */
    private inner class Node(val entity: Int) {
        private val tm = engine.transformManager
        private val base = FloatArray(16).also { if (entity != 0) tm.getTransform(tm.getInstance(entity), it) }
        private val out = FloatArray(16)
        fun rotateX(angle: Float) {
            if (entity == 0) return
            val c = kotlin.math.cos(angle); val s = kotlin.math.sin(angle)
            // base * Rx(angle), column-major.
            for (r in 0 until 4) {
                val b1 = base[4 + r]; val b2 = base[8 + r]
                out[r] = base[r]; out[12 + r] = base[12 + r]
                out[4 + r] = b1 * c + b2 * s
                out[8 + r] = -b1 * s + b2 * c
            }
            tm.setTransform(tm.getInstance(entity), out)
        }

        /** Stretches along its local X axis, from the place in the file. */
        fun scaleX(k: Float) {
            if (entity == 0) return
            base.copyInto(out)
            for (r in 0 until 3) out[r] = base[r] * k
            tm.setTransform(tm.getInstance(entity), out)
        }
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

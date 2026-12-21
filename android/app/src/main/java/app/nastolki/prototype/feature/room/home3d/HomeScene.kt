package app.nastolki.prototype.feature.room.home3d

import android.content.Context
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import java.nio.ByteBuffer

/** One Filament view for the home room. Texture/geometry changes and meaningful sensor events request a frame. */
internal class HomeScene(context: Context, private val shown: () -> Unit) : Choreographer.FrameCallback {
    private val engine = run {
        // Compose reads the generated HomeScene.$stable field even on the 2D fallback.
        // Load the Android native libraries only when actually creating the renderer.
        HomeFilament.ensureLoaded()
        Engine.create()
    }
    private val renderer = engine.createRenderer()
    private val view = engine.createView()
    private val scene = engine.createScene()
    private val entities = EntityManager.get()
    private val cameraId = entities.create()
    private val camera = engine.createCamera(cameraId)
    private val materials = UbershaderProvider(engine)
    private val loader = AssetLoader(engine, materials, entities)
    private val resources = ResourceLoader(engine)
    private val warm = engine.createSwapChain(90, 200, 0L)
    private val asset = context.assets.open("scene/home_room.glb").use { source ->
        val bytes = source.readBytes()
        val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { rewind() }
        checkNotNull(loader.createAsset(buffer)) { "Не удалось загрузить сцену комнаты" }
    }
    private val feltShadow = optionalFeltShadow({ Log.w(HOME_RENDERER_TAG, "Felt shadow material unavailable", it) }) {
        context.assets.open("scene/home_felt_shadow.filamat").use { source ->
            val bytes = source.readBytes()
            val payload = ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { rewind() }
            val material = Material.Builder().payload(payload, bytes.size).build(engine)
            try {
                material to material.defaultInstance
            } catch (error: Exception) {
                engine.destroyMaterial(material)
                throw error
            }
        }
    }
    private val meshes = HomeMeshes(engine, scene, asset, feltShadow?.second)
    private val lamps = HomeLamps(engine, scene)
    private val choreographer = Choreographer.getInstance()
    private val grading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(engine)
    private val indirect = IndirectLight.Builder().irradiance(1, floatArrayOf(.82f, .68f, .49f))
        .intensity(1.3f).build(engine)
    private val key = entities.create()
    private val fill = entities.create()
    private var ui: UiHelper? = null
    private var chain: SwapChain? = null
    private var viewport = Viewport(0, 0, 1, 1)
    private var queued = false
    private var active = true
    private var loading = true
    private var warmed = 0
    private var first = true
    private var startupWaitLogged = false
    private var requiredStartupSpines: Set<String>? = null
    private var dirty = true
    private var meshesDirty = true
    private var draws = emptyList<HomeDraw>()
    private var tilt = HomeTilt()
    private var filmedDraws = emptyList<HomeDraw>()
    var rendered = 0L
        private set

    init {
        view.scene = scene
        view.camera = camera
        view.colorGrading = grading
        view.antiAliasing = View.AntiAliasing.FXAA
        view.setShadowType(View.ShadowType.VSM)
        view.vsmShadowOptions = View.VsmShadowOptions().apply { msaaSamples = 4; lightBleedReduction = .24f }
        renderer.clearOptions = renderer.clearOptions.apply {
            clear = true
            clearColor = doubleArrayOf(.026, .014, .009, 1.0)
        }
        camera.setExposure(1f)
        scene.indirectLight = indirect
        LightManager.Builder(LightManager.Type.DIRECTIONAL).color(1f, .8f, .58f).intensity(2.75f)
            .direction(.25f, -.67f, -.51f).castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply { mapSize = 1024; blurWidth = 20f })
            .build(engine, key)
        LightManager.Builder(LightManager.Type.POINT).color(1f, .64f, .36f).intensityCandela(6f)
            .position(0f, 1.1f, 2.5f).falloff(9f).build(engine, fill)
        scene.addEntity(key)
        scene.addEntity(fill)
        resources.asyncBeginLoad(asset)
        request()
    }

    fun attach(view: TextureView) {
        ui = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).also { helper ->
            helper.renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    chain?.let(engine::destroySwapChain)
                    chain = engine.createSwapChain(surface)
                    dirty = true
                    request()
                }

                override fun onDetachedFromSurface() {
                    chain?.let(engine::destroySwapChain)
                    chain = null
                    engine.flushAndWait()
                }

                override fun onResized(width: Int, height: Int) {
                    if (width < 1 || height < 1) return
                    viewport = Viewport(0, 0, width, height)
                    meshesDirty = true
                    dirty = true
                    request()
                }
            }
            helper.attachTo(view)
        }
    }

    fun update(parts: List<HomeDraw>, nextTilt: HomeTilt, force: Boolean = false,
        startupSpines: Set<String>? = null) {
        if (requiredStartupSpines != startupSpines) {
            requiredStartupSpines = startupSpines
            if (first) dirty = true
        }
        if (parts != draws) {
            draws = parts
            meshesDirty = true
            dirty = true
        }
        if (force || nextTilt.significantFrom(tilt)) {
            tilt = nextTilt
            dirty = true
        }
        if (dirty || loading || warmed < 2) request()
    }

    fun setActive(value: Boolean) {
        active = value
        if (value) request()
        else if (queued) {
            choreographer.removeFrameCallback(this)
            queued = false
        }
    }

    private fun request() {
        if (queued || !active) return
        queued = true
        choreographer.postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        queued = false
        if (!active) return
        if (loading) {
            resources.asyncUpdateLoad()
            if (resources.asyncGetLoadProgress() < 1f) { request(); return }
            asset.releaseSourceData()
            loading = false
        }
        val warming = warmed < 2
        if (viewport.width < 2 || viewport.height < 2 || draws.isEmpty()) return
        val target = if (warming) warm else chain?.takeIf { ui?.isReadyToRender == true } ?: return
        if (!dirty && !warming) return
        val projection = HomeProjection(viewport.width.toFloat(), viewport.height.toFloat())
        if (meshesDirty) { meshes.update(draws, projection); lamps.update(draws, projection); meshesDirty = false }
        val eye = projection.eye(tilt)
        camera.setProjection(HomeProjection.FOV, viewport.width.toDouble() / viewport.height, .02, 40.0, Camera.Fov.VERTICAL)
        camera.lookAt(eye.x.toDouble(), eye.y.toDouble(), eye.z.toDouble(), 0.0, 0.0, 0.0, 0.0, 1.0, 0.0)
        view.viewport = if (warming) Viewport(0, 0, 90, 200) else viewport
        if (!renderer.beginFrame(target, frameTimeNanos)) { request(); return }
        renderer.render(view)
        renderer.endFrame()
        if (warming) { warmed++; request(); return }
        dirty = false
        if (HomeFilm.on) {
            engine.flushAndWait()
            filmedDraws = draws
            val spines = draws.asSequence().map(HomeDraw::node)
                .filter { it.startsWith("Spine_") }.sorted().toList()
            if (spines != lastFilmedSpines) {
                lastFilmedSpines = spines
                android.util.Log.i("HomeFilm", "spines: " + spines.joinToString(","))
            }
        }
        rendered++
        // Do not hide the complete Compose cabinet behind a partially baked Filament shelf.
        // This is a startup-only fence; normal frames and idle scheduling are unchanged.
        if (first) {
            val nodes = draws.mapTo(mutableSetOf(), HomeDraw::node)
            if (homeFrameReady(requiredStartupSpines, nodes)) {
                if (!HomeFilm.on) engine.flushAndWait()
                first = false
                Log.i(HOME_RENDERER_TAG, "First Filament frame shown; felt material=" + (feltShadow != null))
                shown()
            } else if (!startupWaitLogged) {
                startupWaitLogged = true
                Log.i(HOME_RENDERER_TAG, "First frame waiting for shelf layout; Compose still visible")
            }
        }
    }

    private var lastFilmedSpines = emptyList<String>()

    fun filmReady(): Boolean {
        val nodes = filmedDraws.mapTo(mutableSetOf(), HomeDraw::node)
        return nodes.containsAll(HomeFilm.referenceObjects) && nodes.count { it.startsWith("Spine_") } >= 24
    }

    fun destroy() {
        setActive(false)
        ui?.detach()
        ui = null
        chain?.let(engine::destroySwapChain)
        chain = null
        if (loading) resources.asyncCancelLoad()
        engine.destroySwapChain(warm)
        meshes.clear()
        lamps.destroy()
        loader.destroyAsset(asset)
        feltShadow?.first?.let(engine::destroyMaterial)
        resources.destroy()
        loader.destroy()
        materials.destroyMaterials()
        materials.destroy()
        scene.indirectLight = null
        engine.destroyIndirectLight(indirect)
        for (light in listOf(key, fill)) { engine.destroyEntity(light); entities.destroy(light) }
        engine.destroyColorGrading(grading)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraId)
        entities.destroy(cameraId)
        engine.destroy()
    }

}

private object HomeFilament {
    init { Filament.init(); Gltfio.init() }
    fun ensureLoaded() = Unit
}

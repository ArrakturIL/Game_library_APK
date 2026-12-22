package app.nastolki.prototype.feature.room.home3d

import android.os.Build
import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.nastolki.prototype.feature.room.LocalRoomReady
import app.nastolki.prototype.feature.shelves.chest.ChestCache
import app.nastolki.prototype.ui.LocalRoomShown
import app.nastolki.prototype.ui.RoomRect
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CONTACT_PROPS = setOf("Weight", "Hourglass", "Meeple", "Die", "Age", "Cards", "Played", "Owner")

/** How long the first look at the room waits for the covers on the side shelves. */
private const val SIDES_WAIT_MS = 1_500L

internal val LocalHomeRoom = compositionLocalOf<HomeRoomState?> { null }

internal class HomeRoomState {
    val parts = mutableStateMapOf<Any, List<HomeDraw>>()
    val hits = mutableStateMapOf<Any, HomeHit>()
    var origin by mutableStateOf(Offset.Zero)
    var surface by mutableStateOf(RoomRect(0f, 0f, 0f, 0f))
    var tilt by mutableStateOf(HomeTilt())
    var shown by mutableStateOf(false)
    /** The central shelves at the current scroll position, and the way the room moves when a box is opened. */
    var sliding by mutableStateOf<(() -> List<HomeDraw>)?>(null)
    var move by mutableStateOf<HomeMove?>(null)
    /** The box of the opened game, from the moment it leaves the shelf until it is back. */
    var openBox by mutableStateOf<HomeOpenBox?>(null)
    /** How far the card drawer is pulled out, 0..1. */
    var drawer by mutableFloatStateOf(0f)
    var startupSpines by mutableStateOf<Set<String>?>(null)
    /** Boxes the side shelves are going to hold, by side. Their covers may have to come from the network. */
    val startupSides = mutableStateMapOf<Boolean, Set<String>>()
    private val prints = mutableSetOf<Int>()

    /** A free picture for a word or a glyph on the things, or null when all are in use. */
    fun takePrint(): Int? = (0 until HOME_PRINTS).firstOrNull(prints::add)
    fun freePrint(slot: Int) { prints.remove(slot) }

    fun put(key: Any, next: List<HomeDraw>) {
        if (parts[key] != next) parts[key] = next
    }

    private fun seated(table: HomeDraw?, prop: HomeDraw?): HomeDraw? {
        if (table == null || prop == null || surface.width < 1f || surface.height < 1f) return prop
        val p = HomeProjection(surface.width, surface.height)
        return when (prop.node) {
            "Weight" -> seatHomeWeight(p, table, prop)
            "Hourglass" -> seatHomeHourglass(p, table, prop)
            "Meeple" -> seatHomeMeeple(p, table, prop)
            "Die" -> seatHomeDie(p, table, prop)
            "Age" -> seatHomeAge(p, table, prop)
            "Cards" -> seatHomeCards(p, table, prop)
            "Played", "Owner" -> seatHomeMedal(p, table, prop)
            else -> prop
        }
    }

    /** Where the objects on the table stand. Kept between frames: every label asks for it whenever the phone leans. */
    private val seats by derivedStateOf {
        val nodes = parts.values.flatten()
        val table = nodes.firstOrNull { it.node == "Table" }
        nodes.filter { it.node in CONTACT_PROPS && !it.arrives }.associate { it.node to (seated(table, it) ?: it) }
            .also { if ("Meeple" in it) rested = it }
    }

    /** The filter objects as they last stood: they leave the composition the moment a game is picked, not the table. */
    private var rested = emptyMap<String, HomeDraw>()

    /** Depths of the things beside an opened game, for their labels. */
    private val openedDepths by derivedStateOf { opened(1f, resting(printed = false)).associate { it.node to it.z } }

    fun depth(z: Float, tabletop: String?): Float = tabletop?.let { seats[it]?.z ?: openedDepths[it] } ?: z

    /** [frame] for the scene: leaning the phone changes only the camera, so the same list is handed over again. */
    val picture by derivedStateOf { frame() }

    private fun resting(printed: Boolean = true): List<HomeDraw> {
        val seated = seats
        return listOf(HomeDraw("Wall", surface.copy(left = -surface.width * .11f, top = -8f,
            width = surface.width * 1.22f, height = surface.height + 16f), -.70f, .03f)) +
            (parts.values.flatten() + sliding?.invoke().orEmpty()).mapNotNull {
                if (it.on == null) seated[it.node] ?: it else if (printed) it.copy(z = depth(it.z, it.on)) else null
            }
    }

    /** What an opened game adds to the room at [p] of its opening. */
    private fun opened(p: Float, still: List<HomeDraw>): List<HomeDraw> {
        val move = move ?: return emptyList()
        if (surface.width < 1f || surface.height < 1f) return emptyList()
        val table = still.firstOrNull { it.node == "Table" }?.let { move.at(it, p, surface) } ?: return emptyList()
        val lens = HomeProjection(surface.width, surface.height)
        val props = if ("Meeple" in seats) emptyList() else move.opened.props(lens, p, table, rested) { seated(table, it) ?: it }
        return props + openBox?.let { homeOpenBox(lens, it, table, surface.width, surface.height) }.orEmpty() +
            if (p > 0f) listOf(move.dusk(p)) else emptyList()
    }

    fun frame(): List<HomeDraw> {
        if (surface.width < 1f || surface.height < 1f) return emptyList()
        val still = resting().let { nodes ->
            val pull = drawer
            if (pull <= 0f) nodes else HomeProjection(surface.width, surface.height).let { lens ->
                nodes.flatMap { if (it.node == "Drawer") homeDrawer(lens, it, pull, surface) else listOf(it) }
            }
        }
        val opening = move ?: return still
        val p = opening.progress()
        return (if (p <= 0f) still else still.map { opening.at(it, p, surface) }) + opened(p, still)
    }

    fun projectedDelta(rect: RoomRect, z: Float): HomePoint {
        if (!shown || surface.width < 1f || surface.height < 1f) return HomePoint(0f, 0f)
        val p = HomeProjection(surface.width, surface.height)
        val at = p.project(p.unproject(rect.centerX, rect.centerY, z), tilt)
        return HomePoint(at.x - rect.centerX, at.y - rect.centerY)
    }
}

/** [enabled]: the shelves answer to taps. The room itself is drawn either way, also behind an opened game. */
@Composable
internal fun HomeRoomSurface(tilt: State<Offset>, enabled: Boolean, content: @Composable BoxScope.() -> Unit) {
    // Robolectric cannot open Filament; the same modifier/layout tree supplies the reference screens.
    val supported = !Build.FINGERPRINT.contains("robolectric", ignoreCase = true) && !ChestCache.inline
    val room = remember { HomeRoomState() }
    var engine by remember { mutableStateOf<HomeScene?>(null) }
    var failed by remember { mutableStateOf(false) }
    var sequence by remember { mutableStateOf(Offset.Zero) }
    var patient by remember { mutableStateOf(true) }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val onScreen by rememberUpdatedState(LocalRoomShown.current)
    DisposableEffect(supported, context, lifecycle) {
        val s = if (supported && !failed) runCatching { HomeScene(context) {
            room.shown = true
            if (HomeFilm.on) Log.i("HomeFilm", "ready")
        } }.onFailure { failed = true; Log.w(HOME_RENDERER_TAG, "Filament constructor failed; using Compose artwork", it) }.getOrNull() else null
        engine = s
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) s?.setActive(onScreen)
            if (event == Lifecycle.Event.ON_PAUSE) s?.setActive(false)
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            room.shown = false
            room.startupSpines = null
            room.startupSides.clear()
            engine = null
            s?.destroy()
        }
    }
    LaunchedEffect(engine, onScreen) {
        engine?.setActive(onScreen && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    LaunchedEffect(engine) {
        val s = engine ?: return@LaunchedEffect
        launch { delay(SIDES_WAIT_MS); patient = false }
        snapshotFlow {
            val raw = if (HomeFilm.on) sequence else tilt.value
            Triple(room.picture, HomeTilt(raw.x, -raw.y),
                room.startupSpines?.plus(if (patient) room.startupSides.values.flatten() else emptyList()))
        }.collect { (nodes, pose, startupSpines) ->
            if (HomeFilm.on || pose.significantFrom(room.tilt)) room.tilt = pose
            s.update(nodes, room.tilt, force = HomeFilm.on, startupSpines = startupSpines)
        }
    }
    val ready = LocalRoomReady.current
    LaunchedEffect(room.shown, supported, failed, onScreen) {
        if (room.shown || !supported || failed || !onScreen) ready()
    }
    LaunchedEffect(engine, room.shown) {
        val s = engine
        if (s != null && room.shown && HomeFilm.on) HomeFilm.run({ s.rendered }, s::filmReady) { sequence = it }
    }
    Box(Modifier.fillMaxSize().then(if (enabled) Modifier.homePicking(room) else Modifier)) {
        // Never hidden, only covered: an invisible view takes no pictures, and the room came up as a bare wall for a few frames.
        engine?.let { s ->
            AndroidView(
                factory = { ctx -> TextureView(ctx).apply {
                    isClickable = false
                    importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    s.attach(this)
                } },
                modifier = Modifier.matchParentSize().onGloballyPositioned {
                    room.origin = it.positionInRoot()
                    room.surface = RoomRect(0f, 0f, it.size.width.toFloat(), it.size.height.toFloat())
                },
            )
        }
        CompositionLocalProvider(LocalHomeRoom provides room.takeIf { supported && !failed }) {
            content()
        }
    }
}

/** Registers the measured artwork, leaving Compose clicks/semantics and a 2D fallback in the same place. */
@Composable
internal fun Modifier.homeObject(node: String, z: Float, depth: Float, light: Float = 1f,
    lit: Boolean = false, angle: Float = 0f, showFallback: Boolean = false, arrives: Boolean = false): Modifier {
    val room = LocalHomeRoom.current ?: return this
    val stage = LocalHomeStage.current
    val key = remember(node) { Any() }
    var rect by remember(node) { mutableStateOf<RoomRect?>(null) }
    DisposableEffect(room, key) { onDispose { room.parts.remove(key) } }
    // Observe measured bounds during composition. Reading them only in SideEffect
    // leaves stationary art unregistered until something else causes recomposition.
    val draws = rect?.let { listOf(HomeDraw(node, homeArtBounds(node, it), z, depth, light, angle = angle, lit = lit, arrives = arrives)) }.orEmpty()
    androidx.compose.runtime.SideEffect { room.put(key, draws) }
    return onGloballyPositioned { coords ->
        val at = room.placeOf(coords, stage)
        rect = RoomRect(at.x, at.y, coords.size.width.toFloat(), coords.size.height.toFloat())
    }.drawWithContent { if (!room.shown || showFallback) drawContent() }
}

@Composable
internal fun Modifier.homeFallback(): Modifier {
    val room = LocalHomeRoom.current ?: return this
    return drawWithContent { if (!room.shown) drawContent() }
}

/** Keep touch targets, focus and glyphs attached to the projected center, not to a stationary screen grid. */
@Composable
internal fun Modifier.homeTouch(z: Float, tabletop: String? = null): Modifier {
    val room = LocalHomeRoom.current ?: return this
    val stage = LocalHomeStage.current
    var rect = remember { RoomRect(0f, 0f, 0f, 0f) }
    return onGloballyPositioned { coords ->
        val at = room.placeOf(coords, stage)
        val before = room.projectedDelta(rect, room.depth(z, tabletop))
        rect = RoomRect(at.x - before.x, at.y - before.y, coords.size.width.toFloat(), coords.size.height.toFloat())
    }.graphicsLayer {
        val shift = room.projectedDelta(rect, room.depth(z, tabletop))
        translationX = shift.x
        translationY = shift.y
    }
}

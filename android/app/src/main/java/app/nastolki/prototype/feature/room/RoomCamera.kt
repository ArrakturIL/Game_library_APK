package app.nastolki.prototype.feature.room

import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import app.nastolki.prototype.feature.room.case3d.CaseFilm
import app.nastolki.prototype.ui.LocalRoomShown
import app.nastolki.prototype.feature.room.case3d.CaseStage
import app.nastolki.prototype.feature.room.case3d.LocalCaseStage
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.withFrameNanos
import app.nastolki.prototype.feature.room.case3d.CaseScene
import app.nastolki.prototype.feature.room.case3d.CaseSounds
import app.nastolki.prototype.feature.room.case3d.CaseTimeline
import app.nastolki.prototype.feature.room.case3d.CaseTransition
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private enum class Station { SHELVES, MOVING, TOOLS }

/**
 * Shelves ⇄ toolbox (owner, 11.12): the camera turns 90° to the second table, walks up, leans over the case and
 * the lid opens; the way back runs the same path in reverse. 3D through Filament; if it cannot start, a plain
 * crossfade keeps the app usable.
 */
/** Milliseconds for one second of the [CaseTimeline] (owner, 22.12: the way there and back slower and softer). */
private const val PACE = 1200

@Composable
internal fun RoomCamera(
    showTools: Boolean,
    sound: Boolean,
    library: @Composable BoxScope.() -> Unit,
    tools: @Composable BoxScope.(onCaseBounds: (Rect) -> Unit, onCaseSeen: (Boolean) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val sounds = remember(context) { CaseSounds(context) }
    DisposableEffect(sounds) { onDispose { sounds.release() } }
    val playSound by rememberUpdatedState(sound)
    val picture = rememberGraphicsLayer()
    var station by remember { mutableStateOf(if (showTools) Station.TOOLS else Station.SHELVES) }
    var shelves by remember { mutableStateOf<ImageBitmap?>(null) }
    var chrome by remember { mutableFloatStateOf(1f) }
    var broken by remember { mutableStateOf(false) }
    // The 3D room is prepared shortly after the shelves appear (not at launch), off screen, and then kept.
    var scene by remember { mutableStateOf<CaseScene?>(null) }
    var ready by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    // One of the tools may cover the case: then nobody sees it and it does not draw.
    var caseSeen by remember { mutableStateOf(true) }
    var closing by remember { mutableStateOf(false) }
    fun prepare() {
        if (scene != null || broken) return
        runCatching { CaseScene(context).also { it.onReady = { ready = true }; it.onShown = { shown = true }; it.start() } }
            .onSuccess { scene = it }.onFailure { broken = true; Log.w("CaseScene", "3D case failed; using the painted one", it) }
    }
    LaunchedEffect(Unit) { delay(if (showTools) 300 else 3000); prepare() }
    DisposableEffect(Unit) { onDispose { scene?.destroy(); scene = null } }
    val clock = remember { Animatable(if (showTools) CaseTimeline.END else 0f) }
    var size by remember { mutableStateOf(IntSize(1, 1)) }
    var caseBounds by remember { mutableStateOf<Rect?>(null) }
    val frame = caseBounds?.let { b ->
        CaseTimeline.Frame(b.height / size.height, b.center.x / size.width, b.center.y / size.height)
    } ?: CaseTimeline.Frame()

    LaunchedEffect(showTools) {
        val start = CaseTimeline.TURN_START - .05f
        if (showTools && station != Station.TOOLS) {
            if (playSound) sounds.tap()
            animate(1f, 0f, animationSpec = tween(220)) { v, _ -> chrome = v }
            shelves = runCatching { picture.toImageBitmap() }.getOrNull()
            prepare()
            if (withTimeoutOrNull(4000) { snapshotFlow { ready || broken }.first { it } } == null) broken = true
            clock.snapTo(start); sounds.reset(start)
            scene?.setShelves(shelves?.asAndroidBitmap())
            shown = false
            station = Station.MOVING
            // The view needs a frame or two for its surface; the shelves picture covers it meanwhile.
            if (!broken) withTimeoutOrNull(1500) { snapshotFlow { shown }.first { it } }
            if (CaseFilm.on) CaseFilm.step(clock, CaseTimeline.END, scene)
            else clock.animateTo(CaseTimeline.END, tween(((CaseTimeline.END - start) * PACE).toInt(), easing = LinearEasing)) {
                if (playSound) sounds.advance(value)
            }
            station = Station.TOOLS
            chrome = 1f
        } else if (!showTools && station != Station.SHELVES) {
            if (shelves == null) shelves = runCatching { picture.toImageBitmap() }.getOrNull()
            scene?.setShelves(shelves?.asAndroidBitmap())
            chrome = 0f
            shown = false
            station = Station.MOVING
            if (!broken) withTimeoutOrNull(1500) { snapshotFlow { shown }.first { it } }
            // The way back mirrors the way there (owner, 12.12): same path played backwards, with sound.
            closing = true
            if (playSound) sounds.tap()
            sounds.reset(clock.value)
            clock.animateTo(start, tween(((clock.value - start) * PACE).toInt(), easing = LinearEasing)) {
                if (playSound) sounds.advance(value)
            }
            closing = false
            station = Station.SHELVES
            animate(0f, 1f, animationSpec = tween(360)) { v, _ -> chrome = v }
        }
    }

    Box(Modifier.fillMaxSize().clipToBounds().background(Color(0xFF1B1009)).onSizeChanged { size = it }) {
        val t = clock.value
        // While moving, the live shelves stay up until the 3D view has its first frame (or for good if it has none).
        val shelvesVisible = station == Station.SHELVES ||
            (station == Station.MOVING && ((broken || shelves == null) && t < CaseTimeline.TURN_START || !broken && !shown))
        CompositionLocalProvider(LocalRoomChrome provides chrome, LocalRoomShown provides (station == Station.SHELVES)) {
            Box(Modifier.matchParentSize()
                .then(if (station != Station.SHELVES) Modifier.clearAndSetSemantics {} else Modifier)
                .graphicsLayer { alpha = if (shelvesVisible || station == Station.SHELVES) 1f else 0f }
                .drawWithContent { picture.record { this@drawWithContent.drawContent() }; drawLayer(picture) },
                content = library)
        }
        val room = scene
        // Once built the 3D case stays under the toolbox: it is the case itself, not a picture of it.
        if (station != Station.SHELVES && room != null && ready && !broken)
            CaseTransition(room, t, frame, closing, active = station == Station.MOVING || caseSeen)
        if (showTools || station != Station.SHELVES) Box(
            Modifier.matchParentSize()
                .then(if (station != Station.TOOLS) Modifier.clearAndSetSemantics {} else Modifier)
                .graphicsLayer {
                    alpha = when {
                        station == Station.TOOLS -> 1f
                        broken -> ((t - CaseTimeline.TURN_START) / (CaseTimeline.END - CaseTimeline.TURN_START)).coerceIn(0f, 1f)
                        else -> CaseTimeline.reveal(t)
                    }
                }
                // Gives the second room the whole plane for hit testing, including empty felt.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        ) {
            // Until the 3D view has its first frame it is on its way: the painted case must not flash (owner, 12.12).
            val stage = room?.takeIf { !broken && (shown || station == Station.MOVING) }?.let { CaseStage(it, size, frame) }
            CompositionLocalProvider(LocalCaseStage provides stage) { tools({ caseBounds = it }, { caseSeen = it }) }
        }
        // The case can be used as soon as its lid is down: no tap waits for the last of the picture.
        val usable = showTools && t >= CaseTimeline.LID_LANDS
        if (station == Station.MOVING && !usable) Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        })
    }
}

package app.nastolki.prototype.feature.room

import app.nastolki.prototype.feature.room.home3d.HOME_SPINE_HEIGHT
import app.nastolki.prototype.feature.room.home3d.HOME_CUBBY_GUTTER
import app.nastolki.prototype.feature.room.home3d.HOME_CUBBY_WIDTH
import app.nastolki.prototype.feature.room.home3d.homeFullRowWidths
import app.nastolki.prototype.feature.room.home3d.homeSpineStart
import app.nastolki.prototype.feature.room.home3d.homeHit
import app.nastolki.prototype.feature.room.home3d.LocalHomeRoom
import app.nastolki.prototype.feature.room.home3d.SHELF_BOX_BOTTOM_MARGIN
import app.nastolki.prototype.feature.room.home3d.SHELF_ROW_UNIT
import app.nastolki.prototype.feature.room.home3d.homeChest
import app.nastolki.prototype.feature.room.home3d.homeFallback
import androidx.compose.ui.draw.drawBehind

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow

import androidx.compose.foundation.LocalIndication

import androidx.compose.runtime.remember

import app.nastolki.prototype.ui.liftOnPress

import androidx.compose.foundation.interaction.MutableInteractionSource

import app.nastolki.prototype.ui.roomTap

import app.nastolki.prototype.ui.Sfx

import app.nastolki.prototype.ui.RoomArt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.feature.shelves.Spine
import app.nastolki.prototype.feature.shelves.spineWidth
import app.nastolki.prototype.feature.shelves.chest.LocalShelfEye
import app.nastolki.prototype.feature.shelves.chest.ShelfEye
import androidx.compose.runtime.CompositionLocalProvider

@Composable
internal fun BookcaseWindow(
    games: Map<String, GameDocument>,
    rows: List<List<List<String>>>,
    hits: Set<String>?,
    hiddenId: String?,
    highlightedId: String?,
    visibleRows: Int,
    sceneUnit: Float,
    interactive: Boolean,
    tilt: State<Offset>,
    state: LazyListState,
    bounds: MutableMap<String, androidx.compose.ui.geometry.Rect>,
    onGame: (GameDocument) -> Unit,
    modifier: Modifier = Modifier,
) {
    val home = LocalHomeRoom.current
    val useSceneLayout = home != null
    val filament = home?.shown == true
    LaunchedEffect(home, filament, rows, hiddenId) {
        if (home == null || filament) return@LaunchedEffect
        snapshotFlow<Set<String>?> {
            val info = state.layoutInfo
            if (info.viewportSize.height == 0 || info.visibleItemsInfo.isEmpty()) return@snapshotFlow null
            buildSet<String> {
                for (item in info.visibleItemsInfo) {
                    if (item.offset < info.viewportStartOffset ||
                        item.offset + item.size > info.viewportEndOffset) continue
                    val row = rows.getOrNull(item.index) ?: continue
                    for ((column, cell) in row.withIndex()) {
                        for ((i, game) in cell.withIndex()) {
                            if (game != hiddenId) add("Spine_${(item.index % 5) * 8 + column * 4 + i}")
                        }
                    }
                }
            }
        }.collect { home.startupSpines = it }
    }

    // Textures are keyed by measured size. Do not invalidate all the loaded
    // chest finishes by changing layout on the first rendered frame.
    val spineHeight = if (useSceneLayout) HOME_SPINE_HEIGHT else 64f
    val spineTap = roomTap(Sfx.SPINE, .36f)
    // The die's pick glows: three warm pulses, then a steady gold edge (finite, so tests can go idle).
    val glow = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(highlightedId) {
        glow.snapTo(0f)
        if (highlightedId != null) repeat(3) {
            glow.animateTo(1f, androidx.compose.animation.core.tween(260))
            glow.animateTo(.35f, androidx.compose.animation.core.tween(380))
        }
    }
    // The viewer, for the boxes' perspective: in front of the middle of the window, far away (a long lens, as in
    // the 3D sketch), drifting with the phone's tilt. Pitch is read against a slow average of how the phone is held.
    val eyeAnchor = remember { FloatArray(2) }
    val pitch = remember { FloatArray(1) }
    val unitPx = with(LocalDensity.current) { sceneUnit.dp.toPx() }
    val eye = remember(unitPx) {
        val distance = 64f * unitPx * 16f
        ShelfEye({
            val t = tilt.value
            pitch[0] += (t.y - pitch[0]) * .02f
            Offset(eyeAnchor[0] + t.x * distance * .2f, eyeAnchor[1] + (t.y - pitch[0]) * distance * .12f)
        }, distance)
    }
    CompositionLocalProvider(LocalShelfEye provides eye) {
    BoxWithConstraints(modifier.clipToBounds().onGloballyPositioned {
        val r = it.boundsInRoot(); eyeAnchor[0] = r.center.x; eyeAnchor[1] = r.center.y
    }) {
        val rowHeight = (SHELF_ROW_UNIT * sceneUnit).dp
        val unity = sceneUnit.dp
        val rowPx = with(LocalDensity.current) { rowHeight.roundToPx() }
        // The wooden window clips part of the last row. Keep enough scroll range to align the last group at the top.
        val scrollViewport = with(LocalDensity.current) {
            shelfScrollViewport(visibleRows, rowPx).toDp()
        }
        val railTravel = maxHeight - 29.dp
        LazyColumn(
            modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true)
                .height(scrollViewport),
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state, snapPosition = SnapPosition.Start),
            userScrollEnabled = interactive,
        ) {
            items(rows.size) { rowIndex ->
                val row = rows[rowIndex]
                Box(Modifier.fillMaxWidth().height(rowHeight)) {
                    RoomArt(R.drawable.catalog_shelf, Modifier.matchParentSize().homeFallback(), ContentScale.FillBounds)
                    // Own layer: the tilt redraws only this glow, not the spines beside it.
                    Canvas(Modifier.matchParentSize().homeFallback().graphicsLayer()) {
                        val ambient = tilt.value
                        val y = size.height * .10f
                        drawRect(Brush.radialGradient(
                            listOf(Color(0x36FFD796), Color.Transparent),
                            center = Offset(size.width * (.50f + ambient.x * .25f), y + ambient.y * size.height * .07f),
                            // Fades out inside the cell: a cut-off rect left a hard edge that read as glass (owner, 12.12).
                            radius = size.height * .66f,
                        ))
                    }
                    repeat(2) { n ->
                        val cell = row.getOrNull(n).orEmpty()
                        val fill = useSceneLayout && cell.size == 4
                        val runWidth = if (fill) HOME_CUBBY_WIDTH - 2f * HOME_CUBBY_GUTTER else 95f
                        val widths = with(LocalDensity.current) {
                            val natural = cell.map(::spineWidth)
                            if (fill) homeFullRowWidths(natural, (unity * runWidth).roundToPx(), unity.roundToPx())
                                .map { it.toDp() }
                            else natural.map { unity * it }
                        }
                        Row(
                            Modifier.align(Alignment.BottomStart).offset(
                                x = unity * if (useSceneLayout) homeSpineStart(n) else (if (n == 0) 12f else 123.5f),
                                y = -unity * SHELF_BOX_BOTTOM_MARGIN,
                            ).width(unity * runWidth),
                            horizontalArrangement = Arrangement.spacedBy(unity),
                        ) {
                            // Use the same widths for placement, picking and the lamp's position over each box.
                            val starts = widths.runningFold(0f) { x, width -> x + width.value / sceneUnit + 1f }
                            val lampCenter = if (useSceneLayout) HOME_CUBBY_WIDTH / 2f -
                                HOME_CUBBY_GUTTER else 47.5f
                            cell.forEachIndexed { index, id ->
                                games[id]?.let { game ->
                                    val isVisible = hiddenId != id
                                    val isHit = hits == null || id in hits
                                    val press = remember(id) { MutableInteractionSource() }
                                    Spine(game, unit = sceneUnit, filament = filament,
                                        lampDx = lampCenter - (starts[index] + widths[index].value / sceneUnit / 2f),
                                        openLeft = index == 0, openRight = index == cell.lastIndex,
                                        modifier = Modifier.width(widths[index]).height(unity * spineHeight)
                                            .onGloballyPositioned { bounds[id] = it.boundsInRoot() }
                                            .alpha(if (!isVisible) 0f else if (isHit) 1f else .28f)
                                            .homeHit(.075f, interactive && isVisible) { spineTap(); onGame(game) }
                                            .homeChest(game, (rowIndex % 5) * 8 + n * 4 + index, sceneUnit, isVisible,
                                                if (highlightedId == id) 1.65f else if (isHit) 1f else .28f,
                                                lampDx = lampCenter - (starts[index] + widths[index].value / sceneUnit / 2f))
                                            .then(if (highlightedId == id) Modifier.drawBehind {
                                                val g = glow.value
                                                drawRect(Brush.radialGradient(listOf(Color(0xFFFFD47A).copy(alpha = .55f * g), Color.Transparent),
                                                    center, size.maxDimension * .9f), Offset(-size.width, -size.height * .3f),
                                                    androidx.compose.ui.geometry.Size(size.width * 3f, size.height * 1.6f))
                                            }.border(2.dp, Color(0xFFFFD47A)) else Modifier)
                                            .then(
                                                if (interactive && isVisible)
                                                    Modifier.liftOnPress(press, 2.dp, .05f).semantics { contentDescription = game.title }
                                                        .clickable(press, LocalIndication.current, role = Role.Button, onClickLabel = "Взять коробку") { spineTap(); onGame(game) }
                                                else Modifier,
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0f to Color(0x550E0602), .075f to Color.Transparent,
                    .93f to Color.Transparent, 1f to Color(0x660E0602)),
            ),
        )
        if (rows.size > visibleRows) {
            Box(
                Modifier.align(Alignment.TopEnd).offset {
                    val fraction = shelfScrollFraction(
                        state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset, rows.size, visibleRows, rowPx,
                    )
                    IntOffset(0, (railTravel.toPx() * fraction).roundToInt())
                }
                    .width(2.dp).height(29.dp).background(Color(0xFFEAC581)),
            )
        }
    }
    }
}

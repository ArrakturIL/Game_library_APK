package app.nastolki.prototype.feature.room

import kotlinx.coroutines.flow.drop

import androidx.compose.runtime.snapshotFlow

import androidx.compose.ui.platform.LocalView

import app.nastolki.prototype.ui.feel

import app.nastolki.prototype.ui.Feel

import app.nastolki.prototype.ui.rememberRoomSfx

import androidx.compose.ui.draw.drawBehind

import androidx.compose.runtime.LaunchedEffect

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.feature.shelves.Spine
import app.nastolki.prototype.feature.shelves.spineWidth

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
    val spineTap = roomTap(Sfx.SPINE, .36f)
    // Each shelf that passes the frame gives a small wooden click under the finger.
    val shelfSounds = rememberRoomSfx()
    val shelfView = LocalView.current
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex }.drop(1).collect {
            shelfSounds.play(Sfx.KNOCK, .14f, 1.35f); shelfView.feel(Feel.TICK)
        }
    }
    // The die's pick glows: three warm pulses, then a steady gold edge (finite, so tests can go idle).
    val glow = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(highlightedId) {
        glow.snapTo(0f)
        if (highlightedId != null) repeat(3) {
            glow.animateTo(1f, androidx.compose.animation.core.tween(260))
            glow.animateTo(.35f, androidx.compose.animation.core.tween(380))
        }
    }
    BoxWithConstraints(modifier.clipToBounds()) {
        val rowHeight = (91.93f * sceneUnit).dp
        val unity = sceneUnit.dp
        LazyColumn(
            modifier = Modifier.fillMaxSize(), state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            userScrollEnabled = interactive,
        ) {
            items(rows.size) { index ->
                val row = rows[index]
                Box(Modifier.fillMaxWidth().height(rowHeight)) {
                    RoomArt(R.drawable.catalog_shelf, Modifier.matchParentSize(), ContentScale.FillBounds)
                    Canvas(Modifier.matchParentSize()) {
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
                        Row(
                            Modifier.align(Alignment.BottomStart).offset(
                                x = unity * (if (n == 0) 12f else 123.5f),
                                y = -unity * 10.5f,
                            ).width(unity * 95f),
                            horizontalArrangement = Arrangement.spacedBy(unity),
                        ) {
                            row.getOrNull(n).orEmpty().forEach { id ->
                                games[id]?.let { game ->
                                    val isVisible = hiddenId != id
                                    val isHit = hits == null || id in hits
                                    val press = remember(id) { MutableInteractionSource() }
                                    Spine(game,
                                        Modifier.width(unity * spineWidth(id)).height(unity * 64f)
                                            .onGloballyPositioned { bounds[id] = it.boundsInRoot() }
                                            .alpha(if (!isVisible) 0f else if (isHit) 1f else .28f)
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
            val fraction = (state.firstVisibleItemIndex / (rows.size - visibleRows).toFloat()).coerceIn(0f, 1f)
            Box(
                Modifier.align(Alignment.TopEnd).offset(y = (maxHeight - 29.dp) * fraction)
                    .width(2.dp).height(29.dp).background(Color(0xFFEAC581)),
            )
        }
    }
}

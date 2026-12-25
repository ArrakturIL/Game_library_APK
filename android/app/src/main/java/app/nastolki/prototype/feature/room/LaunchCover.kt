package app.nastolki.prototype.feature.room

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.goldText
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomHand
import kotlinx.coroutines.delay

/** Called by the room once it stands whole on the screen (or will not come up in 3D at all). */
internal val LocalRoomReady = staticCompositionLocalOf<() -> Unit> { {} }

/** The room must never stay hidden because something in it did not load. */
private const val LONGEST_MS = 4_000L

/**
 * Carries on the system's launch picture, the same die in the same place, until the room is whole: the player used
 * to watch it being put together (owner, 22.12).
 */
@Composable
internal fun LaunchCover(content: @Composable () -> Unit) {
    var ready by remember { mutableStateOf(false) }
    val lift = remember { { ready = true } }
    CompositionLocalProvider(LocalRoomReady provides lift, content = content)
    LaunchedEffect(Unit) { delay(LONGEST_MS); ready = true }
    val cover = animateFloatAsState(if (ready) 0f else 1f, tween(240), label = "launch")
    val gone by remember { derivedStateOf { cover.value <= 0f } }
    if (gone) return
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = cover.value }.background(colorResource(R.color.launch_dark))
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.room_die), null, Modifier.size(115.2.dp, 117.5.dp))
        Text("Ищем потерянный мипл…", Modifier.offset(y = 104.dp),
            style = roomCaption.copy(fontFamily = roomHand, fontSize = 21.sp, color = goldText.copy(alpha = .92f), shadow = null))
    }
}

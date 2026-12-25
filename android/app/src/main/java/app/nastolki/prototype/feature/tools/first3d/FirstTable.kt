package app.nastolki.prototype.feature.tools.first3d

import android.util.Log
import android.view.TextureView
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import app.nastolki.prototype.feature.room.case3d.LocalCaseStage
import app.nastolki.prototype.feature.room.home3d.HomeTilt
import app.nastolki.prototype.ui.rememberRoomTilt
import kotlinx.coroutines.delay

/** The 3D felt as the screen knows it: its scene, and where the touched part of the screen lies on it. */
internal class FirstTable(val scene: FirstScene) {
    /** True once the player sees the 3D felt; until then the drawn one is there. */
    var shown by mutableStateOf(false)
    private var under: LayoutCoordinates? = null
    /** From the pixels of the touched area to the pixels of the whole felt. */
    var shift by mutableStateOf(Offset.Zero)
        private set

    fun lies(at: LayoutCoordinates) { under = at }
    fun touchedAt(at: LayoutCoordinates) {
        val whole = under?.takeIf { it.isAttached } ?: return
        shift = whole.localPositionOf(at, Offset.Zero)
    }
}

/** Null where there is no 3D (no Filament, tests): then everything is drawn as before. */
internal val LocalFirstTable = compositionLocalOf<FirstTable?> { null }

/** Milliseconds after the case is open: its own first frames come first. */
private const val AFTER_CASE = 900L

/** Not zero: a view that is not drawn at all never gets its surface, and the first frame would never come. */
private const val UNSEEN = .01f

/** Prepares the 3D felt while the open case is looked at, and keeps it until the toolbox is left. */
@Composable
internal fun rememberFirstTable(wanted: Boolean): FirstTable? {
    val stage = LocalCaseStage.current
    val context = LocalContext.current
    val density = LocalDensity.current.density
    var table by remember { mutableStateOf<FirstTable?>(null) }
    var broken by remember { mutableStateOf(false) }
    LaunchedEffect(stage != null, wanted) {
        if (stage == null || table != null || broken) return@LaunchedEffect
        if (!wanted) delay(AFTER_CASE)
        runCatching { FirstTable(FirstScene(context, density)) }.onSuccess { table = it }
            .onFailure { broken = true; Log.w("FirstScene", "no 3D felt; drawing it", it) }
    }
    DisposableEffect(Unit) { onDispose { table?.scene?.destroy(); table = null } }
    return table
}

/** The felt itself, under the title and the buttons. */
@Composable
internal fun FirstFelt(table: FirstTable) {
    val tilt = rememberRoomTilt()
    LaunchedEffect(table, tilt) { snapshotFlow { tilt.value }.collect { table.scene.tilt = HomeTilt(it.x, -it.y) } }
    DisposableEffect(table) { onDispose { table.shown = false } }
    AndroidView(
        factory = { context -> TextureView(context).also {
            it.isClickable = false
            it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            table.scene.onShown = { table.shown = true }
            table.scene.attach(it)
        } },
        onRelease = { table.scene.detach() },
        modifier = Modifier.fillMaxSize().onGloballyPositioned(table::lies).graphicsLayer { alpha = if (table.shown) 1f else UNSEEN },
    )
}

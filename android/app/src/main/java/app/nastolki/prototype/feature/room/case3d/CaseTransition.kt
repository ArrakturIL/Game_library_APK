package app.nastolki.prototype.feature.room.case3d

import android.graphics.Matrix
import android.graphics.Paint
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.viewinterop.AndroidView

/**
 * One frame of the toolbox move at [time]: the 3D room (Filament) and, while it is still in view, the shelves
 * picture turning away on wall A. Composed ahead of the move and kept hidden while not [moving], so the scene
 * loads and compiles its shaders before it is needed; [onReady] says it can start. [onBroken] fires if the 3D
 * engine cannot start, so the caller can fall back.
 */
@Composable
internal fun CaseTransition(
    time: Float,
    frame: CaseTimeline.Frame,
    shelves: ImageBitmap?,
    moving: Boolean,
    onReady: () -> Unit,
    onBroken: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scene by remember { mutableStateOf<CaseScene?>(null) }
    Box(modifier.fillMaxSize()) {
        AndroidView(factory = { context ->
            TextureView(context).also { view ->
                view.alpha = 0f
                runCatching { CaseScene(context, view).also { it.onReady = onReady; it.start() } }
                    .onSuccess { scene = it }.onFailure { onBroken() }
            }
        }, update = { it.alpha = if (moving) 1f else 0f }, modifier = Modifier.fillMaxSize())
        if (moving && shelves != null) Canvas(Modifier.fillMaxSize()) {
            val corners = CaseTimeline.wall(time, size.width / size.height, frame) ?: return@Canvas
            val bitmap = shelves.asAndroidBitmap()
            val w = bitmap.width.toFloat(); val h = bitmap.height.toFloat()
            val dst = FloatArray(8) { i -> corners[i] * if (i % 2 == 0) size.width else size.height }
            val matrix = Matrix().apply { setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, dst, 0, 4) }
            drawIntoCanvas { it.nativeCanvas.drawBitmap(bitmap, matrix, picturePaint) }
        }
    }
    SideEffect { scene?.let { it.time = time; it.frame = frame; it.active = moving } }
    DisposableEffect(Unit) { onDispose { scene?.destroy(); scene = null } }
}

private val picturePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

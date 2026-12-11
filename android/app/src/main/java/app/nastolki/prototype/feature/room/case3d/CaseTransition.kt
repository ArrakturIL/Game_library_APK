package app.nastolki.prototype.feature.room.case3d

import android.graphics.Matrix
import android.graphics.Paint
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.viewinterop.AndroidView

/**
 * One frame of the toolbox move at [time]: the prepared 3D [scene] in a TextureView and, while it is still in
 * view, the shelves picture turning away on wall A (drawn here, pixel-exact, on top of the 3D room).
 * Composed only during the move: an interop view in the tree hides the rest of the screen from accessibility.
 */
@Composable
internal fun CaseTransition(scene: CaseScene, time: Float, frame: CaseTimeline.Frame, shelves: ImageBitmap?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        AndroidView(
            factory = { context -> TextureView(context).also(scene::attach) },
            onRelease = { scene.active = false; scene.detach() },
            modifier = Modifier.fillMaxSize(),
        )
        if (shelves != null) Canvas(Modifier.fillMaxSize()) {
            val corners = CaseTimeline.wall(time, size.width / size.height, frame) ?: return@Canvas
            val bitmap = shelves.asAndroidBitmap()
            val w = bitmap.width.toFloat(); val h = bitmap.height.toFloat()
            val dst = FloatArray(8) { i -> corners[i] * if (i % 2 == 0) size.width else size.height }
            val matrix = Matrix().apply { setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, dst, 0, 4) }
            drawIntoCanvas { it.nativeCanvas.drawBitmap(bitmap, matrix, picturePaint) }
        }
    }
    SideEffect { scene.time = time; scene.frame = frame; scene.active = true }
}

private val picturePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

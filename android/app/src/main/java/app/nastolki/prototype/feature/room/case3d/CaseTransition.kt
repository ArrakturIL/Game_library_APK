package app.nastolki.prototype.feature.room.case3d

import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * One frame of the toolbox move at [time]: the prepared 3D [scene] in a TextureView (the shelves picture is
 * already on its wall A, see [CaseScene.setShelves]).
 * Composed only during the move: an interop view in the tree hides the rest of the screen from accessibility.
 */
@Composable
internal fun CaseTransition(scene: CaseScene, time: Float, frame: CaseTimeline.Frame, closing: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        AndroidView(
            factory = { context -> TextureView(context).also(scene::attach) },
            onRelease = { scene.active = false; scene.detach() },
            modifier = Modifier.fillMaxSize(),
        )
    }
    SideEffect { scene.closing = closing; scene.time = time; scene.frame = frame; scene.active = true }
}

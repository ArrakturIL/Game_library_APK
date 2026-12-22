package app.nastolki.prototype.feature.room.case3d

import android.view.TextureView
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import app.nastolki.prototype.feature.room.home3d.HomeTilt
import app.nastolki.prototype.ui.rememberRoomTilt

/**
 * The toolbox table from the first step towards it until the way back is over (the shelves picture is already on its
 * wall A, see [CaseScene.setShelves]). [active]: the case is in sight, not covered by one of its tools.
 */
@Composable
internal fun CaseTransition(scene: CaseScene, time: Float, frame: CaseTimeline.Frame, closing: Boolean, active: Boolean, modifier: Modifier = Modifier) {
    val tilt = rememberRoomTilt()
    LaunchedEffect(scene, tilt) { snapshotFlow { tilt.value }.collect { scene.tilt = HomeTilt(it.x, -it.y) } }
    Box(modifier.fillMaxSize()) {
        AndroidView(
            factory = { context -> TextureView(context).also {
                it.isClickable = false
                // Without this the view in the tree hides the rest of the screen from accessibility.
                it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                scene.attach(it)
            } },
            onRelease = { scene.active = false; scene.detach() },
            modifier = Modifier.fillMaxSize(),
        )
    }
    SideEffect { scene.closing = closing; scene.time = time; scene.frame = frame; scene.active = active }
}

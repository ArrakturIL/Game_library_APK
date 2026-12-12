package app.nastolki.prototype.feature.room.case3d

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import android.util.Log
import androidx.compose.runtime.withFrameNanos

/**
 * Film mode for drafts (debug builds, `--ez case_film true`): the move advances 1/[FPS] s per frame the 3D view
 * has actually drawn, so even the emulator's software GPU records it frame by frame; the video is retimed after.
 */
internal object CaseFilm {
    const val FPS = 30
    @Volatile var on = false

    suspend fun step(clock: Animatable<Float, AnimationVector1D>, target: Float, scene: CaseScene?) {
        while (clock.value < target) {
            clock.snapTo(minOf(target, clock.value + 1f / FPS))
            val seen = scene?.rendered ?: return
            var waited = 0
            while (scene.rendered <= seen + 1 && waited++ < 900) withFrameNanos { }
            // Lets the window compose the TextureView's new buffer before the next one replaces it.
            repeat(2) { withFrameNanos { } }
        }
        Log.i("CaseFilm", "done")
    }
}

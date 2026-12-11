package app.nastolki.prototype.feature.room.case3d

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
            while ((scene.rendered) <= seen && waited++ < 600) withFrameNanos { }
        }
    }
}

package app.nastolki.prototype.feature.room.case3d

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import app.nastolki.prototype.R

/** Kenney "RPG Audio" (CC0), placed on the [CaseTimeline] like in the approved video. */
internal class CaseSounds(private val context: Context) {
    private class Cue(val at: Float, val sound: Int, val volume: Float)

    private val pool = SoundPool.Builder().setMaxStreams(4)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private fun load(id: Int) = pool.load(context, id, 1)
    private val cues = listOf(
        Cue(.55f, load(R.raw.case3d_cloth), .7f),
        Cue(1.05f, load(R.raw.case3d_cloth_soft), .4f),
        Cue(1.6f, load(R.raw.case3d_step_a), .55f),
        Cue(1.98f, load(R.raw.case3d_step_b), .5f),
        Cue(2.34f, load(R.raw.case3d_step_c), .45f),
        Cue(2.73f, load(R.raw.case3d_latch), .9f),
        Cue(2.93f, load(R.raw.case3d_creak), .8f),
        Cue(3.3f, load(R.raw.case3d_knock), .6f),
    )
    private val click = load(R.raw.case3d_click)
    private var last = Float.MAX_VALUE

    fun tap() { pool.play(click, .35f, .35f, 1, 0, 1f) }

    /** Plays every cue passed since the previous call. Going backwards (the way back) stays quiet. */
    fun advance(t: Float) {
        if (t > last) cues.filter { it.at > last && it.at <= t }.forEach { pool.play(it.sound, it.volume, it.volume, 1, 0, 1f) }
        last = t
    }

    fun reset(t: Float) { last = t }

    fun release() = pool.release()
}

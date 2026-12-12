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
    private val cloth = load(R.raw.case3d_cloth); private val clothSoft = load(R.raw.case3d_cloth_soft)
    private val steps = listOf(load(R.raw.case3d_step_a), load(R.raw.case3d_step_b), load(R.raw.case3d_step_c))
    private val latch = load(R.raw.case3d_latch)
    private val knock = load(R.raw.case3d_knock); private val shut = load(R.raw.case_close)
    private val cues = listOf(
        Cue(.55f, cloth, .7f), Cue(1.05f, clothSoft, .4f),
        Cue(1.6f, steps[0], .55f), Cue(1.98f, steps[1], .5f), Cue(2.34f, steps[2], .45f),
        Cue(2.73f, latch, .9f), Cue(2.97f, clothSoft, .3f), Cue(CaseTimeline.LID_LANDS, knock, .75f),
    )
    // Oiled hinges (owner, 12.12: «смажь петли»): only a soft rustle as the lid swings. The way back mirrors the way there: the lid lifts, falls shut, the latch snaps, steps, turn.
    private val back = listOf(
        Cue(CaseTimeline.LID_LANDS - .05f, clothSoft, .25f), Cue(CaseTimeline.LID + .02f, shut, .85f),
        Cue(2.78f, latch, .8f), Cue(2.36f, steps[2], .5f), Cue(1.98f, steps[1], .5f), Cue(1.6f, steps[0], .5f),
        Cue(1.1f, clothSoft, .45f), Cue(.6f, cloth, .55f),
    )
    private val click = load(R.raw.case3d_click)
    private var last = Float.MAX_VALUE

    fun tap() { pool.play(click, .35f, .35f, 1, 0, 1f) }

    /** Plays every cue passed since the previous call, in either direction. */
    fun advance(t: Float) {
        if (t > last) cues.filter { it.at > last && it.at <= t }.forEach { pool.play(it.sound, it.volume, it.volume, 1, 0, 1f) }
        else if (t < last) back.filter { it.at < last && it.at >= t }.forEach { pool.play(it.sound, it.volume, it.volume, 1, 0, 1f) }
        last = t
    }

    fun reset(t: Float) { last = t }

    fun release() = pool.release()
}

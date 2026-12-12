package app.nastolki.prototype.feature.tools

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import app.nastolki.prototype.R
import java.util.Random

/**
 * Dice sounds from Kenney "Casino Audio" (CC0, kenney.nl, mirrored on opengameart.org): single hits cut from
 * real throws. Each die sounds on its own: a muffled thud on the felt, a bright knock on the wooden rim, a
 * clack when two dice meet; louder and a touch lower the harder the knock. Honors the «Звук» switch.
 */
internal class DiceSounds(private val context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(10)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private fun load(id: Int) = pool.load(context, id, 1)
    private val felt = intArrayOf(load(R.raw.dice_felt_a), load(R.raw.dice_felt_b), load(R.raw.dice_felt_c))
    private val wood = intArrayOf(load(R.raw.dice_wood_a), load(R.raw.dice_wood_b), load(R.raw.dice_wood_c))
    private val clack = load(R.raw.dice_clack)
    private val grab = load(R.raw.dice_grab)
    private val random = Random()
    private val last = LongArray(18)
    private val hits = FloatArray(18)
    private val on get() = context.getSharedPreferences("room_accessibility", 0).getBoolean("sound", true)

    /** The dice rattle in the hand as they leave it. */
    fun toss() { if (on) pool.play(grab, .45f, .45f, 1, 0, .94f + random.nextFloat() * .12f) }

    /** Plays the knocks the world gathered this frame; returns the strongest (for the vibration). */
    fun play(world: DiceWorld, now: Long): Float {
        val top = world.takeHits(hits)
        if (!on) return top
        for (i in 0 until world.hits.size) {
            val v = hits[i]
            val kind = i % 3
            if (v < MIN[kind] || now - last[i] < 55_000_000L) continue
            last[i] = now
            val loud = (v / 9f).coerceIn(.08f, 1f)
            val (id, gain) = when (kind) {
                DiceWorld.FELT -> felt[random.nextInt(3)] to .75f
                DiceWorld.RIM -> wood[random.nextInt(3)] to .6f
                else -> clack to .5f
            }
            val pan = .5f + ((i / 3) % 3 - 1) * .15f
            val volume = gain * loud
            pool.play(id, volume * (1.2f - pan), volume * (.2f + pan), 1, 0, 1.08f - loud * .14f + random.nextFloat() * .08f)
        }
        return top
    }

    fun release() = pool.release()

    private companion object {
        /** Quietest knock worth a sound, per surface: the felt swallows the small ones. */
        val MIN = floatArrayOf(1.1f, .8f, .7f)
    }
}

@Composable
internal fun rememberDiceSounds(): DiceSounds {
    val context = LocalContext.current
    val sounds = remember(context) { DiceSounds(context) }
    DisposableEffect(sounds) { onDispose { sounds.release() } }
    return sounds
}

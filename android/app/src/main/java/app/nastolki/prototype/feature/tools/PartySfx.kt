package app.nastolki.prototype.feature.tools

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import app.nastolki.prototype.R
import java.util.concurrent.ConcurrentHashMap

/** Kenney "RPG Audio" (CC0) and our own felt/sand recordings for the party tools. */
internal enum class Sfx(val raw: Int) {
    CLICK(R.raw.case3d_click),   // brass lamp step, keypad
    KNOCK(R.raw.case3d_knock),   // wood on wood: the hourglass lands
    FELT(R.raw.party_dice_felt), // a die hits the felt
    CUP(R.raw.party_cup),        // dice shaken in the hand
    COINS(R.raw.party_coins),    // the lamp has chosen
    PAGE(R.raw.party_page),      // a page of the journal or a fresh score sheet
    CLOSE(R.raw.party_close),    // the party is written down
    SAND_END(R.raw.party_sand_end),
}

/** One small pool for a tool screen. Honors the «Звук» switch in the profile. */
internal class PartySfx(private val context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(5)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ready = ConcurrentHashMap.newKeySet<Int>()
    private val ids: Map<Sfx, Int>

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready.add(id) }
        ids = Sfx.entries.associateWith { pool.load(context, it.raw, 1) }
    }

    private val on get() = context.getSharedPreferences("room_accessibility", 0).getBoolean("sound", true)

    fun play(sfx: Sfx, volume: Float, rate: Float = 1f) {
        val id = ids.getValue(sfx)
        if (id in ready && on) pool.play(id, volume, volume, 1, 0, rate.coerceIn(.5f, 2f))
    }

    fun release() = pool.release()
}

@Composable
internal fun rememberPartySfx(): PartySfx {
    val context = LocalContext.current
    val sfx = remember(context) { PartySfx(context) }
    DisposableEffect(sfx) { onDispose { sfx.release() } }
    return sfx
}

/** Haptics by meaning; the richer constants appear on Android 11+ (the S24 has them). */
internal enum class Feel { TICK, KEY, CONFIRM, HEAVY }

internal fun View.feel(kind: Feel) {
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    performHapticFeedback(when (kind) {
        Feel.TICK -> HapticFeedbackConstants.CLOCK_TICK
        Feel.KEY -> HapticFeedbackConstants.KEYBOARD_TAP
        Feel.CONFIRM -> if (modern) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
        Feel.HEAVY -> HapticFeedbackConstants.LONG_PRESS
    })
}

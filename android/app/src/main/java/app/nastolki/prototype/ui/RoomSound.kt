package app.nastolki.prototype.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import app.nastolki.prototype.R
import java.util.concurrent.ConcurrentHashMap

/** Kenney "RPG Audio" (CC0) and our own felt/sand recordings: one small set for the whole room. */
internal enum class Sfx(val raw: Int) {
    SPINE(R.raw.ui_spine),       // a fingertip on a cardboard spine
    CARD(R.raw.ui_card),         // a catalogue card flicks over
    FOLDER(R.raw.ui_folder),     // the leather folder opens
    TOKEN(R.raw.ui_token),       // a brass token on the felt
    SLIDE(R.raw.case_slide),     // a drawer or a box slides
    SET_DOWN(R.raw.case_close),  // a box set down on the felt
    CLOTH(R.raw.case3d_cloth_soft), // a tray over the felt
    CLICK(R.raw.case3d_click),   // brass lamp step, keypad
    KNOCK(R.raw.case3d_knock),   // wood on wood: the hourglass lands
    FELT(R.raw.party_dice_felt), // a die hits the felt
    CUP(R.raw.party_cup),        // dice shaken in the hand
    COINS(R.raw.party_coins),    // the lamp has chosen
    PAGE(R.raw.party_page),      // a page of the journal or a fresh score sheet
    CLOSE(R.raw.party_close),    // the party is written down
    SAND_END(R.raw.party_sand_end),
}

/** One small pool. Honors the «Звук» switch in the profile. */
internal class RoomSfx(private val context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(6)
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

/** The room's shared pool, provided once at the top of the app. */
internal val LocalRoomSfx = staticCompositionLocalOf<RoomSfx?> { null }

@Composable
internal fun rememberRoomSfx(): RoomSfx {
    LocalRoomSfx.current?.let { return it }
    val context = LocalContext.current
    val sfx = remember(context) { RoomSfx(context) }
    DisposableEffect(sfx) { onDispose { sfx.release() } }
    return sfx
}

/** A tap that sounds and buzzes like the thing touched; use before the action in a click handler. */
@Composable
internal fun roomTap(sfx: Sfx = Sfx.CLICK, volume: Float = .2f, rate: Float = 1f, kind: Feel = Feel.TICK): () -> Unit {
    val sounds = rememberRoomSfx()
    val view = LocalView.current
    return remember(sounds, view, sfx, volume, rate, kind) { { sounds.play(sfx, volume, rate); view.feel(kind) } }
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

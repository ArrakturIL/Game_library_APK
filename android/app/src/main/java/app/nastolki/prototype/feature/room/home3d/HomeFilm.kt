package app.nastolki.prototype.feature.room.home3d

import android.util.Log
import android.content.Context
import app.nastolki.prototype.data.catalog.GameDocument
import org.json.JSONArray
import java.io.File
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlin.math.PI
import kotlin.math.cos

/** Driven by rendered frames, not emulator speed. Never installed unless debugging a film. */
internal object HomeFilm {
    @Volatile var on = false
    @Volatile var still = -1
    const val SCROLL = 5
    const val OPEN = 6

    // The fourth is a phone held in the hand, not lying on a desk. The last is a tremor away from the first: between
    // those two stills nothing may change but a hair's shift, or the shadows flicker on a real phone.
    private val marks = listOf(Offset.Zero, Offset(-.9f, 0f), Offset(.9f, 0f), Offset(0f, -.9f), Offset(.02f, -.02f))

    /** Injected with adb run-as only; no sample catalog or sample cover is shipped in the APK. */
    fun fixture(context: Context): List<GameDocument> {
        if (!on) return emptyList()
        return runCatching {
            val json = JSONArray(File(context.filesDir, "home-film-games.json").readText())
            (0 until json.length()).map { GameDocument.read(json.getJSONObject(it).toString()) }
        }.getOrDefault(emptyList())
    }

    val referenceObjects = setOf("Table", "Plaque", "Medal_0", "Drawer", "FindButton",
        "CaseEdge", "Meeple", "Hourglass", "Weight", "Age", "Cards", "Played", "Die")

    suspend fun run(readRendered: () -> Long, ready: () -> Boolean, setTilt: (Offset) -> Unit) {
        if (!on) return
        withTimeout(45_000) { while (!ready()) withFrameNanos { } }
        Log.i("HomeFilm", "fixture visible")
        val image = marks.getOrNull(still)
        if (still in SCROLL..OPEN) {
            // [HomeFilmScenes] acts once the room is shown; the software renderer needs seconds to settle.
            delay(25_000)
        } else if (image != null) {
            if (image != Offset.Zero) shown(image, readRendered, setTilt)
        } else {
            Log.i("HomeFilm", "start")
            for ((a, b) in marks.zipWithNext()) {
                for (step in 1..14) {
                    val t = ((1 - cos(PI * step / 14)) * .5).toFloat()
                    shown(a + (b - a) * t, readRendered, setTilt)
                }
            }
        }
        Log.i("HomeFilm", "done")
    }

    private suspend fun shown(pose: Offset, read: () -> Long, write: (Offset) -> Unit) {
        val before = read()
        write(pose)
        withTimeout(12_000) {
            while (read() <= before) withFrameNanos { }
        }
        repeat(2) { withFrameNanos { } }
    }
}

/** Debug film only: the shelves caught half a row on, or a game opened on the table. */
@Composable
internal fun HomeFilmScenes(games: List<GameDocument>, shelf: LazyListState, open: (GameDocument) -> Unit) {
    if (!HomeFilm.on) return
    val shown = LocalHomeRoom.current?.shown == true
    LaunchedEffect(shown, games.isNotEmpty()) {
        if (!shown || games.isEmpty()) return@LaunchedEffect
        delay(1_500)
        when (HomeFilm.still) {
            HomeFilm.SCROLL -> shelf.scrollToItem(1, (shelf.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0) * 45 / 100)
            HomeFilm.OPEN -> open(games.first())
        }
    }
}

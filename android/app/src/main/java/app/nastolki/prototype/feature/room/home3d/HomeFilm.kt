package app.nastolki.prototype.feature.room.home3d

import android.util.Log
import android.content.Context
import app.nastolki.prototype.data.catalog.GameDocument
import org.json.JSONArray
import java.io.File
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.withTimeout
import kotlin.math.PI
import kotlin.math.cos

/** Driven by rendered frames, not emulator speed. Never installed unless debugging a film. */
internal object HomeFilm {
    @Volatile var on = false
    @Volatile var still = -1
    @Volatile var cardsContactProbe: Boolean? = null

    private val marks = listOf(Offset.Zero, Offset(-.9f, 0f), Offset(.9f, 0f), Offset(0f, .9f), Offset.Zero)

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
        if (image != null) {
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

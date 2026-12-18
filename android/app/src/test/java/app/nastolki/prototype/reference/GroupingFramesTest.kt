package app.nastolki.prototype.reference

import android.provider.Settings
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.data.catalog.CatalogStore
import app.nastolki.prototype.data.catalog.GameDocument
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Кадры серий и дополнений для склейки «PWA | APK» (те же игры, что в сценарии PWA). Только с -Pnastolki.shots. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class GroupingFramesTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val dir = System.getProperty("nastolki.shots").orEmpty()

    @Test
    fun captureGroupingScreens() {
        assumeTrue("Grouping frames run only with -Pnastolki.shots", dir.isNotBlank())
        File(dir).mkdirs()
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        runBlocking { seed(CatalogStore.open(app)) }
        screen("g1-картотека-собрано") { compose.onNodeWithText("Картотека").performClick() }
        screen("g2-серия-раскрыта") {
            compose.onNodeWithText("Картотека").performClick()
            compose.onNodeWithText("Западное королевство").performClick()
        }
        screen("g3-сгруппировать") {
            compose.onNodeWithText("Картотека").performClick()
            compose.onNodeWithText(" · сгруппировать").performClick()
            compose.onNodeWithText("Агенты. Щит и меч").performClick()
        }
        screen("g4-андор-на-столе") { compose.onAllNodesWithContentDescription("Андор")[0].performClick() }
    }

    private fun screen(name: String, steps: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            runCatching(steps).onFailure { File(dir, "$name.error.txt").writeText(it.stackTraceToString()) }
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            captureScreenRoboImage("$dir/$name.png")
        }
    }

    private suspend fun seed(store: CatalogStore) {
        if (store.ownSnapshot().isNotEmpty()) return
        titles.forEachIndexed { i, (title, extra) ->
            val g = JSONObject().put("id", "g$i").put("title", title).put("source", "manual")
                .put("minPlayers", 1 + i % 3).put("maxPlayers", 4 + i % 4).put("minMinutes", 30 + i % 5 * 15).put("maxMinutes", 60 + i % 5 * 20)
                .put("minAge", 10).put("complexity", 2.5).put("categories", JSONArray(listOf("стратегия"))).put("barcodes", JSONArray())
                .put("createdAt", 1).put("updatedAt", 2)
            extra.forEach { (k, v) -> g.put(k, v) }
            store.acceptScanned(GameDocument.read(g.toString()))
        }
    }

    private companion object {
        const val WK = "Западное королевство"
        val titles = listOf(
            "Агенты. Щит и меч" to emptyMap(), "Андор" to emptyMap(),
            "Андор: Тёмный герой" to mapOf("expansionOf" to "g1"), "Андор: Путешествие на север" to mapOf("expansionOf" to "g1"),
            "Архитекторы Западного королевства" to mapOf("series" to WK), "Виконты Западного королевства" to mapOf("series" to WK),
            "Паладины Западного королевства" to mapOf("series" to WK), "Драконье королевство" to emptyMap(),
            "Запретная пустыня" to emptyMap(), "Игра престолов. Настольная игра (второе издание)" to emptyMap(),
            "Караганда" to emptyMap(), "Каркассон" to emptyMap(), "Колонизаторы" to emptyMap(), "Манчкин" to emptyMap(),
            "Немезида" to emptyMap(), "Пандемия" to emptyMap(), "Покорение Марса" to emptyMap(), "Сквозь века" to emptyMap(),
            "Цитадели" to emptyMap(), "Шакал" to emptyMap(), "Эволюция" to emptyMap(), "Cascadia" to emptyMap(),
            "Root" to emptyMap(), "Wingspan" to emptyMap(),
        )
    }
}

package app.nastolki.prototype.feature.room

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.getBoundsInRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.feature.shelves.CatalogIndex
import app.nastolki.prototype.feature.shelves.IndexGrouping
import app.nastolki.prototype.ui.RoomLayout
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Owner's notes on 0.1.41 (18.12): labels on the table and titles in the card index must show whole. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class TableLabelsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val shots = System.getProperty("nastolki.shots")?.takeIf(String::isNotBlank)

    private fun game(i: Int, title: String, complexity: String = "2.7", categories: String = "") =
        GameDocument.manual(title, "", 1, "t-$i").edit(GameFields(title = title, year = "2011", minPlayers = "1", maxPlayers = "5",
            minMinutes = "60", maxMinutes = "80", minAge = "12", complexity = complexity, categories = categories), 2)

    @Test fun tableShowsTheWholeComplexityAndOwner() {
        compose.runOnUiThread { compose.activity.setContent {
            BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF1F5A40))) {
                val layout = RoomLayout(maxWidth.value, maxHeight.value)
                TableTitle("Adventure Games. Квест-приключение: Туманное королевство", "2021", layout, "владелец: Пиява")
                TableStats(game(1, "Метро 2033. 2-е издание", "1.9", "Приключения, Карточные, Детективы, Кооперативные"), layout)
            }
        } }
        compose.onNodeWithText("лёгкая\nсложность").assertIsDisplayed()
        shots?.let { captureScreenRoboImage("$it/33-стол.png") }
    }

    @Test fun cardIndexKeepsLongTitles() {
        val titles = listOf("Агенты. Щит и меч", "Архитекторы Западного королевства", "Виконты Западного королевства",
            "Игра престолов. Настольная игра. Второе издание", "Паладины Западного королевства", "Андор")
        compose.runOnUiThread { compose.activity.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFFE9D3A4))) {
                CatalogIndex(titles.mapIndexed(::game), null, titles.size, rememberLazyListState(),
                    IndexGrouping(emptySet(), null, {}, {}), {}, {})
            }
        } }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        shots?.let { captureScreenRoboImage("$it/34-картотека.png") }
        val node = compose.onNodeWithText("Архитекторы Западного королевства").getBoundsInRoot()
        assertTrue(node.right > node.left)
    }
}

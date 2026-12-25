package app.nastolki.prototype.feature.shelves

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class CardDrawerTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val shots = System.getProperty("nastolki.shots")?.takeIf(String::isNotBlank)
    private val opened = mutableListOf<String>()

    private val titles = listOf("#ПроРисунки", "3 секрета", "7 Wonders", "7 Wonders Duel", "Агенты. Щит и меч", "Адмирал",
        "Алиби: Окровавленный килт", "Алиби: Роковой круиз", "Андор", "Архитекторы Западного королевства", "Атлантида") +
        "БВГДЗИКМНОПРСТФХЦЧШЭ".flatMap { c -> listOf("${c}амок", "${c}ита и другие истории", "${c}орона") } + listOf("Zombicide")

    private fun game(i: Int, title: String) = GameDocument.manual(title, "", 1, "t$i").let {
        if (title == "Адмирал") it else it.edit(GameFields(title = title, minPlayers = "2", maxPlayers = "4", minMinutes = "60", maxMinutes = "90"), 2)
    }

    private fun open(titles: List<String> = this.titles) {
        compose.runOnUiThread { compose.activity.setContent {
            CardDrawerWindow({}) {
                CatalogIndex(titles.mapIndexed(::game), null, titles.size, rememberLazyListState(),
                    IndexGrouping(titles.indices.map { "t$it" }.toSet(), null, {}, {}), { opened += it.title }, {}, Modifier.fillMaxSize())
            }
        } }
        settle()
    }

    private fun settle() { compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle() }
    private fun shot(name: String) { shots?.let { captureScreenRoboImage("$it/$name.png") } }

    @Test fun letterOnTheWallBringsItsCards() {
        open()
        shot("60-ящик")
        compose.onNodeWithText("Картотека").assertIsDisplayed()
        // «П» on the wall and on a tab, if that one is composed already.
        compose.onAllNodesWithText("П")[compose.onAllNodesWithText("П").fetchSemanticsNodes().lastIndex].performClick()
        settle()
        shot("61-ящик-буква-П")
        compose.onNodeWithText("Памок").assertIsDisplayed()
            // Only its top edge is free, the next card stands before the rest.
            .performTouchInput { click(Offset(centerX, 20.dp.toPx())) }
        assertEquals(listOf("Памок"), opened)
    }

    @Test fun lastCardComesOutFromBehindTheFront() {
        open()
        compose.onAllNodesWithText("A–Z")[0].performClick()
        settle()
        shot("62-ящик-конец")
        val front = compose.onNodeWithText("Картотека").getBoundsInRoot().top
        val last = compose.onNodeWithText("Zombicide").assertIsDisplayed().getBoundsInRoot()
        assertTrue("${last.bottom} is above $front", last.bottom < front - 40.dp)
    }

    @Test fun shortIndexHasNoAlphabet() {
        open(listOf("Андор", "Каркассон"))
        shot("63-ящик-мало-игр")
        compose.onNodeWithText("Каркассон").assertIsDisplayed()
        assertEquals(1, compose.onAllNodesWithText("К").fetchSemanticsNodes().size)
    }

    @Test fun emptyDrawer() {
        open(emptyList())
        shot("64-ящик-пустой")
        compose.onNodeWithText("Пока пусто").assertIsDisplayed()
    }

    @Test @Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
    fun smallPhoneKeepsTheWholeAlphabet() {
        open()
        shot("65-ящик-малый-экран")
        val front = compose.onNodeWithText("Картотека").getBoundsInRoot().top
        val z = compose.onAllNodesWithText("A–Z")[0].assertIsDisplayed().getBoundsInRoot()
        assertTrue(z.bottom < front)
        compose.onNodeWithText("сгруппировать").performClick()
        settle()
        shot("66-ящик-сборка")
        compose.onNodeWithText("готово").assertIsDisplayed()
    }

    @Test fun everythingIsNarrowerAtTheBack() {
        assertEquals(1f, DrawerShape.shrink(1f), 1e-4f)
        assertEquals(DrawerShape.FAR, DrawerShape.shrink(-1f), 1e-4f)
        assertTrue(DrawerShape.FAR in .85f..<.97f)
    }
}

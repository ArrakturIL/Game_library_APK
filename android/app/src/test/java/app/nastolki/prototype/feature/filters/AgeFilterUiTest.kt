package app.nastolki.prototype.feature.filters

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.CatalogStore
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class AgeFilterUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun tappingAgeOpensTheYoungestPlayerTray() {
        assertEquals(R.drawable.room_tile, FilterKind.AGE.art)
        compose.onNodeWithText("+").assertDoesNotExist()
        compose.onNodeWithText("Младшему игроку").assertDoesNotExist()
        compose.onNodeWithContentDescription("возраст", useUnmergedTree = true)
            .assertIsDisplayed()
            .performTouchInput { click() }

        compose.onNodeWithText("Младшему игроку").assertIsDisplayed()
    }

    @Test
    fun repeatedTouchOnTheOpeningFilterDoesNotDismissTheTray() {
        touchDescription("возраст")
        compose.onNodeWithText("Младшему игроку").assertIsDisplayed()
        touchDescription("возраст")
        compose.onNodeWithText("Младшему игроку").assertIsDisplayed()

        compose.onRoot().performTouchInput { click(Offset(center.x, height * .18f)) }
        compose.onNodeWithText("Младшему игроку").assertDoesNotExist()

        touchDescription("возраст")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Младшему игроку").assertDoesNotExist()

        touchDescription("возраст")
        touchText("готово")
        compose.onNodeWithText("Младшему игроку").assertDoesNotExist()
    }

    @Test
    fun filterReopensAfterCreateRestartDeleteAndRefill() {
        val draft = "RoomSmoke42"
        awaitText("Полки пока пусты.")
        touchText("Добавить")
        compose.onNodeWithText("Вручную").performScrollTo().performTouchInput { click() }
        compose.onNodeWithContentDescription("Поле: Название", useUnmergedTree = true)
            .performTextInput(draft)
        touchText("Поставить на полку")
        awaitDescription(draft)

        compose.activityRule.scenario.recreate()
        awaitDescription(draft)
        touchDescription(draft)
        awaitText("На полку")
        touchDescription("Править игру")
        compose.onNodeWithText("Убрать из библиотеки").performScrollTo().performTouchInput { click() }
        awaitText("Точно убрать? Нажми ещё раз")
        touchText("Точно убрать? Нажми ещё раз")
        awaitText("Полки пока пусты.")

        // Seed the catalog without any network calls, as in the old device run.
        val games = JSONArray()
        repeat(43) { index ->
            games.put(JSONObject().put("title", "Пробная игра " + (index + 1).toString().padStart(2, '0'))
                .put("minAge", listOf(8, 10, 12)[index % 3]))
        }
        val store = CatalogStore.open(compose.activity.applicationContext)
        runBlocking { store.importLibrary(games.toString()) }
        compose.activityRule.scenario.recreate()
        awaitDescription("Пробная игра 01")

        for (age in listOf("8+", "10+", "12+")) {
            touchDescription("возраст")
            compose.onNodeWithText("Младшему игроку").assertIsDisplayed()
            touchText(age)
            compose.onNodeWithText("Младшему игроку").assertDoesNotExist()
            compose.onNodeWithText("с ${age.removeSuffix("+")} лет").assertIsDisplayed()
        }
        touchText("сбросить")
        compose.onNodeWithText("возраст").assertIsDisplayed()
        compose.onNodeWithText("+").assertDoesNotExist()
    }

    private fun touchText(text: String) = compose.onNodeWithText(text).performTouchInput { click() }

    private fun touchDescription(text: String) =
        compose.onNodeWithContentDescription(text, useUnmergedTree = true).performTouchInput { click() }

    private fun awaitText(text: String) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitDescription(text: String) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasContentDescription(text), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }
}

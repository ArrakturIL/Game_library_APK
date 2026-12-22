package app.nastolki.prototype.feature.tools

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.data.party.PartyPlay
import app.nastolki.prototype.data.party.PartySeat
import app.nastolki.prototype.ui.LocalPassage
import app.nastolki.prototype.ui.Passage
import app.nastolki.prototype.ui.Passing
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The journal opens as a book, its parts turn as pages, and a closed screen stays until it is out of sight. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class JournalBookTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val dir = System.getProperty("nastolki.shots").orEmpty()
    private var tab by mutableIntStateOf(0)
    private val plays = listOf("Ужас Аркхэма. Карточная игра", "Серп", "Крылья", "Каркассон", "Время приключений. Карточные войны", "Азул").mapIndexed { i, title ->
        PartyPlay("p$i", null, title, System.currentTimeMillis() - i * 86_400_000L * 3, 95 + i, listOf(PartySeat("a", "Артур", "#B3261E", 74.0, i % 2 == 0),
            PartySeat("b", "Аня", "#2E6B3A", 61.0, i % 2 == 1)), null)
    }

    private fun show(passage: Passage) = compose.runOnUiThread { compose.activity.setContent {
        Box(Modifier.fillMaxSize().background(Color(0xFF274F38))) { CompositionLocalProvider(LocalPassage provides passage) {
            JournalSpread("Журнал партий", listOf("Партии", "Игроки", "Игры"), tab, { tab = it }, Rect(70f, 920f, 350f, 1200f), {},
                { PartyPlaque("Записать партию", app.nastolki.prototype.R.drawable.room_quill) {} }) { page ->
                if (page == 0) androidx.compose.foundation.layout.Column { PlaysPage(plays, null, {}) {} } else PartyText("страница $page", 20, color = partyInk)
            }
        } }
    } }

    @Test fun chosenPartIsTurnedTo() {
        show(Passage(1f))
        compose.onNodeWithText("Серп").assertIsDisplayed()
        compose.onNodeWithText("Игры").performClick()
        compose.onNodeWithText("страница 2").assertIsDisplayed()
        compose.onAllNodesWithText("Серп").assertCountEquals(0)
        compose.onNodeWithText("Партии").performClick()
        compose.onNodeWithText("Серп").assertIsDisplayed()
        compose.onAllNodesWithText("страница 2").assertCountEquals(0)
    }

    @Test fun aSecondTapDuringTheTurnWins() {
        show(Passage(1f))
        compose.onNodeWithText("Серп").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Игроки").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Игры").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("страница 2").assertIsDisplayed()
        compose.onAllNodesWithText("страница 1").assertCountEquals(0)
    }

    @Test fun aClosedScreenLeavesSlowlyAndCanComeBack() {
        var open by mutableStateOf<String?>(null)
        fun put(next: String?) = compose.runOnUiThread { open = next; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
        compose.runOnUiThread { compose.activity.setContent { Passing(open) { PartyText(it, 20) } } }
        put("лист")
        compose.onNodeWithText("лист").assertExists()
        compose.mainClock.autoAdvance = false
        put(null)
        compose.mainClock.advanceTimeBy(150)
        compose.onNodeWithText("лист").assertExists()
        put("лист")
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("лист").assertExists()
        put(null)
        compose.mainClock.advanceTimeBy(1_000)
        compose.onAllNodesWithText("лист").assertCountEquals(0)
    }

    @Test fun theCaseIsThereAgainWhileTheJournalStillCloses() {
        compose.runOnUiThread { compose.activity.setContent { PlayRoom(emptyList()) {} } }
        compose.onNodeWithContentDescription("Журнал").performClick()
        compose.onNodeWithText("Партии").assertIsDisplayed()
        compose.onAllNodesWithText("Инструментарий").assertCountEquals(0)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Закрыть инструментарий").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Партии").assertExists()
        compose.onNodeWithText("Инструментарий").assertExists()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onAllNodesWithText("Партии").assertCountEquals(0)
    }

    @Test fun captureOpeningBook() {
        assumeTrue("Frames run only with -Pnastolki.shots", dir.isNotBlank())
        File(dir).mkdirs()
        val passage = Passage(0f)
        show(passage)
        listOf(0f, .2f, .4f, .5f, .58f, .72f, .85f, 1f).forEachIndexed { i, at ->
            compose.runOnUiThread { runBlocking { passage.at.snapTo(at) } }
            compose.waitForIdle()
            captureScreenRoboImage("$dir/27-журнал-$i.png")
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Игроки").performClick()
        compose.mainClock.advanceTimeBy(480)
        captureScreenRoboImage("$dir/27-журнал-листает.png")
    }
}

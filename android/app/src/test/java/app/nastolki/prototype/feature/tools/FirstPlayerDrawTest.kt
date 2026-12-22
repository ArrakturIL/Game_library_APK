package app.nastolki.prototype.feature.tools

import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Owner on S24 (12.12): «Кто первый не работает». Players lift their fingers as soon as the lamp starts; that
 * used to cancel the draw half-way. The lamp must finish and name the first player anyway.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class FirstPlayerDrawTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun drawFinishesWhenFingersLiftDuringTheSpin() {
        compose.runOnUiThread { compose.activity.setContent { FirstPlayerTool {} } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { down(0, Offset(width * .3f, height * .5f)) }
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().performTouchInput { down(1, Offset(width * .7f, height * .5f)) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(1150)
        shot("20b-кто-первый-отсчёт")
        compose.mainClock.advanceTimeBy(1450)
        compose.onNodeWithText("Лампа выбирает…").assertExists()
        compose.onRoot().performTouchInput { up(0); up(1) }
        compose.mainClock.advanceTimeBy(8000)
        compose.onNodeWithText("Коснись сукна — разыграть заново").assertExists()
        shot("20c-кто-первый-выбор")
    }

    /** The whole draw frame by frame, to see how it moves; screens job only. */
    @Test
    @Config(sdk = [35], qualifiers = "w412dp-h915dp-hdpi")
    fun film() {
        if (System.getProperty("nastolki.shots").isNullOrBlank()) return
        compose.runOnUiThread { compose.activity.setContent { FirstPlayerTool {} } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        listOf(.25f to .42f, .72f to .38f, .5f to .62f).forEachIndexed { i, (x, y) ->
            compose.onRoot().performTouchInput { down(i, Offset(width * x, height * y)) }
            for (k in 0..2) { compose.mainClock.advanceTimeBy(48); if (i == 0) shot("20f-бросок-$k") }
        }
        compose.mainClock.advanceTimeBy(2100)
        for (k in 0 until 26) { compose.mainClock.advanceTimeBy(240); shot("20g-лампа-%02d".format(k)) }
    }

    /** Frames for the PWA | APK check, only in the screens job. */
    private fun shot(name: String) {
        val dir = System.getProperty("nastolki.shots").orEmpty()
        if (dir.isBlank()) return
        java.io.File(dir).mkdirs()
        com.github.takahirom.roborazzi.captureScreenRoboImage("$dir/$name.png")
    }
}

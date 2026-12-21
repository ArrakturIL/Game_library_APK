package app.nastolki.prototype.feature.room.home3d

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class HomeStageUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** The scene enlarges the cabinet by itself: a rect measured through the Compose layer would be moved twice. */
    @Test fun artworkKeepsItsRestingPlaceWhileTheRoomIsEnlarged() {
        val room = HomeRoomState().apply { surface = RoomRect(0f, 0f, 720f, 1600f) }
        val progress = mutableStateOf(0f)
        var onScreen = Offset.Zero
        compose.runOnUiThread {
            compose.activity.setContent {
                CompositionLocalProvider(LocalHomeRoom provides room) {
                    Box(Modifier.fillMaxSize().padding(top = 24.dp)) {
                        HomeStageBox({ scaleX = 1f + progress.value; scaleY = scaleX; translationY = 100f * progress.value }) {
                            Box(Modifier.offset(30.dp, 40.dp).size(48.dp)
                                .onGloballyPositioned { onScreen = it.positionInRoot() }
                                .homeObject("FindButton", .40f, .08f))
                        }
                    }
                }
            }
        }
        fun rect() = compose.runOnIdle { room.frame().single { it.node == "FindButton" }.rect }
        val rest = rect()
        val restOnScreen = compose.runOnIdle { onScreen }
        assertEquals(restOnScreen.x, rest.left, .01f)
        compose.runOnIdle { progress.value = 1f }
        assertEquals(rest, rect())
        assertNotEquals(restOnScreen, compose.runOnIdle { onScreen })
        compose.runOnIdle { progress.value = .5f }
        assertEquals(rest, rect())
    }
}

package app.nastolki.prototype.feature.room.home3d

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.MainActivity
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class HomeRegistrationUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun stationaryRoomArtRegistersItsFirstLayoutWithoutATilt() {
        val room = HomeRoomState().apply { surface = RoomRect(0f, 0f, 720f, 1560f) }
        compose.runOnUiThread {
            compose.activity.setContent {
                CompositionLocalProvider(LocalHomeRoom provides room) {
                    Box(Modifier.size(48.dp).homeObject("FindButton", .40f, .08f))
                }
            }
        }
        compose.runOnIdle {
            assertEquals(listOf("Wall", "FindButton"), room.frame().map(HomeDraw::node))
        }
    }
}

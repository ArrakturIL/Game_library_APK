package app.nastolki.prototype.reference

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.R
import app.nastolki.prototype.feature.tools.DiceView
import app.nastolki.prototype.feature.tools.DiceWorld
import app.nastolki.prototype.feature.tools.PartyArt
import app.nastolki.prototype.feature.tools.SandFrame
import app.nastolki.prototype.feature.tools.SandRenderer
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Sand in the hourglass at rest, running and while turning over; CI "screens" job only. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h400dp-mdpi")
class SandFramesTest {
    private val dir = System.getProperty("nastolki.shots").orEmpty()

    @Test
    fun captureSand() {
        assumeTrue(dir.isNotBlank())
        val frames = listOf(
            SandFrame(0f, false, false, 0f, 1f), SandFrame(.7f, false, true, 0f, 1f), SandFrame(.3f, false, true, 0f, 1f),
            SandFrame(.3f, false, false, 40f, 1f), SandFrame(.3f, false, false, 90f, 1f), SandFrame(.3f, false, false, 140f, 1f),
            SandFrame(.7f, true, true, 180f, .3f), SandFrame(.7f, true, true, 180f, 1f),
        )
        captureRoboImage("$dir/25-песок.png") {
            val context = LocalContext.current
            val sand = remember { SandRenderer(context.resources) }
            Row(Modifier.background(Color(0xFF1F5A40))) {
                frames.forEach { frame ->
                    repeat(40) { sand.step(1f / 60, frame) }
                    Box(Modifier.size(110.dp, 224.dp).graphicsLayer { rotationZ = frame.angle }) {
                        PartyArt(R.drawable.play_hourglass_empty, Modifier.size(110.dp, 224.dp), ContentScale.FillBounds)
                        Canvas(Modifier.size(110.dp, 224.dp)) { sand.draw(this, frame) }
                    }
                }
            }
        }
    }

    @Test
    fun captureDice() {
        assumeTrue(dir.isNotBlank())
        val world = DiceWorld().apply { setCount(5); layOut() }
        val view = DiceView()
        var done = 0
        listOf(0, 18, 40, 400).forEachIndexed { i, steps ->
            if (i == 1) world.throwDice(5)
            repeat(steps - done) { world.step(1f / 60) }
            done = steps
            captureRoboImage("$dir/26-кубики-$i.png") {
                Canvas(Modifier.size(412.dp, 400.dp).background(Color(0xFF1F5A40))) {
                    view.resize(world, size.width, size.height)
                    view.draw(this, world)
                }
            }
        }
    }
}

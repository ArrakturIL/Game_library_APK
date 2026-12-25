package app.nastolki.prototype.reference

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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
import app.nastolki.prototype.feature.tools.DiceStyle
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
        // One glass, as on the phone: running at 70 %, turned over mid-run, sand pouring while it turns, then running on.
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val sand = SandRenderer(context.resources)
        val glass = BitmapFactory.decodeResource(context.resources, R.drawable.play_hourglass_empty)
        val w = 242; val h = 448
        val strip = Bitmap.createBitmap(w * 8, h, Bitmap.Config.ARGB_8888)
        val out = android.graphics.Canvas(strip).apply { drawColor(0xFF1F5A40.toInt()) }
        val shots = listOf(
            Triple(SandFrame(.7f, false, true, 0f, 1f), 1, 0), Triple(SandFrame(.55f, false, true, 0f, 1f), 400, 1),
            Triple(SandFrame(.55f, false, false, 45f, 1f), 12, 2), Triple(SandFrame(.55f, false, false, 90f, 1f), 12, 3),
            Triple(SandFrame(.55f, false, false, 135f, 1f), 12, 4), Triple(SandFrame(.45f, true, true, 180f, 1f), 10, 5),
            Triple(SandFrame(.4f, true, true, 180f, 1f), 300, 6), Triple(SandFrame(.1f, true, true, 180f, 1f), 900, 7),
        )
        for ((frame, steps, at) in shots) {
            repeat(steps) { sand.step(1f / 60, frame) }
            val one = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(one)
            c.drawBitmap(glass, null, android.graphics.Rect(0, 0, w, h), null)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(c), Size(w.toFloat(), h.toFloat())) {
                sand.draw(this, frame)
            }
            out.save(); out.rotate(frame.angle, at * w + w / 2f, h / 2f); out.drawBitmap(one, at * w.toFloat(), 0f, null); out.restore()
        }
        java.io.File(dir).mkdirs()
        java.io.File(dir, "25-песок.png").outputStream().use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The same sand as the phone draws it, with the shader: at rest, running, half-way through a turn, nearly out. */
    @Test
    @Config(sdk = [35], qualifiers = "w440dp-h440dp-xxhdpi")
    fun captureSandBody() {
        assumeTrue(dir.isNotBlank())
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val sand = SandRenderer(context.resources)
        // One minute: a second in, half-way, being turned over, nearly out.
        val shots = listOf(Triple(0f, .98f, 60), Triple(0f, .5f, 1700), Triple(60f, .5f, 14), Triple(180f, .12f, 1400), Triple(180f, 0f, 400))
        var top = 1f
        shots.forEachIndexed { at, (angle, until, steps) ->
            val from = if (angle == 180f && at == 3) .5f else top
            var frame = SandFrame(from, angle == 180f, true, angle, 1f)
            for (k in 1..steps) {
                top = from + (until - from) * k / steps
                frame = SandFrame(top, angle == 180f, angle % 180f == 0f, angle, 1f)
                sand.step(1f / 60, frame)
            }
            captureRoboImage("$dir/25b-песок-$at.png") {
                androidx.compose.foundation.layout.Box(Modifier.size(440.dp).background(Color(0xFF1F5A40)), androidx.compose.ui.Alignment.Center) {
                    androidx.compose.foundation.layout.Box(Modifier.size(238.dp, 440.dp).graphicsLayer { rotationZ = frame.angle }) {
                        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.play_hourglass_empty), null,
                            Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                        Canvas(Modifier.matchParentSize()) { sand.draw(this, frame) }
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

    @Test
    fun captureDiceStyles() {
        assumeTrue(dir.isNotBlank())
        val w = 1440; val h = 1240
        DiceStyle.entries.forEachIndexed { k, style ->
            val world = DiceWorld(java.security.SecureRandom.getInstance("SHA1PRNG").apply { setSeed(7L + k) }).apply { setCount(3); layOut() }
            val view = DiceView(style)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            c.drawColor(0xFF1F5A40.toInt())
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(c), Size(w.toFloat(), h.toFloat())) {
                view.resize(world, size.width, size.height)
                view.draw(this, world)
            }
            java.io.File(dir).mkdirs()
            java.io.File(dir, "26b-кубики-${style.name.lowercase()}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

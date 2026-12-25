package app.nastolki.prototype.feature.room.home3d

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomePrintTest {
    private val gold = 0xF6D58E

    @Test fun solidInkKeepsItsColourAndClearPixelsTakeTheirNeighbours() {
        val px = printPixels(intArrayOf(0, 0xFF000000.toInt() or gold, 0, 0), 4, 1)
        assertEquals(0xFF000000.toInt() or gold, px[1])
        assertEquals(gold, px[0])
        assertEquals(gold, px[2])
        assertEquals(0, px[3])
    }

    /** Half-covered ink over its background must come out as Compose mixed it, though the scene mixes linear light. */
    @Test fun softEdgesLookTheSameAsOnTheScreen() {
        fun mixed(ink: Int, back: Double): Double {
            val a = (printPixels(intArrayOf(0x80000000.toInt() or ink), 1, 1)[0] ushr 24) / 255.0
            val c = (ink and 255) / 255.0
            return Math.pow(a * Math.pow(c, 2.2) + (1 - a) * Math.pow(back, 2.2), 1 / 2.2)
        }
        assertEquals(.5 * 1.0 + .5 * .1, mixed(0xFFFFFF, .1), .06)
        assertEquals(.5 * .6, mixed(0x000000, .6), .02)
    }

    private fun room(vararg draws: HomeDraw) = HomeRoomState().apply {
        surface = RoomRect(0f, 0f, 824f, 1830f)
        draws.forEach { put(it.node, listOf(it)) }
    }

    private fun print(on: String, z: Float = .1f) =
        HomeDraw("Print_0", RoomRect(300f, 1300f, 40f, 40f), z, .01f, on = on)

    @Test fun wordsStandAtTheDepthOfTheirObject() {
        val table = HomeDraw("Table", RoomRect(0f, 1200f, 824f, 380f), .48f, TABLE_DEPTH, lit = true)
        val medal = HomeDraw("Played", RoomRect(290f, 1290f, 60f, 60f), .60f, .125f, lit = true)
        val frame = room(table, medal, print("Played")).frame().associateBy(HomeDraw::node)
        assertEquals(frame.getValue("Played").z, frame.getValue("Print_0").z, 1e-5f)
    }

    @Test fun wordsWithoutAnObjectKeepTheirOwnDepth() {
        assertEquals(.27f, room(print("", .27f)).frame().single { it.node == "Print_0" }.z, 1e-5f)
    }

    @Test fun printsAreHandedOutOnceAndComeBack() {
        val room = HomeRoomState()
        val all = List(HOME_PRINTS) { room.takePrint() }
        assertEquals(HOME_PRINTS, all.toSet().size)
        assertNull(room.takePrint())
        room.freePrint(7)
        assertEquals(7, room.takePrint())
    }

    @Test fun bakedBoxComesBackFromTheDisk() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val spec = HomeChestSpec("Каркассон", 0x112233, "", false, 24, 64, 2f, 0f)
        assertNull(ChestDisk.read(context, spec))
        fun plain(color: Int) = Bitmap.createBitmap(24, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        ChestDisk.write(context, spec, ChestFinish(plain(0xFF604020.toInt()), plain(0x80FFD070.toInt())))
        val back = ChestDisk.read(context, spec)
        assertNotNull(back)
        assertEquals(24, back!!.front.width)
        assertNotNull(back.label)
        assertTrue(back.label!!.hasAlpha())
        assertNull(ChestDisk.read(context, spec.copy(title = "Другая")))
        assertFalse(back.front.sameAs(back.label))
    }
}

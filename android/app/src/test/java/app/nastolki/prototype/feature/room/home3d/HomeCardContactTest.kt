package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HomeCardContactTest {
    @Test
    fun contactSpansFootprintButStaysOnFelt() {
        val p = HomeProjection(390f, 844f)
        val table = HomeDraw("Table", RoomRect(-85f, 536f, 560f, 191.2f), .48f, .42f)
        val cards = seatHomeCards(p, table, HomeDraw("Cards", RoomRect(201f, 580f, 34f, 29f), .60f, .125f))
        val model = checkNotNull(homeContactMatrix(p, table, cards))
        val nearZ = table.z - .075f * table.depth
        val farZ = table.z - .951f * table.depth
        val nearY = p.unproject(table.rect.centerX, table.rect.centerY + .12f * table.rect.height, table.z).y
        val farY = p.unproject(table.rect.centerX, table.rect.centerY - .419f * table.rect.height, table.z).y
        val rise = (farY - nearY) / (nearZ - farZ)
        for (side in listOf(-.5f, .5f)) {
            val y = model[13] + side * model[5]
            val z = model[14] + side * model[6]
            assertEquals(nearY + rise * (nearZ - z) + HOME_CONTACT_LIFT, y, .0001f)
        }
        val left = p.unproject(cards.rect.left, cards.rect.top, cards.z).x
        val right = p.unproject(cards.rect.right, cards.rect.top, cards.z).x
        assertEquals((right + left) * .5f, model[12], .0001f)
        assertTrue(model[0] > right - left)
        assertTrue(model[6] < 0f && model[5] > 0f)
    }
    @Test
    fun contactsOnAllPropsUseOneBoundedFeltPlane() {
        val p = HomeProjection(390f, 844f)
        val table = HomeDraw("Table", RoomRect(-85f, 536f, 560f, 191.2f), .48f, .42f)
        val draw = HomeDraw("Die", RoomRect(300f, 584f, 28f, 29f), .42f, .15f)
        for (node in listOf("Age", "Played", "Owner", "Die", "Meeple", "Hourglass", "Weight", "Cards")) {
            val matrix = checkNotNull(homeContactMatrix(p, table, draw.copy(node = node)))
            assertTrue(matrix.all { it.isFinite() })
            assertTrue(matrix[5] > 0f && matrix[6] < 0f)
            assertTrue(matrix[14] < draw.z && matrix[14] > draw.z - draw.depth)
        }
        assertNull(homeContactMatrix(p, table, draw.copy(angle = .8f)))
        assertNotNull(homeContactMatrix(p, table, draw.copy(angle = -(6f * Math.PI.toFloat()))))
        assertNull(homeContactMatrix(p, table, draw.copy(node = "Plaque")))
    }
}

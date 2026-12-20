package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWeightPlacementTest {
    @Test fun weightTouchesFeltAndKeepsAnAttachedHitTargetAtThreeAndFourRows() {
        for ((width, height) in listOf(412f to 915f, 393f to 659f)) {
            val layout = RoomLayout(width, height)
            val project = HomeProjection(width, height)
            val table = HomeDraw("Table", layout.table, .48f, .42f)
            for (compact in listOf(false, true)) {
                val u = layout.unit
                val artHeight = if (compact) 34f else 40f
                val hit = RoomRect(119f * u, layout.felt.bottom - 58f * u,
                    (if (compact) 42f else 50f) * u, 58f * u)
                val art = hit.copy(left = hit.left + 1.5f * u, width = hit.width - 3f * u, height = artHeight * u)
                val draw = HomeDraw("Weight", homeArtBounds("Weight", art), .60f, .125f)
                assertTrue(homeWeightClearance(project, table, draw) > .08f)
                val seated = seatHomeWeight(project, table, draw)
                assertEquals(0f, homeWeightClearance(project, table, seated), .0001f)
                assertTrue(seated.z < draw.z)
                val visible = project.unproject(seated.rect.centerX, seated.rect.centerY, seated.z)
                for (tilt in listOf(HomeTilt(), HomeTilt(-.9f, 0f), HomeTilt(.9f, 0f), HomeTilt(0f, -.9f))) {
                    val at = project.project(visible, tilt)
                    assertTrue(project.pickable(hit, seated.z, tilt, at))
                    assertTrue(!project.pickable(hit, seated.z, tilt, at.copy(x = at.x + 70f)))
                }
            }
        }
    }
}

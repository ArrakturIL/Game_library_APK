package app.nastolki.prototype.feature.room.home3d

import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMedalPlacementTest {
    @Test fun eachTableMedalKeepsItsTapAndOverlayInsideTheTiltedTarget() {
        for ((width, height) in listOf(412f to 915f, 393f to 659f)) {
            val layout = RoomLayout(width, height)
            val p = HomeProjection(width, height)
            val table = HomeDraw("Table", layout.table, .48f, .42f)
            for ((label, left, size) in listOf(
                Triple("Played", .70f, 40f),
                Triple("Played", .65f, 34f),
                Triple("Owner", .79f, 34f),
            )) {
                val u = layout.unit
                val hit = RoomRect(layout.felt.left + layout.felt.width * left,
                    layout.felt.bottom - 58f * u, (size + 10f) * u, 58f * u)
                val image = RoomRect(hit.left + 1.5f * u, hit.bottom - (17f + size) * u,
                    hit.width - 3f * u, size * u)
                val medal = seatHomeMedal(p, table, HomeDraw(label, homeArtBounds(label, image), .60f, .125f))
                assertTrue(medal.z < .60f)
                val visibleCenter = p.unproject(medal.rect.centerX, medal.rect.centerY, medal.z)
                for (tilt in listOf(HomeTilt(), HomeTilt(-.9f, 0f), HomeTilt(.9f, 0f), HomeTilt(0f, -.9f))) {
                    val display = p.project(visibleCenter, tilt)
                    assertTrue(p.pickable(hit, medal.z, tilt, display))
                    assertTrue(!p.pickable(hit, medal.z, tilt, display.copy(y = display.y - 80f)))
                }
            }
        }
    }
}

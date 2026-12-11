package app.nastolki.prototype.feature.room

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomCameraTest {
    @Test
    fun roomsRestFlatAtOppositeEndsOfTheTurn() {
        val rest = CameraPose(0f, 0f, 1f, 1f)
        assertEquals(rest, roomCameraPose(0f, tools = false))
        assertEquals(rest, roomCameraPose(1f, tools = true))
        assertEquals(0f, roomCameraPose(0f, tools = true).opacity, .0001f)
        assertEquals(0f, roomCameraPose(1f, tools = false).opacity, .0001f)
    }

    @Test
    fun duringTheTurnTheRoomsMoveInOppositeDirectionsWithoutShrinking() {
        val library = roomCameraPose(.5f, tools = false)
        val tools = roomCameraPose(.5f, tools = true)
        assertTrue(library.yaw > 0f && tools.yaw < 0f)
        assertTrue(library.shift < 0f && tools.shift > 0f)
        assertTrue(library.zoom > 1f && tools.zoom > 1f)
        assertTrue(tools.opacity > 0f && tools.opacity < 1f)
    }
}

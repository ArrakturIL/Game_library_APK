package app.nastolki.prototype.feature.room

import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.feature.room.home3d.homeObject
import app.nastolki.prototype.feature.room.home3d.homePrint
import app.nastolki.prototype.feature.shelves.LocalShelfMarks
import app.nastolki.prototype.ui.PlayedPill
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomRect
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomPlace

/** A box on its way from the shelf to the table, or lying there. */
internal data class Flight(val id: String, val source: RoomRect, val game: GameDocument, val spine: Bitmap)

internal class OpenedLinks(val dlc: List<GameDocument>, val base: GameDocument?)

internal class OpenedActs(
    val close: () -> Unit, val select: (GameDocument) -> Unit, val info: (GameDocument) -> Unit, val edit: (GameDocument) -> Unit,
    val play: (GameDocument) -> Unit, val played: (GameDocument) -> Unit, val roll: () -> Unit, val like: (GameDocument) -> Unit,
)

/** The game taken off the shelf: its box, what is known about it and what can be done with it. */
@Composable
internal fun OpenedGame(
    flight: Flight, game: GameDocument, layout: RoomLayout, progress: () -> Float, arrived: Boolean, links: OpenedLinks,
    own: Boolean, liked: Boolean, canRoll: Boolean, acts: OpenedActs,
) {
    if (arrived) {
        Box(Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Вернуть коробку на полку") { acts.close() })
    }
    FlyingBox(game, flight.source, flight.spine, layout, progress)
    if (arrived) FadeIn(progress) {
        val fields = game.fields()
        val mid = layout.selectedMid
        val u = layout.unit
        TableTitle(game.title, fields.year, layout, LocalShelfMarks.current.owners[game.id])
        TableStats(game, layout)
        TableDlc(links.dlc, links.base, layout, acts.select)
        if (fields.note.isNotBlank()) TableNote(fields.note, layout) { acts.info(game) }
        TableAction(if (liked) "Убрать из любимых" else "В любимые", "heart",
            Modifier.roomPlace(layout.rect(330f, 94f + mid, 46f, 46f)), { acts.like(game) }, active = liked)
        if (own) TableAction("Править игру", "edit", Modifier.roomPlace(layout.rect(330f, 150f + mid, 46f, 46f)), { acts.edit(game) })
        if (fields.note.isBlank()) Column(Modifier.roomPlace(layout.rect(12f, 146f + mid, 62f, 72f))
            .paperPress(label = "Играем: блокнот счёта") { acts.play(game) },
            horizontalAlignment = Alignment.CenterHorizontally) {
            RoomArt(R.drawable.room_quill, Modifier.size((50 * u).dp).homeObject("Quill", OPENED_Z, .04f, arrives = true))
            Text("играем", Modifier.homePrint(OPENED_Z, arrives = true), style = roomCaption.copy(fontSize = (16 * u).sp, fontFamily = roomHand))
        }
        // Captures an upward flick on the physical box without making the background or tools drag targets.
        Box(Modifier.roomPlace(layout.openBox).pointerInput(game.id) {
            var moved = 0f
            detectVerticalDragGestures(onDragStart = { moved = 0f }, onDragEnd = { if (moved < -42.dp.toPx()) acts.close() }) { change, drag ->
                moved += drag
                change.consume()
            }
        })
        Row(Modifier.roomPlace(layout.tools), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            RoomNavControl("На полку", "back", u, action = acts.close)
            if (own) PlayedPill(fields.played == "yes", u, { acts.played(game) },
                Modifier.padding(bottom = (14 * u).dp).width((176 * u).dp).height((59 * u).dp),
                Modifier.homeObject("FindButton", .40f, .080f, lit = true, arrives = true), Modifier.homePrint(.40f, arrives = true))
            RoomNavControl("Ещё раз", "die", u, enabled = canRoll, action = acts.roll)
        }
    }
}

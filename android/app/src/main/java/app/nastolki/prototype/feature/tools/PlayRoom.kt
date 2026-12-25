package app.nastolki.prototype.feature.tools

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import app.nastolki.prototype.ui.relief.Token
import app.nastolki.prototype.ui.relief.token
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.relief.ReliefLight
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import app.nastolki.prototype.ui.LocalPassage
import app.nastolki.prototype.ui.Passage
import app.nastolki.prototype.ui.Passing
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.roomTap

import app.nastolki.prototype.ui.Feel

import app.nastolki.prototype.ui.Sfx

import app.nastolki.prototype.feature.room.case3d.CaseItem
import app.nastolki.prototype.feature.room.case3d.CasePart
import app.nastolki.prototype.feature.room.case3d.CaseStage
import app.nastolki.prototype.feature.room.case3d.LocalCaseStage
import app.nastolki.prototype.feature.room.case3d.caseModel
import app.nastolki.prototype.feature.room.case3d.casePrint
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.unit.Dp

import app.nastolki.prototype.ui.RoomIcon

import app.nastolki.prototype.data.party.DAY_MS
import app.nastolki.prototype.data.party.PartyJournal
import app.nastolki.prototype.data.party.JournalRoom
import app.nastolki.prototype.data.party.JournalVisible
import app.nastolki.prototype.data.party.PartyPlay
import app.nastolki.prototype.data.party.PartyPlayer
import app.nastolki.prototype.data.party.PartySeat
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import app.nastolki.prototype.R
import app.nastolki.prototype.feature.tools.first3d.LocalFirstTable
import app.nastolki.prototype.feature.tools.first3d.rememberFirstTable
import app.nastolki.prototype.ui.RoomCloseButton
import app.nastolki.prototype.data.catalog.GameDocument
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

internal val partyGold = Color(0xFFFFE3A3)
internal val partyInk = Color(0xFF3B2410)
/** The thin hand is hard to read on shining brass: the ink soaks a little wider than the pen. */
private val brassInk = Shadow(Color(0xFF26140A), blurRadius = 1f)
internal val partyDeep = Color(0xFF18271D)

/** [x]…[h]: the place in the painted case, for a phone without 3D; [item]: the model in the 3D one. */
private enum class Tool(val label: String, val item: CaseItem, val x: Float, val y: Float, val w: Float, val h: Float) {
    FIRST("Кто первый", CaseItem.FIRST, .095f, .103f, .388f, .320f),
    SCORE("Счёт", CaseItem.SCORE, .54f, .064f, .359f, .432f),
    JOURNAL("Журнал", CaseItem.JOURNAL, .09f, .465f, .369f, .397f),
    DICE("Кубики", CaseItem.DICE, .555f, .542f, .326f, .108f),
    GLASS("Часы", CaseItem.GLASS, .526f, .693f, .398f, .147f),
}

@Composable
internal fun PlayRoom(games: List<GameDocument>, startGame: GameDocument? = null, active: Boolean = true,
    onCaseBounds: (Rect) -> Unit = {}, onCaseSeen: (Boolean) -> Unit = {}, circleId: String? = null, room: JournalRoom? = null, onReturn: () -> Unit) {
    val context = LocalContext.current
    val journal = remember(context, room) { if (room == null) PartyJournal(context) else PartyJournal(context, room) }
    var tool by rememberSaveable(startGame?.id) { mutableStateOf(if (startGame == null) null else Tool.SCORE) }
    var focus by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(journal) { journal.ensureLocal() }
    val state by remember(journal, circleId) { journal.visible(circleId) }.collectAsState(JournalVisible())
    val plays = state.plays
    val players = state.players
    val back: () -> Unit = { if (tool == null) onReturn() else { tool = null; focus = null } }
    BackHandler(enabled = active, onBack = back)
    // The case stays under a tool that is on its way out of it or back into it, and rests while one covers it.
    var covered by remember { mutableStateOf(tool != null) }
    LaunchedEffect(covered) { onCaseSeen(!covered) }
    val stage = LocalCaseStage.current
    val table = rememberFirstTable(wanted = tool == Tool.FIRST)
    if (!covered) PartyCase(plays, players, { tool = it }, onCaseBounds, onReturn)
    Passing(tool, { if (it == Tool.JOURNAL) JOURNAL_IN else TOOL_IN }, { if (it == Tool.JOURNAL) JOURNAL_OUT else TOOL_OUT }) { shown ->
        val passage = LocalPassage.current
        val whole by remember(passage) { derivedStateOf { (passage?.at?.value ?: 1f) >= 1f } }
        LaunchedEffect(whole, tool) { if (shown == tool) covered = whole else if (tool == null) covered = false }
        DisposableEffect(Unit) { onDispose { covered = false } }
        ToolWay(shown, passage, stage) {
            when (shown) {
                Tool.FIRST -> CompositionLocalProvider(LocalFirstTable provides table) { FirstPlayerTool(back) }
                Tool.SCORE -> ScoreTool(games, startGame, players, journal, {}, back) { id ->
                    focus = id
                    tool = Tool.JOURNAL
                }
                Tool.JOURNAL -> JournalTool(games, plays, players, journal, focus, {}, if (focus == null) stage?.closedBook() else null, back)
                Tool.DICE -> DicePartyTool(back)
                Tool.GLASS -> GlassPartyTool(back)
            }
        }
    }
}

/** Milliseconds a tool takes to come out of the case and to go back (owner, 22.12: slower and softer; it was a cut). */
private const val TOOL_IN = 700
private const val TOOL_OUT = 480

/** A tool grows out of its nest and goes back into it; the journal has a way of its own. */
@Composable
private fun ToolWay(tool: Tool, passage: Passage?, stage: CaseStage?, content: @Composable () -> Unit) {
    if (tool == Tool.JOURNAL || passage == null) return content()
    val nest = stage?.let { tool.item.onScreen(it.aspect, it.frame) }
    val pivot = TransformOrigin(nest?.let { it.left + it.width / 2 } ?: .5f, nest?.let { it.top + it.height / 2 } ?: .5f)
    Box(Modifier.fillMaxSize().graphicsLayer {
        val k = passage.eased
        transformOrigin = pivot
        scaleX = .8f + .2f * k; scaleY = .8f + .2f * k
        alpha = (passage.at.value * 1.8f).coerceIn(0f, 1f)
    }) { content() }
}

/** The leather of the closed book in the case, in the pixels of the window. */
private fun CaseStage.closedBook(): Rect {
    val spot = CaseItem.JOURNAL.onScreen(aspect, frame, listOf(78f to 521f, 415f to 521f, 415f to 853f, 78f to 853f))
    return Rect(Offset(spot.left * size.width, spot.top * size.height), androidx.compose.ui.geometry.Size(spot.width * size.width, spot.height * size.height))
}

@Composable
private fun PartyCase(plays: List<PartyPlay>, players: List<PartyPlayer>, onOpen: (Tool) -> Unit, onCaseBounds: (Rect) -> Unit, back: () -> Unit) {
    val liveBack by rememberUpdatedState(back)
    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        var travel = 0f
        detectHorizontalDragGestures(onDragStart = { travel = 0f }, onDragEnd = {
            if (travel > size.width * .25f) liveBack()
        }) { change, delta -> change.consume(); travel += delta }
    }) {
        val stage = LocalCaseStage.current
        if (stage == null) {
            PartyArt(R.drawable.room_room, Modifier.matchParentSize(), ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x77100502), Color(0xBD0A0502)))))
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PartyPlate("Инструментарий", Modifier.fillMaxWidth(.78f).widthIn(max = 300.dp).height(56.dp).caseModel(CasePart.PLATE))
            if (plays.isEmpty()) PartyText("Журнал пока пуст — запиши первую партию", 17, Modifier.padding(horizontal = 6.dp).casePrint(CasePart.WORDS))
            else {
                val month = remember(plays) { plays.count { it.at > System.currentTimeMillis() - 30 * DAY_MS } }
                val champ = remember(plays, players) {
                    plays.flatMap(PartyPlay::seats).filter(PartySeat::win).groupingBy { it.pid.ifBlank { it.name } }
                        .eachCount().maxByOrNull { it.value }?.key?.let { id ->
                            players.find { it.id == id }?.name ?: plays.flatMap(PartyPlay::seats).find { it.pid.ifBlank { it.name } == id }?.name
                        }
                }
                Column(Modifier.casePrint(CasePart.WORDS), horizontalAlignment = Alignment.CenterHorizontally) {
                    PartyText("Последняя: ${plays.first().gameTitle}, ${dayLabel(plays.first().at)}", 17)
                    PartyText("За месяц партий: $month" + (champ?.let { " · чаще всех побеждает $it" } ?: ""), 17)
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                val w = min(maxWidth.value * .91f, (maxHeight.value * .83f) * 1044f / 1296f).dp
                val h = w * (1296f / 1044f)
                // Same painted table, from above: the felt fills the case's footprint. With the 3D frame behind,
                // the table and the open case are already there.
                if (stage == null) PartyArt(R.drawable.catalog_table,
                    Modifier.requiredSize(w * 4.0f, h * 2.06f).offset(y = h * .365f), ContentScale.FillBounds)
                if (stage == null) Canvas(Modifier.requiredSize(w * 1.04f, h * .91f).offset(y = h * .10f)) {
                    drawRoundRect(Brush.radialGradient(listOf(Color(0xBB0D140A), Color.Transparent),
                        center = center, radius = size.height * .65f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
                }
                Box(Modifier.size(w, h).onGloballyPositioned { onCaseBounds(it.boundsInRoot()) }) {
                    if (stage == null) {
                        PartyArt(R.drawable.room_case, Modifier.matchParentSize(), ContentScale.FillBounds)
                        PaintedTools(w, h, onOpen)
                    }
                }
            }
            val backTap = roomTap(Sfx.CLICK, .22f, .9f)
            Column(Modifier.align(Alignment.Start).paperPress { backTap(); back() },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(54.dp).caseModel(CasePart.BACK), contentAlignment = Alignment.Center) {
                    PartyArt(R.drawable.room_roundbtn, Modifier.matchParentSize())
                    RoomIcon(RoomIcon.LEFT, Color(0xFFF6D58E), Modifier.size(22.dp))
                }
                PartyText("К полкам", 15, Modifier.casePrint(CasePart.BACK_WORDS))
            }
        }
        stage?.let { ModelTools(it, onOpen) }
    }
}

/** The tools of the 3D case are models with their captions on them: here are only their touches and their names. */
@Composable
private fun BoxScope.ModelTools(stage: CaseStage, onOpen: (Tool) -> Unit) {
    val pick = roomTap(Sfx.SPINE, .34f, .9f)
    val spots = remember(stage.size, stage.frame) { Tool.entries.associateWith { it.item.onScreen(stage.aspect, stage.frame) } }
    BoxWithConstraints(Modifier.matchParentSize()) {
        spots.forEach { (tool, spot) ->
            val touch = remember { MutableInteractionSource() }
            val held by touch.collectIsPressedAsState()
            LaunchedEffect(held) { stage.scene.press(tool.item, held) }
            Box(Modifier.offset(maxWidth * spot.left, maxHeight * spot.top).size(maxWidth * spot.width, maxHeight * spot.height)
                .semantics { contentDescription = tool.label }
                .clickable(touch, null, role = Role.Button) { pick(); onOpen(tool) })
        }
    }
}

@Composable
private fun PaintedTools(w: Dp, h: Dp, onOpen: (Tool) -> Unit) {
    val pick = roomTap(Sfx.SPINE, .34f, .9f)
    Tool.entries.forEach { t ->
        Box(Modifier.offset(w * t.x, h * t.y).size(w * t.w, h * t.h)
            .semantics { contentDescription = t.label }
            .paperPress { pick(); onOpen(t) }, contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.offset(y = 8.dp).background(Color(0xD1121E14), RoundedCornerShape(10.dp))
                .border(1.dp, partyGold.copy(alpha = .55f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 1.dp)) { PartyText(t.label, 16) }
        }
    }
}

@Composable
internal fun PartyShell(title: String, onClose: () -> Unit, felt: () -> Float = { 1f }, words: () -> Float = { 1f },
    under: @Composable BoxScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = ReliefLight {
    Box(Modifier.fillMaxSize()) {
        PartyArt(R.drawable.play_felt, Modifier.matchParentSize().graphicsLayer { alpha = felt() }.background(Color(0xFF1D5A3E)), ContentScale.Crop)
        Canvas(Modifier.matchParentSize().graphicsLayer { alpha = felt() }) {
            drawRect(Brush.radialGradient(
                listOf(Color(0x33FFD68C), Color.Transparent),
                Offset(size.width * .50f, size.height * .40f), size.width * .73f))
            drawRect(Brush.radialGradient(
                0f to Color.Transparent, .45f to Color.Transparent, 1f to Color(0xB3000000),
                center = Offset(size.width * .50f, size.height * .45f), radius = size.height * .75f))
        }
        under()
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp).graphicsLayer { alpha = words() }, contentAlignment = Alignment.Center) {
                PartyPlate(title, Modifier.width((maxWidth - 86.dp).coerceAtMost(300.dp)).height(56.dp))
                RoomCloseButton(onClose, Modifier.align(Alignment.CenterEnd).size(44.dp),
                    label = "Закрыть инструментарий")
            }
            content()
        }
    }
}

@Composable
internal fun PartyArt(@DrawableRes id: Int, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Fit) {
    Image(painterResource(id), null, modifier, contentScale = scale)
}

@Composable
internal fun PartyPlate(label: String, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        ReliefArt(Relief.NAMEPLATE, Modifier.matchParentSize())
        PartyText(label, 26, Modifier.padding(horizontal = 24.dp), face = "marck_script")
    }
}

@Composable
internal fun PartyText(value: String, size: Int, modifier: Modifier = Modifier, color: Color = partyGold,
                       face: String = "bad_script", lines: Int = Int.MAX_VALUE, start: Boolean = false,
                       shadow: Shadow? = null) {
    val context = LocalContext.current
    val font = remember(context, face) { partyFont(context, face) }
    Text(value, modifier, style = TextStyle(color = color, fontSize = size.sp, fontFamily = font, textAlign = if (start) TextAlign.Start else TextAlign.Center,
        shadow = shadow),
        maxLines = lines)
}

@Suppress("DiscouragedApi")
private fun partyFont(context: Context, name: String): FontFamily {
    // Use the canonical bundled fonts when integrated with the room; this module also builds independently.
    val id = context.resources.getIdentifier(name, "font", context.packageName)
    return if (id != 0) FontFamily(Font(id)) else if (name.endsWith("script")) FontFamily.Cursive else FontFamily.Serif
}

@Composable
internal fun PartyButton(label: String, modifier: Modifier = Modifier, selected: Boolean = false, red: Boolean = false,
                         enabled: Boolean = true, click: () -> Unit) {
    val tap = roomTap(if (red) Sfx.TOKEN else Sfx.CLICK, .2f, kind = if (red) Feel.CONFIRM else Feel.TICK)
    val shape = RoundedCornerShape(22.dp)
    val fill = if (selected) listOf(Color(0xFFF4D38A), Color(0xFFC9963F))
        else listOf(Color(0xFF6A3A18), Color(0xFF3A1C08))
    Box(modifier.heightIn(min = 44.dp).then(if (red) Modifier else Modifier
        .token(if (selected) Token.KEY_ON else Token.KEY, painted = Modifier.background(Brush.verticalGradient(fill), shape).border(1.dp, Color(0xFFC9963F), shape)))
        .paperPress(enabled) { tap(); click() }, contentAlignment = Alignment.Center) {
        if (red) ReliefArt(Relief.LACQUER, Modifier.matchParentSize())
        PartyText(label, if (red) 20 else 16, Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            if (selected) partyInk else partyGold.copy(alpha = if (enabled) 1f else .45f),
            if (red) "kurale_regular" else "bad_script", shadow = if (selected) brassInk else null)
    }
}


/**
 * A walnut plate in a gold rim with a picture on its left (the quill of «Записать партию»): an action on the felt
 * that reads as a game button, not a caption.
 */
@Composable
internal fun PartyPlaque(label: String, art: Int, modifier: Modifier = Modifier, click: () -> Unit) {
    val tap = roomTap(Sfx.CLICK, .2f, kind = Feel.TICK)
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.paperPress { tap(); click() }.token(Token.BOARD, painted = Modifier.drawBehind {
            drawRoundRect(Color(0x99000000), androidx.compose.ui.geometry.Offset(0f, 3.dp.toPx()), size,
                androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()))
        }.background(Brush.verticalGradient(listOf(Color(0xFF6E3F1C), Color(0xFF3E1F0A))), shape)
        .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xFFF4D38A), Color(0xFF9C6A23))), shape)
        .drawBehind { drawLine(Color(0x55FFE3A3), androidx.compose.ui.geometry.Offset(14.dp.toPx(), 2.5f.dp.toPx()),
            androidx.compose.ui.geometry.Offset(size.width - 14.dp.toPx(), 2.5f.dp.toPx()), 1.dp.toPx()) })
        .heightIn(min = 54.dp).padding(start = 10.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PartyArt(art, Modifier.size(42.dp))
        PartyText(label, 19)
    }
}

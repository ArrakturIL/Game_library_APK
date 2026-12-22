package app.nastolki.prototype.feature.tools

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

import app.nastolki.prototype.ui.paperPress
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.party.PartyJournal
import app.nastolki.prototype.data.party.PartyPlay
import app.nastolki.prototype.data.party.PartyPlayer
import app.nastolki.prototype.data.party.PartySeat
import app.nastolki.prototype.data.party.dustyGameIds
import app.nastolki.prototype.data.party.partyColors
import app.nastolki.prototype.ui.PaperBrownButton
import java.util.Calendar

/* Pages of the journal book, as src/scene/Journal.tsx: lines ruled on paper, not cards. */

private val winInk = Color(0xFF8C2A10)

/** One ruled line of the journal (PWA .jlist li). */
@Composable
private fun JournalLine(click: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().then(if (click != null) Modifier.paperPress(onClick = click) else Modifier)
        .drawBehind { drawLine(Color(0x40465A8C), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
        .padding(horizontal = 2.dp, vertical = 8.dp), content = content)
}

/** First row of a line: small note left, the name in big hand, small note right (PWA .jl1). */
@Composable
private fun LineHead(title: String, left: String? = null, right: String? = null, meeple: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = if (meeple != null) Alignment.CenterVertically else Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        left?.let { PartyText(it, 15, Modifier.alpha(.75f), partyInk) }
        meeple?.let { ImageMeeple(journalColor(it), Modifier.size(20.dp)) }
        PartyText(title, 20, Modifier.weight(1f), partyInk, "marck_script", start = true)
        right?.let { PartyText(it, 15, Modifier.alpha(.75f), partyInk) }
    }
}

@Composable
private fun Seats(seats: List<PartySeat>) {
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        seats.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                ImageMeeple(journalColor(s.color), Modifier.size(14.dp))
                PartyText(s.name, 17, color = if (s.win) winInk else partyInk)
                s.score?.let { PartyText(journalScore(it), 15, Modifier.alpha(.85f), if (s.win) winInk else partyInk, "pt_serif") }
                if (s.win) PartyArt(R.drawable.play_laurel, Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun PlaysPage(plays: List<PartyPlay>, open: String?, setOpen: (String?) -> Unit, remove: (String) -> Unit) {
    if (plays.isEmpty()) PartyText("Журнал пуст. Сыграй партию с блокнотом счёта или запиши её пером внизу.", 17,
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 20.dp).alpha(.75f), partyInk)
    plays.forEach { p ->
        JournalLine({ setOpen(if (open == p.id) null else p.id) }) {
            LineHead(p.gameTitle, dayLabel(p.at), p.minutes?.let { "$it мин" })
            p.ownerName?.let { PartyText(it, 15, color = partyInk) }
            Seats(p.seats)
            if (open == p.id) Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                p.note?.let { PartyText(it, 17, color = partyInk, face = "pt_serif", start = true) }
                if (p.ownerName == null) PaperBrownButton("Вычеркнуть партию", { remove(p.id) }, Modifier.fillMaxWidth(), ghost = true)
            }
        }
    }
}

@Composable
internal fun PeoplePage(plays: List<PartyPlay>, players: List<PartyPlayer>, store: PartyJournal, refresh: () -> Unit, add: () -> Unit) {
    var edit by remember { mutableStateOf<String?>(null) }
    val stats = remember(plays) { plays.flatMap(PartyPlay::seats).groupBy { it.name.lowercase() } }
    players.forEach { p ->
        val s = stats[p.name.lowercase()]
        JournalLine({ edit = if (edit == p.id) null else p.id }) {
            LineHead(p.name, right = s?.let { "${it.count(PartySeat::win)} ${wins(it.count(PartySeat::win))} из ${it.size}" } ?: "ещё не играл",
                meeple = p.color)
            if (edit == p.id) PlayerEdit(p, store, refresh) { edit = null }
        }
    }
    stats.filterKeys { name -> players.none { it.name.lowercase() == name } }.values.forEach { g ->
        JournalLine { LineHead(g.first().name, right = "гость · ${g.count(PartySeat::win)} из ${g.size}", meeple = g.first().color) }
    }
    if (players.isEmpty() && stats.isEmpty()) PartyText("Игроки появятся, когда добавишь их в блокнот счёта или в запись партии.", 17,
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 20.dp).alpha(.75f), partyInk)
    PaperBrownButton("Добавить игрока", add, Modifier.fillMaxWidth())
}

@Composable
private fun PlayerEdit(p: PartyPlayer, store: PartyJournal, refresh: () -> Unit, close: () -> Unit) {
    var name by remember(p.id) { mutableStateOf(p.name) }
    val scope = rememberCoroutineScope()
    val save = {
        val value = name.trim()
        if (value.isNotEmpty() && value != p.name) scope.launch { store.updatePlayer(p.id, value); refresh() }
        Unit
    }
    val liveName by rememberUpdatedState(name)
    var removing by remember(p.id) { mutableStateOf(false) }
    DisposableEffect(p.id) {
        onDispose {
            val value = liveName.trim()
            if (!removing && value.isNotEmpty() && value != p.name) store.saveNameOnClose(p.id, value)
        }
    }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth().background(Color(0xB3FFFAEB), RoundedCornerShape(6.dp))
            .border(1.dp, Color(0x735A3714), RoundedCornerShape(6.dp)).padding(8.dp, 6.dp),
            textStyle = TextStyle(color = partyInk, fontSize = 16.sp), singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            partyColors.forEach { hex ->
                val on = hex.equals(p.color, true)
                Box(Modifier.size(30.dp).then(if (on) Modifier.border(2.dp, Color(0xFFE9BD62), CircleShape).padding(2.dp) else Modifier)
                    .border(2.dp, if (on) Color(0xFF3B2410) else Color(0x593C1E0A), CircleShape).padding(2.dp)
                    .background(journalColor(hex), CircleShape)
                    .paperPress(label = "Цвет") { scope.launch { store.updatePlayer(p.id, name, color = hex); refresh() } })
            }
        }
        PaperBrownButton("Убрать из списка", {
            removing = true
            scope.launch { store.updatePlayer(p.id, remove = true); refresh(); close() }
        }, Modifier.fillMaxWidth(), ghost = true)
    }
}

@Composable
internal fun GamesPage(plays: List<PartyPlay>, games: List<GameDocument>) {
    val grouped = remember(plays) {
        plays.groupBy { it.gameId ?: it.gameTitle.lowercase() }.values
            .sortedWith(compareByDescending<List<PartyPlay>> { it.size }.thenByDescending { it.first().at })
    }
    if (grouped.isEmpty()) PartyText("Здесь будет, во что играете чаще всего.", 17, Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 20.dp).alpha(.75f), partyInk)
    grouped.forEach { g -> JournalLine { LineHead(g.first().gameTitle, right = "${g.size} × · ${dayLabel(g.maxOf(PartyPlay::at))}") } }
    val dusty = remember(games, plays) { dustyGameIds(games, plays) }
    val old = games.filter { it.id in dusty }
    if (old.isNotEmpty()) {
        PartyText("Давно не доставали", 22, Modifier.padding(top = 8.dp), partyInk, "marck_script", start = true)
        PartyText(old.take(40).joinToString(" · ") { it.title }, 17, Modifier.alpha(.85f), partyInk, start = true)
    }
}

private fun wins(n: Int) = if (n == 1) "победа" else if (n in 2..4) "победы" else "побед"
internal fun journalColor(hex: String) = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFFD23A2A))
internal fun journalScore(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

/** «сегодня», «вчера», «12 дек», «12 дек 2025» — as dayLabel in src/data/plays.ts. */
internal fun dayLabel(at: Long, now: Long = System.currentTimeMillis()): String {
    val d = Calendar.getInstance().apply { timeInMillis = at }
    val n = Calendar.getInstance().apply { timeInMillis = now }
    fun same(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    if (same(d, n)) return "сегодня"
    if (same(d, Calendar.getInstance().apply { timeInMillis = now - 86_400_000L })) return "вчера"
    val m = listOf("янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")[d.get(Calendar.MONTH)]
    val day = d.get(Calendar.DAY_OF_MONTH)
    return if (d.get(Calendar.YEAR) == n.get(Calendar.YEAR)) "$day $m" else "$day $m ${d.get(Calendar.YEAR)}"
}

package app.nastolki.prototype.feature.tools

import app.nastolki.prototype.data.party.PartyDraft
import app.nastolki.prototype.data.party.PartyJournal
import app.nastolki.prototype.data.party.PartyPlay
import app.nastolki.prototype.data.party.PartyPlayer
import app.nastolki.prototype.data.party.PartySeat
import app.nastolki.prototype.data.party.dustyGameIds
import app.nastolki.prototype.data.party.partyColors
import app.nastolki.prototype.data.party.winningSeats
import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import java.util.Calendar
import kotlin.math.min

private data class ChosenGame(val id: String?, val title: String)
private enum class Editor { GAME, PLAYERS, SCORE }
@Composable
internal fun ScoreTool(games: List<GameDocument>, startGame: GameDocument?, players: List<PartyPlayer>, store: PartyJournal,
                       refresh: () -> Unit, back: () -> Unit, onSaved: (String) -> Unit) {
    val saved = remember(store, startGame?.id) {
        store.draft()?.takeUnless { startGame != null && it.title != startGame.title && it.players.isEmpty() }
    }
    var title by rememberSaveable(startGame?.id) { mutableStateOf(saved?.title ?: startGame?.title.orEmpty()) }
    var gameId by rememberSaveable(startGame?.id) { mutableStateOf(saved?.gameId ?: startGame?.id) }
    var low by rememberSaveable { mutableStateOf(saved?.low ?: false) }
    val seats = remember { mutableStateListOf<PartyPlayer>().also { it.addAll(saved?.players.orEmpty()) } }
    val scores = remember { mutableStateMapOf<Pair<Int, String>, Double>().also { it.putAll(saved?.scores.orEmpty()) } }
    var rounds by rememberSaveable { mutableIntStateOf(saved?.rounds ?: 1) }
    val startedAt = rememberSaveable { saved?.startedAt ?: System.currentTimeMillis() }
    var complete by remember { mutableStateOf(false) }
    var warning by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(store) {
        snapshotFlow { if (complete) null else PartyDraft(gameId, title, low, rounds, startedAt, seats.toList(), scores.toMap()) }
            .collect { board -> board?.let(store::saveDraft) }
    }
    var open by rememberSaveable { mutableStateOf<Editor?>(null) }
    var focusRow by rememberSaveable { mutableIntStateOf(0) }
    var focusSeat by rememberSaveable { mutableStateOf("") }
    val totals = seats.map { seat -> (0 until rounds).mapNotNull { scores[it to seat.id] }.takeIf { it.isNotEmpty() }?.sum() }
    val winners = winningSeats(totals, low)
    fun toggle(player: PartyPlayer) {
        val prev = seats.indexOfFirst { it.id == player.id }
        if (prev >= 0) {
            seats.removeAt(prev)
            scores.keys.filter { it.second == player.id }.forEach(scores::remove)
        } else if (seats.size < 10) seats.add(player)
    }
    PartyShell("Счёт", back) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val w = min(maxWidth.value, maxHeight.value * 521f / 800f).dp
            val h = w * (800f / 521f)
            Box(Modifier.size(w, h)) {
                PartyArt(R.drawable.play_scorepad, Modifier.matchParentSize(), ContentScale.FillBounds)
                Column(Modifier.offset(w * .095f, h * .215f).size(w * .815f, h * .695f)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PartyText(title.ifBlank { "Во что играем?" }, 24, Modifier.clickable(role = Role.Button) { open = Editor.GAME },
                        partyInk, "marck_script", 2)
                    if (seats.isEmpty()) PartyText("+  Кто играет?", 21,
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { open = Editor.PLAYERS }.padding(9.dp), partyInk)
                    else Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(29.dp))
                            seats.forEach { seat ->
                                Column(Modifier.width(55.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    ImageMeeple(partyColor(seat.color), Modifier.size(22.dp))
                                    PartyText(seat.name, 13, color = partyInk, lines = 1)
                                }
                            }
                            PartyText("+", 25, Modifier.width(32.dp).clickable(role = Role.Button) { open = Editor.PLAYERS }, partyInk)
                        }
                        for (r in 0 until rounds) Row(verticalAlignment = Alignment.CenterVertically) {
                            PartyText((r + 1).toString(), 14, Modifier.width(29.dp).heightIn(min = 33.dp), partyInk)
                            seats.forEach { seat ->
                                Box(Modifier.size(55.dp, 34.dp).border(.35.dp, Color(0x44605D79))
                                    .clickable(role = Role.Button, onClickLabel = "Раунд ${r + 1}, ${seat.name}") {
                                        focusRow = r; focusSeat = seat.id; open = Editor.SCORE
                                    }, contentAlignment = Alignment.Center) {
                                    PartyText(scores[r to seat.id]?.let(::formatScore) ?: "·", 19, color = partyInk)
                                }
                            }
                        }
                        PartyText("+", 21, Modifier.width(29.dp).clickable(role = Role.Button, onClickLabel = "Добавить раунд") {
                            if (rounds < 100) rounds++
                        }, partyInk)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PartyText("Σ", 23, Modifier.width(29.dp), partyInk, "marck_script")
                            totals.forEachIndexed { i, n ->
                                Box(Modifier.size(55.dp, 34.dp), contentAlignment = Alignment.Center) {
                                    if (i in winners) PartyArt(R.drawable.play_laurel, Modifier.matchParentSize())
                                    PartyText(n?.let(::formatScore) ?: "—", 21, color = partyInk, face = "marck_script")
                                }
                            }
                        }
                    }
                    PartyText(if (low) "Меньше — лучше" else "Больше — лучше", 13,
                        Modifier.clickable(role = Role.Button) { low = !low }.padding(6.dp), partyInk)
                }
            }
        }
        if (warning && seats.isEmpty()) PartyText("Добавь игроков", 14)
        PartyButton("Конец партии", Modifier.width(210.dp).height(62.dp), red = true) {
            if (title.isBlank()) open = Editor.GAME
            else if (seats.isEmpty()) { warning = true; open = Editor.PLAYERS }
            else {
                val now = System.currentTimeMillis()
                val elapsed = ((now - startedAt + 30_000L) / 60_000L).coerceIn(1L, 600L).toInt()
                val ps = seats.mapIndexed { i, p -> PartySeat(p.id, p.name, p.color, totals[i], i in winners) }
                val id = store.record(gameId, title, now, elapsed, ps, "")
                complete = true
                store.clearDraft()
                onSaved(id)
            }
        }
    }
    when(open) {
        Editor.GAME -> PartyGamePicker(games, { open = null }) { g -> gameId = g.id; title = g.title; open = null }
        Editor.PLAYERS -> PartyPlayerPicker(players, seats.map(PartyPlayer::id), store, refresh, ::toggle) { open = null }
        Editor.SCORE -> NumericEntry(seats.find { it.id == focusSeat }?.name.orEmpty(), scores[focusRow to focusSeat],
            { open = null }) { value ->
            if(value == null) scores.remove(focusRow to focusSeat) else scores[focusRow to focusSeat] = value
            open = null
        }
        else -> Unit
    }
}

@Composable
internal fun JournalTool(games: List<GameDocument>, plays: List<PartyPlay>, players: List<PartyPlayer>, store: PartyJournal,
                         focus: String?, refresh: () -> Unit, back: () -> Unit) {
    val tabs = listOf("Партии", "Игроки", "Игры")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var expanded by rememberSaveable(focus) { mutableStateOf(focus) }
    var add by rememberSaveable { mutableStateOf(false) }
    var addPlayer by rememberSaveable { mutableStateOf(false) }
    var removePlay by rememberSaveable { mutableStateOf<String?>(null) }
    val scoreStats = remember(plays) { plays.flatMap(PartyPlay::seats).groupBy { it.pid.ifBlank { "n:${it.name.lowercase()}" } } }
    PartyShell("Журнал партий", back) {
        val ribbon = remember {
            GenericShape { size, _ ->
                moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height)
                lineTo(size.width * .5f, size.height * .82f); lineTo(0f, size.height); close()
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEachIndexed { i, label ->
                val selected = i == tab
                PartyText(label, 16, Modifier.clip(ribbon)
                    .background(Brush.verticalGradient(if (selected) listOf(Color(0xFFC33322), Color(0xFF8A1B10))
                        else listOf(Color(0xFF9A2418), Color(0xFF6E140C))))
                    .clickable(role = Role.Tab) { tab = i }.padding(start = 14.dp, end = 14.dp, top = 6.dp,
                        bottom = if (selected) 14.dp else 10.dp), Color(0xFFF6D9A8))
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            PartyArt(R.drawable.room_panel, Modifier.matchParentSize(), ContentScale.FillBounds)
            Column(Modifier.fillMaxSize().padding(start = 33.dp, end = 33.dp, top = 49.dp, bottom = 36.dp)) {
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    when (tab) {
                        0 -> {
                            if (plays.isEmpty()) PartyText("Журнал пуст. Сыграйте партию с блокнотом счёта или запиши её пером внизу.", 17, color = partyInk)
                            plays.forEach { record ->
                                Box(Modifier.fillMaxWidth().border(1.dp, partyInk.copy(alpha = .23f), RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) { expanded = if (expanded == record.id) null else record.id }) {
                                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        PartyText(record.gameTitle, 19, color = partyInk, face = "marck_script")
                                        PartyText(dayLabel(record.at) + (record.minutes?.let { " · $it мин" } ?: ""), 12, color = partyInk, face = "pt_serif")
                                        if (record.seats.isNotEmpty()) PartyText(record.seats.joinToString(" · ") { s ->
                                            (if (s.win) "♛ " else "") + s.name + (s.score?.let { " ${formatScore(it)}" } ?: "")
                                        }, 13, color = partyInk, face = "pt_serif")
                                        if (expanded == record.id) {
                                            record.note?.let { PartyText(it, 14, color = partyInk, face = "pt_serif") }
                                            PartyText("Вычеркнуть партию", 15, Modifier.clickable(role = Role.Button) { removePlay = record.id }, partyInk)
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            if (players.isEmpty() && scoreStats.isEmpty()) PartyText("Игроки появятся, когда добавишь их в блокнот счёта или в запись партии.", 15, color = partyInk)
                            players.forEach { p ->
                                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = if (expanded == p.id) null else p.id },
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ImageMeeple(partyColor(p.color), Modifier.size(23.dp))
                                    PartyText(p.name, 18, Modifier.weight(1f), partyInk, "marck_script")
                                    val results = scoreStats[p.id]
                                    PartyText(results?.let { "${it.count(PartySeat::win)} побед из ${it.size}" } ?: "ещё не играл", 12, color = partyInk, face = "pt_serif")
                                }
                                if (expanded == p.id) {
                                    var name by remember(p.id, p.name) { mutableStateOf(p.name) }
                                    OutlinedTextField(name, { name = it.take(40) }, singleLine = true, label = { Text("Имя") })
                                    TextButton(onClick = { store.updatePlayer(p.id, name); refresh() }) { Text("Сохранить") }
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        partyColors.forEach { hex ->
                                            Box(Modifier.size(32.dp).background(partyColor(hex), RoundedCornerShape(14.dp))
                                                .clickable(role = Role.Button, onClickLabel = "Цвет") { store.updatePlayer(p.id, color = hex); refresh() })
                                        }
                                    }
                                    TextButton(onClick = { store.updatePlayer(p.id, remove = true); expanded = null; refresh() }) { Text("Убрать из списка") }
                                }
                            }
                            scoreStats.filterKeys { id -> players.none { it.id == id } }.values.forEach { group ->
                                PartyText("${group.first().name} · гость · ${group.count(PartySeat::win)} из ${group.size}", 15, color = partyInk)
                            }
                            PartyButton("Добавить игрока") { addPlayer = true }
                        }
                        2 -> {
                            val grouped = plays.groupBy { it.gameId ?: it.gameTitle.lowercase() }.values
                                .sortedWith(compareByDescending<List<PartyPlay>> { it.size }.thenByDescending { it.first().at })
                            if (grouped.isEmpty()) PartyText("Здесь будет, во что играете чаще всего.", 15, color = partyInk)
                            grouped.forEach { group -> PartyText("${group.first().gameTitle} · ${group.size} × · ${dayLabel(group.first().at)}", 16, color = partyInk) }
                            val dusty = remember(games, plays) { dustyGameIds(games, plays) }
                            val old = games.filter { it.id in dusty }
                            if (old.isNotEmpty()) {
                                PartyText("Давно не доставали", 21, color = partyInk, face = "marck_script")
                                PartyText(old.take(40).joinToString(" · ") { it.title }, 15, color = partyInk)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.clickable(role = Role.Button) { add = true }, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PartyArt(R.drawable.room_quill, Modifier.size(46.dp))
            PartyText("Записать партию", 19)
        }
    }
    if (add) WriteParty(games, players, store, refresh, null, emptyList(), close = { add = false },
        onSaved = { add = false; tab = 0; expanded = it; refresh() })
    if (addPlayer) PartyPlayerPicker(players, emptyList(), store, refresh, {}) { addPlayer = false }
    removePlay?.let { id ->
        AlertDialog(onDismissRequest = { removePlay = null }, title = { Text("Вычеркнуть партию?") },
            confirmButton = { TextButton(onClick = { store.erase(id); removePlay = null; refresh() }) { Text("Вычеркнуть партию") } },
            dismissButton = { TextButton(onClick = { removePlay = null }) { Text("Отмена") } })
    }
}

@Composable
private fun WriteParty(games: List<GameDocument>, players: List<PartyPlayer>, store: PartyJournal, refresh: () -> Unit,
                       start: ChosenGame?, people: List<PartyPlayer>, scores: List<Double?> = emptyList(),
                       winIndices: Set<Int> = emptySet(), frozenScore: Boolean = false, close: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    var pick by remember { mutableStateOf<Editor?>(null) }
    var game by remember { mutableStateOf(start) }
    val seats = remember { mutableStateListOf<PartyPlayer>().also { it.addAll(people) } }
    val wins = remember { mutableStateListOf<String>().also { it.addAll(winIndices.mapNotNull { i -> people.getOrNull(i)?.id }) } }
    var note by rememberSaveable { mutableStateOf("") }
    var mins by rememberSaveable { mutableStateOf("") }
    var whenAt by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    PartyPaper(if (frozenScore) "Конец партии" else "Новая партия", close) {
        PartyText(game?.title ?: "Во что играли?", 20, Modifier.clickable(role = Role.Button) { pick = Editor.GAME }.padding(5.dp), partyInk)
        PartyText("Когда: ${dayLabel(whenAt)}", 16, Modifier.clickable(role = Role.Button) {
            val d = Calendar.getInstance().apply { timeInMillis = whenAt }
            DatePickerDialog(context, { _, y, m, date ->
                whenAt = Calendar.getInstance().apply { clear(); set(y,m,date,12,0) }.timeInMillis
            }, d.get(Calendar.YEAR), d.get(Calendar.MONTH), d.get(Calendar.DAY_OF_MONTH)).show()
        }.padding(5.dp), partyInk)
        if (!frozenScore) PartyText(if (seats.isEmpty()) "Кто играл?" else "Кто играл — изменить", 16,
            Modifier.clickable(role = Role.Button) { pick = Editor.PLAYERS }.padding(5.dp), partyInk)
        seats.forEach { p ->
            PartyText((if (p.id in wins) "♛ " else "") + p.name, 17, Modifier.clickable(role = Role.Button) {
                if (!wins.remove(p.id)) wins.add(p.id)
            }.padding(4.dp), partyInk)
        }
        if (seats.isNotEmpty()) PartyText("Тап по игроку — отметить победителя", 13, color = partyInk)
        OutlinedTextField(mins, { mins = it.filter(Char::isDigit).take(3) }, label = { Text("Минут") },
            singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(note, { note = it.take(4000) }, label = { Text("Заметка") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PartyButton("Отмена", Modifier.weight(1f), click = close)
            PartyButton("Записать", Modifier.weight(1f), enabled = game != null, red = true) {
                game?.let { g ->
                    val ps = seats.map { p -> PartySeat(p.id,p.name,p.color,scores.getOrNull(people.indexOfFirst { it.id == p.id }),p.id in wins) }
                    onSaved(store.record(g.id, g.title, whenAt, mins.toIntOrNull(), ps, note))
                }
            }
        }
    }
    if (pick == Editor.GAME) PartyGamePicker(games, { pick = null }) { game = it; pick = null }
    if (pick == Editor.PLAYERS) PartyPlayerPicker(players, seats.map(PartyPlayer::id), store, refresh, {
        val index = seats.indexOfFirst { s -> s.id == it.id }
        if (index >= 0) { seats.removeAt(index); wins.remove(it.id) } else if (seats.size < 10) seats.add(it)
    }) { pick = null }
}

@Composable
private fun PartyGamePicker(games: List<GameDocument>, close: () -> Unit, chosen: (ChosenGame) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val match = remember(q, games) { games.filter { it.title.contains(q.trim(), true) }.take(200) }
    PartyPaper("Во что играем", close) {
        OutlinedTextField(q, { q = it.take(240) }, label = { Text("Название игры…") }, singleLine = true)
        match.forEach { g -> PartyText(g.title, 16, Modifier.fillMaxWidth().clickable(role = Role.Button) { chosen(ChosenGame(g.id,g.title)) }.padding(6.dp), partyInk, "pt_serif") }
        if (q.isNotBlank() && match.none { it.title.equals(q.trim(), true) })
            PartyText("«${q.trim()}» — нет на полке, записать так", 16, Modifier.clickable(role = Role.Button) { chosen(ChosenGame(null,q.trim())) }.padding(6.dp), partyInk)
        if (match.isEmpty() && q.isBlank()) PartyText("На полках пока пусто — впиши название.", 16, color = partyInk)
        PartyButton("Отмена", click = close)
    }
}

@Composable
private fun PartyPlayerPicker(players: List<PartyPlayer>, chosen: List<String>, store: PartyJournal, refresh: () -> Unit,
                              toggle: (PartyPlayer) -> Unit, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    PartyPaper("Кто играет", close) {
        if (players.isEmpty()) PartyText("Пока никого. Впиши имя — игрок запомнится со своим цветом.", 15, color = partyInk)
        players.forEach { p -> PartyButton(p.name, Modifier.fillMaxWidth(), selected = p.id in chosen) { toggle(p) } }
        OutlinedTextField(name, { name = it.take(40) }, label = { Text("Новый игрок") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PartyButton("Добавить", Modifier.weight(1f), enabled = name.isNotBlank()) {
                store.addPlayer(name)?.also { p -> if (p.id !in chosen) toggle(p); refresh(); name = "" }
            }
            PartyButton("Готово", Modifier.weight(1f), red = true, click = close)
        }
    }
}

@Composable
private fun NumericEntry(label: String, initial: Double?, close: () -> Unit, done: (Double?) -> Unit) {
    var value by rememberSaveable { mutableStateOf(initial?.let(::formatScore).orEmpty()) }
    PartyPaper(label, close) {
        PartyText(value.ifBlank { "—" }, 30, color = partyInk, face = "kurale_regular")
        listOf(listOf("1","2","3"),listOf("4","5","6"),listOf("7","8","9"),listOf("−","0","⌫")).forEach { keys ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                keys.forEach { key -> PartyButton(key, Modifier.weight(1f)) {
                    when(key) {
                        "⌫" -> value = value.dropLast(1)
                        "−" -> value = if (value.startsWith("-")) value.drop(1) else "-$value"
                        else -> if (value.length < 10) value += key
                    }
                } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PartyButton("Отмена", Modifier.weight(1f), click = close)
            PartyButton("Готово", Modifier.weight(1f), red = true) { done(value.toDoubleOrNull()) }
        }
    }
}

@Composable
private fun PartyPaper(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth(.94f).widthIn(max = 400.dp).heightIn(max = 660.dp)) {
            PartyArt(R.drawable.room_panel, Modifier.matchParentSize(), ContentScale.FillBounds)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(34.dp, 44.dp, 34.dp, 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PartyText(title, 26, color = partyInk, face = "marck_script")
                content()
            }
        }
    }
}

private fun partyColor(hex: String) = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFFD23A2A))
private fun formatScore(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

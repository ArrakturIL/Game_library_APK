package app.nastolki.prototype.feature.tools

import kotlinx.coroutines.launch

import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.relief.ReliefLight
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.PaperBrownButton
import app.nastolki.prototype.ui.PaperChip
import app.nastolki.prototype.ui.PaperField
import app.nastolki.prototype.ui.PaperListRow
import app.nastolki.prototype.ui.PaperPickField
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.Sfx
import app.nastolki.prototype.ui.Feel
import app.nastolki.prototype.ui.feel
import app.nastolki.prototype.ui.rememberRoomSfx
import app.nastolki.prototype.data.party.PartyDraft
import app.nastolki.prototype.data.party.PartyJournal
import app.nastolki.prototype.data.party.PartyPlay
import app.nastolki.prototype.data.party.PartyPlayer
import app.nastolki.prototype.data.party.PartySeat
import app.nastolki.prototype.data.party.dustyGameIds
import app.nastolki.prototype.data.party.partyColors
import app.nastolki.prototype.data.party.winningSeats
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
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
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
    val sfx = rememberRoomSfx()
    val view = androidx.compose.ui.platform.LocalView.current
    val saved = remember(store, startGame?.id) {
        store.draft()?.takeUnless { startGame != null && it.title != startGame.title && it.players.isEmpty() }
    }
    var title by rememberSaveable(startGame?.id) { mutableStateOf(saved?.title ?: startGame?.title.orEmpty()) }
    var gameId by rememberSaveable(startGame?.id) { mutableStateOf(saved?.gameId ?: startGame?.id) }
    var low by rememberSaveable { mutableStateOf(saved?.low ?: false) }
    val seats = remember { mutableStateListOf<PartyPlayer>().also { it.addAll(saved?.players.orEmpty()) } }
    val scores = remember { mutableStateMapOf<Pair<Int, String>, Double>().also { it.putAll(saved?.scores.orEmpty()) } }
    var rounds by rememberSaveable { mutableIntStateOf(saved?.rounds ?: 1) }
    var startedAt by rememberSaveable { mutableLongStateOf(saved?.startedAt ?: System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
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
                ReliefArt(Relief.SCOREPAD, Modifier.matchParentSize())
                Column(Modifier.offset(w * .095f, h * .215f).size(w * .815f, h * .695f)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PartyText(title.ifBlank { "Во что играем?" }, 24, Modifier.paperPress { open = Editor.GAME },
                        partyInk, "marck_script", 2)
                    if (seats.isEmpty()) WhoPlays { open = Editor.PLAYERS }
                    else Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(29.dp))
                            seats.forEach { seat ->
                                Column(Modifier.width(55.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    ImageMeeple(journalColor(seat.color), Modifier.size(22.dp))
                                    PartyText(seat.name, 13, color = partyInk, lines = 1)
                                }
                            }
                            PartyText("+", 25, Modifier.width(32.dp).paperPress { open = Editor.PLAYERS }, partyInk)
                        }
                        for (r in 0 until rounds) Row(verticalAlignment = Alignment.CenterVertically) {
                            PartyText((r + 1).toString(), 14, Modifier.width(29.dp).heightIn(min = 33.dp), partyInk)
                            seats.forEach { seat ->
                                Box(Modifier.size(55.dp, 34.dp).border(.35.dp, Color(0x44605D79))
                                    .clickable(role = Role.Button, onClickLabel = "Раунд ${r + 1}, ${seat.name}") {
                                        focusRow = r; focusSeat = seat.id; open = Editor.SCORE
                                    }, contentAlignment = Alignment.Center) {
                                    PartyText(scores[r to seat.id]?.let(::journalScore) ?: "·", 19, color = partyInk)
                                }
                            }
                        }
                        PartyText("+", 21, Modifier.width(29.dp).paperPress(label = "Добавить раунд") {
                            if (rounds < 100) rounds++
                        }, partyInk)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PartyText("Σ", 23, Modifier.width(29.dp), partyInk, "marck_script")
                            totals.forEachIndexed { i, n ->
                                Box(Modifier.size(55.dp, 34.dp), contentAlignment = Alignment.Center) {
                                    if (i in winners) PartyArt(R.drawable.play_laurel, Modifier.matchParentSize())
                                    PartyText(n?.let(::journalScore) ?: "—", 21, color = partyInk, face = "marck_script")
                                }
                            }
                        }
                    }
                    PartyText(if (low) "побеждает меньший счёт" else "побеждает больший счёт", 13,
                        Modifier.paperPress { low = !low }.padding(6.dp), Color(0xFF6B4520))
                }
            }
        }
        if (warning && seats.isEmpty()) PartyText("Добавь игроков", 14)
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom) {
        PartyRoundButton("↺", "Новый лист") {
            sfx.play(Sfx.PAGE, .4f); view.feel(Feel.TICK)
            title = ""; gameId = null; warning = false
            seats.clear(); scores.clear(); rounds = 1; low = false; startedAt = System.currentTimeMillis()
        }
        PartyButton("Конец партии", Modifier.width(210.dp).height(62.dp), red = true) {
            if (saving) return@PartyButton
            if (title.isBlank()) open = Editor.GAME
            else if (seats.isEmpty()) { warning = true; open = Editor.PLAYERS }
            else {
                val now = System.currentTimeMillis()
                val elapsed = ((now - startedAt + 30_000L) / 60_000L).coerceIn(1L, 600L).toInt()
                val ps = seats.mapIndexed { i, p -> PartySeat(p.id, p.name, p.color, totals[i], i in winners) }
                saving = true
                scope.launch {
                    try {
                        val id = store.record(gameId, title, now, elapsed, ps, "")
                        sfx.play(Sfx.CLOSE, .5f); view.feel(Feel.CONFIRM)
                        complete = true
                        store.clearDraft()
                        onSaved(id)
                    } finally { saving = false }
                }
            }
        }
        Spacer(Modifier.width(48.dp))
        }
    }
    when(open) {
        Editor.GAME -> PartyGamePicker(games, { open = null }) { g -> gameId = g.id; title = g.title; open = null }
        Editor.PLAYERS -> PartyPlayerPicker(players, seats.map(PartyPlayer::id), store, refresh, ::toggle) { open = null }
        Editor.SCORE -> {
            fun commit(text: String) {
                val v = text.toDoubleOrNull()
                if (v == null) scores.remove(focusRow to focusSeat) else scores[focusRow to focusSeat] = v
            }
            ScoreKeypad("${seats.find { it.id == focusSeat }?.name.orEmpty()} · раунд ${focusRow + 1}",
                scores[focusRow to focusSeat]?.let(::journalScore).orEmpty(), { commit(it); open = null }) {
                commit(it)
                val i = seats.indexOfFirst { s -> s.id == focusSeat }
                if (i + 1 < seats.size) focusSeat = seats[i + 1].id
                else { focusRow++; if (focusRow >= rounds && rounds < 100) rounds = focusRow + 1; focusSeat = seats.first().id }
            }
        }
        else -> Unit
    }
}

/** The journal is a leather ledger: its buttons stay leather (owner, 16.12); everywhere else on paper they are stamps. */
@Composable
internal fun JournalTool(games: List<GameDocument>, plays: List<PartyPlay>, players: List<PartyPlayer>, store: PartyJournal,
                         focus: String?, refresh: () -> Unit, back: () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(app.nastolki.prototype.ui.LocalLeatherButtons provides true) {
        JournalBook(games, plays, players, store, focus, refresh, back)
    }

@Composable
private fun JournalBook(games: List<GameDocument>, plays: List<PartyPlay>, players: List<PartyPlayer>, store: PartyJournal,
                        focus: String?, refresh: () -> Unit, back: () -> Unit) {
    val tabs = listOf("Партии", "Игроки", "Игры")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val sfx = rememberRoomSfx()
    val view = androidx.compose.ui.platform.LocalView.current
    var expanded by rememberSaveable(focus) { mutableStateOf(focus) }
    var add by rememberSaveable { mutableStateOf(false) }
    var addPlayer by rememberSaveable { mutableStateOf(false) }
    var removePlay by rememberSaveable { mutableStateOf<String?>(null) }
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
                PartyText(label, 16, Modifier.alpha(if (selected) 1f else .75f).clip(ribbon)
                    .background(Brush.verticalGradient(if (selected) listOf(Color(0xFFC33322), Color(0xFF8A1B10))
                        else listOf(Color(0xFF9A2418), Color(0xFF6E140C))))
                    .paperPress(role = Role.Tab) { if (tab != i) { sfx.play(Sfx.PAGE, .32f, .95f + i * .05f); view.feel(Feel.TICK) }; tab = i }.padding(start = 14.dp, end = 14.dp, top = 6.dp,
                        bottom = if (selected) 14.dp else 10.dp), Color(0xFFF6D9A8))
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            ReliefArt(Relief.PANEL, Modifier.matchParentSize())
            Column(Modifier.fillMaxSize().padding(start = 33.dp, end = 33.dp, top = 49.dp, bottom = 36.dp)) {
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    AnimatedContent(tab, transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(tween(260), .96f)) togetherWith (fadeOut(tween(160)) + scaleOut(tween(160), .96f))
                    }, label = "journal page") { page ->
                        Column {
                            when (page) {
                                0 -> PlaysPage(plays, expanded, { expanded = it }) { removePlay = it }
                                1 -> PeoplePage(plays, players, store, refresh) { addPlayer = true }
                                else -> GamesPage(plays, games)
                            }
                        }
                    }
                }
            }
        }
        PartyPlaque("Записать партию", R.drawable.room_quill, Modifier.padding(top = 6.dp)) { add = true }
    }
    if (add) WriteParty(games, players, store, refresh, null, emptyList(), close = { add = false },
        onSaved = { add = false; tab = 0; expanded = it; refresh() })
    if (addPlayer) PartyPlayerPicker(players, emptyList(), store, refresh, {}) { addPlayer = false }
    // As in the PWA journal: «Вычеркнуть партию» strikes it at once, no system dialog.
    LaunchedEffect(removePlay) { removePlay?.let { id -> store.erase(id); removePlay = null; refresh() } }
}

@Composable
private fun WriteParty(games: List<GameDocument>, players: List<PartyPlayer>, store: PartyJournal, refresh: () -> Unit,
                       start: ChosenGame?, people: List<PartyPlayer>, scores: List<Double?> = emptyList(),
                       winIndices: Set<Int> = emptySet(), frozenScore: Boolean = false, close: () -> Unit, onSaved: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<Editor?>(null) }
    var game by remember { mutableStateOf(start) }
    val seats = remember { mutableStateListOf<PartyPlayer>().also { it.addAll(people) } }
    val wins = remember { mutableStateListOf<String>().also { it.addAll(winIndices.mapNotNull { i -> people.getOrNull(i)?.id }) } }
    var note by rememberSaveable { mutableStateOf("") }
    var mins by rememberSaveable { mutableStateOf("") }
    var whenAt by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    PartyPaper(if (frozenScore) "Конец партии" else "Новая партия", close) {
        PaperPickField(game?.title, "Во что играли?") { pick = Editor.GAME }
        // «Когда» without the system date dialog: a day back or forward with brass arrows, as on a desk calendar.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PartyText("Когда", 16, color = partyInk)
            PaperButton("‹", { whenAt -= DAY_MS }, Modifier.width(48.dp), link = true, compact = true)
            PaperPickField(dayLabel(whenAt), "Когда", Modifier.weight(1f)) { whenAt = System.currentTimeMillis() }
            PaperButton("›", { whenAt = minOf(System.currentTimeMillis(), whenAt + DAY_MS) }, Modifier.width(48.dp), link = true, compact = true)
        }
        if (!frozenScore) PaperPickField(seats.takeIf { it.isNotEmpty() }?.let { "Кто играл — изменить" }, "Кто играл?") { pick = Editor.PLAYERS }
        if (seats.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            seats.forEach { p -> PaperChip((if (p.id in wins) "♛ " else "") + p.name, p.id in wins) { if (!wins.remove(p.id)) wins.add(p.id) } }
        }
        if (seats.isNotEmpty()) PartyText("Тап по игроку — отметить победителя", 13, color = partyInk)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PartyText("Минут", 16, color = partyInk)
            PaperField("", mins, { mins = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), number = true, placeholder = "—")
        }
        PaperField("", note, { note = it.take(500) }, multiline = true, placeholder = "Заметка (необязательно)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaperBrownButton("Отмена", close, Modifier.weight(1f), ghost = true)
            PaperBrownButton("Записать", {
                if (!saving) game?.let { g ->
                    val ps = seats.map { p -> PartySeat(p.id,p.name,p.color,scores.getOrNull(people.indexOfFirst { it.id == p.id }),p.id in wins) }
                    saving = true
                    scope.launch {
                        try { onSaved(store.record(g.id, g.title, whenAt, mins.toIntOrNull(), ps, note)) }
                        finally { saving = false }
                    }
                }
            }, Modifier.weight(1f), enabled = game != null && !saving)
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
        PaperField("", q, { q = it.take(240) }, placeholder = "Название игры…")
        match.forEach { g -> PaperListRow(g.title) { chosen(ChosenGame(g.id, g.title)) } }
        if (q.isNotBlank() && match.none { it.title.equals(q.trim(), true) })
            PaperListRow("«${q.trim()}» — нет на полке, записать так") { chosen(ChosenGame(null, q.trim())) }
        if (match.isEmpty() && q.isBlank()) PartyText("На полках пока пусто — впиши название.", 16, color = partyInk)
        PaperBrownButton("Отмена", close, Modifier.fillMaxWidth(), ghost = true)
    }
}

@Composable
private fun PartyPlayerPicker(players: List<PartyPlayer>, chosen: List<String>, store: PartyJournal, refresh: () -> Unit,
                              toggle: (PartyPlayer) -> Unit, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    PartyPaper("Кто играет", close) {
        if (players.isEmpty()) PartyText("Пока никого. Впиши имя — игрок запомнится со своим цветом.", 15, color = partyInk)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            players.forEach { p -> PaperChip(p.name, p.id in chosen) { toggle(p) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val add = {
                val input = name
                scope.launch {
                    store.addPlayer(input)?.also { p -> if (p.id !in chosen) toggle(p); refresh(); name = "" }
                }
                Unit
            }
            PaperField("", name, { name = it.take(40) }, Modifier.weight(1f), placeholder = "Новый игрок", onSubmit = add)
            PaperBrownButton("Добавить", add, enabled = name.isNotBlank())
        }
        PaperBrownButton("Готово", close, Modifier.fillMaxWidth(), ghost = true)
    }
}

@Composable
private fun PartyPaper(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // A paper sheet laid over the journal: stamps here, not the journal's leather (owner, 17.12: «не понял»).
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.runtime.CompositionLocalProvider(app.nastolki.prototype.ui.LocalLeatherButtons provides false) { ReliefLight {
        Box(Modifier.fillMaxWidth(.94f).widthIn(max = 400.dp).heightIn(max = 660.dp)) {
            ReliefArt(Relief.PANEL, Modifier.matchParentSize())
            // Inside the frame: a long list must not run over its lower edge.
            Column(Modifier.fillMaxWidth().padding(38.dp, 44.dp, 38.dp, 50.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PartyText(title, 26, color = partyInk, face = "marck_script")
                content()
            }
        }
        } }
    }
}


private const val DAY_MS = 86_400_000L

package app.nastolki.prototype.feature.filters

import app.nastolki.prototype.feature.room.home3d.homeHit
import app.nastolki.prototype.feature.room.home3d.homePrint
import app.nastolki.prototype.feature.room.home3d.homeObject
import app.nastolki.prototype.feature.room.home3d.LocalHomeRoom
import app.nastolki.prototype.ui.LocalPassage
import app.nastolki.prototype.ui.relief.Token
import app.nastolki.prototype.ui.relief.token
import app.nastolki.prototype.ui.paperPress
import androidx.compose.runtime.LaunchedEffect

import androidx.compose.runtime.remember
import app.nastolki.prototype.ui.liftOnPress

import androidx.compose.foundation.interaction.MutableInteractionSource

import app.nastolki.prototype.ui.roomTap

import app.nastolki.prototype.ui.Sfx

import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomTool
import app.nastolki.prototype.ui.medalInk
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomKurale
import app.nastolki.prototype.ui.roomTitle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.data.catalog.normalizeTitle
import kotlin.random.Random

internal data class TableFilters(
    val players: Int? = null, val minutes: Int? = null, val age: Int? = null, val level: Int? = null,
    val categories: List<String> = emptyList(), val played: Boolean? = null, val owner: String? = null,
) {
    val isEmpty get() = this == TableFilters()

    fun accepts(fields: GameFields, ownerId: String? = null): Boolean {
        if (owner != null && ownerId != owner) return false
        val minPlayers = fields.minPlayers.toIntOrNull()
        val maxPlayers = fields.maxPlayers.toIntOrNull()
        if (players != null) {
            if (maxPlayers != null && maxPlayers < players) return false
            if (players < 5 && minPlayers != null && minPlayers > players) return false
        }
        val time = fields.minMinutes.toIntOrNull() ?: fields.maxMinutes.toIntOrNull()
        if (minutes != null && time != null && time > minutes) return false
        val minAge = fields.minAge.toIntOrNull()
        if (age != null && minAge != null && minAge > age) return false
        val rank = fields.complexity.toDoubleOrNull()?.let { if (it < 2.2) 0 else if (it < 3.4) 1 else 2 }
        if (level != null && rank != null && rank != level) return false
        val tags = fields.categories.split(',').map(::normalizeTitle).toSet()
        if (categories.any { normalizeTitle(it) !in tags }) return false
        return played == null || (fields.played == "yes") == played
    }
}
internal val filtersSaver = listSaver<TableFilters, String>(
    save = { listOf("v2") + listOf(it.players, it.minutes, it.age, it.level, it.played, it.owner)
        .map { v -> v?.toString().orEmpty() } + it.categories },
    restore = {
        val v2 = it.firstOrNull() == "v2"
        val data = if (v2) it.drop(1) else it
        TableFilters(data[0].toIntOrNull(), data[1].toIntOrNull(), data[2].toIntOrNull(),
            data[3].toIntOrNull(), data.drop(if (v2) 6 else 5), data[4].toBooleanStrictOrNull(),
            if (v2) data[5].takeIf(String::isNotBlank) else null)
    },
)
internal data class RoomOwner(val id: String, val label: String)

/** «Чьи игры» on a shared shelf: everyone who has a box there, me («мои») first. */
internal fun roomOwners(pool: List<app.nastolki.prototype.data.catalog.GameDocument>, accountId: String?): List<RoomOwner> =
    pool.mapNotNull { item ->
        val raw = org.json.JSONObject(item.raw)
        raw.optString("ownerId").takeIf(String::isNotBlank)?.let { id ->
            RoomOwner(id, if (id == accountId) "мои" else raw.optString("ownerName").ifBlank { "?" })
        }
    }.distinctBy { it.id }.sortedWith(compareBy({ if (it.id == accountId) 0 else 1 }, { it.label }))

internal fun chooseRoomGame(games: List<GameDocument>, avoid: String?, rng: Random = Random.Default): GameDocument? {
    val pool = if (games.size > 1) games.filterNot { it.id == avoid } else games
    return pool.randomOrNull(rng)
}

internal enum class FilterKind(val title: String, val art: Int, val short: String) {
    PLAYERS("Сколько игроков", R.drawable.room_meeple, "Игроки"),
    MINUTES("Сколько есть времени", R.drawable.room_hourglass, "Время"),
    LEVEL("Сложность", R.drawable.room_weight, "Сложность"),
    AGE("Младшему игроку", R.drawable.room_tile, "возраст"),
    CATEGORY("Категории", R.drawable.room_cards, "Категории"),
    PLAYED("Играли?", R.drawable.room_medal, "Играли?"),
    OWNER("Чьи игры", R.drawable.room_medal, "чьи"),
}

@Composable
internal fun TableObjects(
    filters: TableFilters, onFilter: (FilterKind) -> Unit,
    onRoll: () -> Unit, diceProgress: State<Float>, enabled: Boolean, unit: Float, modifier: Modifier,
    owners: List<RoomOwner> = emptyList(),
) {
    val itemTap = roomTap(Sfx.CLOTH, .3f)
    val dieTap = roomTap(Sfx.FELT, .4f, 1.1f)
    val home = LocalHomeRoom.current
    val hasOwners = owners.size > 1
    val art = pwaTableArt(hasOwners)
    val kinds = listOf(FilterKind.PLAYERS, FilterKind.MINUTES, FilterKind.LEVEL, FilterKind.AGE, FilterKind.CATEGORY, FilterKind.PLAYED) +
        (if (hasOwners) listOf(FilterKind.OWNER) else emptyList())
    val values = listOf(
        filters.players?.let { if (it == 5) "5+ игроков" else "$it ${if (it == 1) "игрок" else "игрока"}" },
        filters.minutes?.let { "до $it мин" },
        filters.level?.let { listOf("лёгкие", "средние", "сложные")[it] },
        filters.age?.let { "с $it лет" },
        filters.categories.takeIf { it.isNotEmpty() }?.let { if (it.size == 1) it.first() else "${it.size} категории" },
        filters.played?.let { if (it) "играли" else "не играли" },
        owners.firstOrNull { it.id == filters.owner }?.label,
    )
    Row(modifier, horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.Bottom) {
        kinds.forEachIndexed { index, kind ->
            val value = values[index]
            val label = listOf("игроки", "время", "сложность", "возраст", "категории", "играли", "чьи")[index]
            val mesh = listOf("Meeple", "Hourglass", "Weight", "Age", "Cards", "Played", "Owner")[index]
            val press = remember(kind) { MutableInteractionSource() }
            val faded = if (value == null && !filters.isEmpty) .55f else 1f
            Column(Modifier.width((art.slotWidth * unit).dp).height((58 * unit).dp)
                .alpha(faded)
                .homeHit(.60f, enabled, mesh) { itemTap(); onFilter(kind) }
                .liftOnPress(press, 4.dp, .06f)
                .semantics { contentDescription = label }
                .clickable(press, null, role = Role.Button, enabled = enabled) { itemTap(); onFilter(kind) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                val isMedal = kind == FilterKind.PLAYED || kind == FilterKind.OWNER
                val imageBox = if (isMedal) {
                    Modifier.padding(vertical = (art.medalMargin * unit).dp).size((art.medalSize * unit).dp)
                } else {
                    Modifier.width((art.slotWidth * unit).dp).height((art.imageHeight * unit).dp)
                }
                Box(imageBox, contentAlignment = Alignment.Center) {
                    RoomArt(kind.art, Modifier.matchParentSize().homeObject(mesh, .60f, .125f,
                        light = faded, lit = true))
                    if (isMedal) {
                        Text(if (kind == FilterKind.OWNER) "☺" else "✓", Modifier.homePrint(.60f, mesh, faded),
                            style = roomCaption.copy(fontSize = (art.medalGlyphSize * unit).sp,
                                shadow = null, color = medalInk, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                    }
                }
                val caption = Modifier.homePrint(.60f, mesh, faded).padding(top = (2 * unit).dp)
                if (value == null) {
                    PwaTableCaption(label, hasOwners, unit, caption)
                } else {
                    Text(value, caption.background(
                        Brush.verticalGradient(listOf(Color(0xFFF6D894), Color(0xFFC9973F))),
                        RoundedCornerShape(10.dp),
                    ).padding(horizontal = 4.dp), style = roomCaption.copy(
                        fontSize = (11.5f * unit).sp, fontFamily = roomKurale,
                        shadow = null, color = medalInk,
                    ), maxLines = 1)
                }
            }
        }
        Column(Modifier.width((art.slotWidth * unit).dp).height((56 * unit).dp)
            .semantics { contentDescription = "случайно" }
            .homeHit(.60f, enabled, "Die") { dieTap(); onRoll() }
            .paperPress(enabled, label = "Случайная игра") { dieTap(); onRoll() },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
            val spin = if (home == null) 0f else diceProgress.value
            RoomArt(R.drawable.room_die, Modifier.size((art.dieSize * unit).dp)
                .homeObject("Die", .60f, .15f, lit = true, angle = -(6f * Math.PI.toFloat()) * spin).graphicsLayer {
                val t = diceProgress.value
                rotationZ = if (home?.shown == true) 0f else 1080f * t
                scaleX = 1f + .35f * (1f - kotlin.math.abs(2f * t - 1f))
                scaleY = scaleX
            })
            // The caption gets the height its neighbours have left; with more, the die and its word stood above the line.
            PwaTableCaption("случайно", hasOwners, unit,
                Modifier.homePrint(.60f, "Die").padding(top = (2 * unit).dp).height(((56 - art.imageHeight) * unit).dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TableFilterTray(
    kind: FilterKind, filters: TableFilters, tags: List<String>, games: List<GameDocument>,
    change: (TableFilters) -> Unit, close: () -> Unit, owners: List<RoomOwner> = emptyList(),
) {
    val tray = RoundedCornerShape(16.dp)
    val cream = Color(0xFFFFE3A3)
    val dark = Color(0xFF3A1D06)
    val gold = Color(0xFFE8BE6E)
    fun choose(next: TableFilters) {
        change(next)
        if (kind != FilterKind.CATEGORY) close()
    }
    // The tray rises off the felt, growing from its pointer; a leaving one is in nobody's way.
    val passage = LocalPassage.current
    val stays = passage?.leaving != true
    BackHandler(stays, onBack = close)
    BoxWithConstraints(Modifier.fillMaxSize().semantics { paneTitle = kind.title }) {
        val l = RoomLayout(maxWidth.value, maxHeight.value)
        val u = l.unit
        val closeTray by rememberUpdatedState(close)
        // Taps outside the tray close it (like the PWA veil), except on the strip of filter objects: the dismiss
        // surface leaves that strip open, so a tap there reaches the objects and switches to another filter
        // (the owner sets several in a row); the same one keeps it open.
        if (stays) Box(Modifier.fillMaxWidth().height(l.felt.top.dp).pointerInput(Unit) { detectTapGestures { closeTray() } })
        if (stays) Box(Modifier.fillMaxSize().padding(top = l.felt.bottom.dp).pointerInput(Unit) { detectTapGestures { closeTray() } })
        val anchor = l.felt.top - 10f * u
        val margin = ((maxWidth.value - 390f * u) / 2f + 14f * u).dp
        val pointer = (kind.ordinal + .5f) / if (owners.size > 1) 8f else 7f
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(anchor.dp)
            .padding(horizontal = margin), verticalArrangement = Arrangement.Bottom) {
            Column(Modifier.fillMaxWidth()
                .graphicsLayer {
                    val k = passage?.eased ?: 1f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(pointer, 1f)
                    scaleX = .9f + .1f * k; scaleY = .82f + .18f * k
                    translationY = (1f - k) * 18.dp.toPx()
                    alpha = k.coerceIn(0f, 1f)
                }
                .token(Token.TRAY, painted = Modifier.border(1.dp, gold, tray)
                    .background(Brush.verticalGradient(listOf(Color(0xFF3B1D0B), Color(0xFF24110A))), tray))
                .then(if (stays) Modifier.clickable(indication = null, interactionSource = null) {} else Modifier)
                .padding(horizontal = (14 * u).dp, vertical = (12 * u).dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(kind.title, Modifier.padding(bottom = 8.dp), style = roomTitle.copy(color = cream, fontSize = (24 * u).sp))
                // The room under the last row is for the shadows of its tokens, the list would cut them.
                FlowRow(Modifier.fillMaxWidth().heightIn(max = 236.dp).verticalScroll(rememberScrollState()).padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (kind) {
                        FilterKind.PLAYERS -> listOf(1, 2, 3, 4, 5).forEach { v ->
                            Choice(if (v == 5) "5+" else v.toString(), filters.players == v) { choose(filters.copy(players = v.takeUnless { it == filters.players })) }
                        }
                        FilterKind.MINUTES -> listOf(20, 45, 90).forEach { v ->
                            Choice("до $v мин", filters.minutes == v) { choose(filters.copy(minutes = v.takeUnless { it == filters.minutes })) }
                        }
                        FilterKind.LEVEL -> listOf("лёгкие", "средние", "сложные").forEachIndexed { v, label ->
                            Choice(label, filters.level == v) { choose(filters.copy(level = v.takeUnless { it == filters.level })) }
                        }
                        FilterKind.AGE -> listOf(8, 10, 12).forEach { v ->
                            Choice("$v+", filters.age == v) { choose(filters.copy(age = v.takeUnless { it == filters.age })) }
                        }
                        FilterKind.PLAYED -> listOf(true, false).forEach { v ->
                            Choice(if (v) "играли" else "не играли", filters.played == v) {
                                choose(filters.copy(played = v.takeUnless { it == filters.played }))
                            }
                        }
                        FilterKind.OWNER -> owners.forEach { v ->
                            Choice(v.label, filters.owner == v.id) { choose(filters.copy(owner = v.id.takeUnless { it == filters.owner })) }
                        }
                        FilterKind.CATEGORY -> {
                            if (tags.isEmpty()) Text("У игр пока нет категорий.", color = cream)
                            tags.forEach { tag ->
                                val withTag = (filters.categories + tag).distinct()
                                val categoryOnly = TableFilters(categories = withTag)
                                val count = games.count { categoryOnly.accepts(it.fields()) }
                                Choice(tag, tag in filters.categories, count) {
                                    change(filters.copy(categories = if (tag in filters.categories) filters.categories - tag else withTag))
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Choice("любые", false) {
                        change(when (kind) {
                            FilterKind.PLAYERS -> filters.copy(players = null)
                            FilterKind.MINUTES -> filters.copy(minutes = null)
                            FilterKind.LEVEL -> filters.copy(level = null)
                            FilterKind.AGE -> filters.copy(age = null)
                            FilterKind.CATEGORY -> filters.copy(categories = emptyList())
                            FilterKind.PLAYED -> filters.copy(played = null)
                            FilterKind.OWNER -> filters.copy(owner = null)
                        })
                        close()
                    }
                    RoomTool("готово", close, Modifier.width(89.dp).height(42.dp), red = true)
                }
            }
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                val x = size.width * pointer
                drawPath(Path().apply { moveTo(x - size.height, 0f); lineTo(x + size.height, 0f); lineTo(x, size.height)
                    // `this.`: a bare close() here resolves to the tray's close parameter and shut the tray on every frame.
                    this.close()
                }, dark)
            }
        }
    }
}

@Composable
private fun Choice(text: String, current: Boolean, count: Int? = null, click: () -> Unit) {
    val tap = roomTap(Sfx.TOKEN, .2f, if (current) .9f else 1.12f)
    val shape = RoundedCornerShape(22.dp)
    val gold = Color(0xFFE8BE6E)
    val brush = if (current) Brush.verticalGradient(listOf(Color(0xFFF6D894), Color(0xFFC9973F)))
        else Brush.verticalGradient(listOf(Color(0xFF28140B), Color(0xFF231009)))
    Box(
        Modifier.heightIn(min = 39.dp).widthIn(min = 48.dp)
            .token(if (current) Token.CHOSEN else Token.CHOICE, painted = Modifier.border(1.dp, gold.copy(alpha = .65f), shape)
                .background(brush, shape)).toggleable(current, role = Role.RadioButton) { tap(); click() }
            .padding(horizontal = 10.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (current) Color(0xFF3A1D06) else Color(0xFFF3CE80)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = roomCaption.copy(fontSize = 18.sp, shadow = null, color = ink))
            if (count != null) Text(count.toString(), style = roomCaption.copy(fontSize = 13.sp, shadow = null, color = ink))
        }
    }
}

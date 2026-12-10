package app.nastolki.prototype.room

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.R
import app.nastolki.prototype.catalog.GameDocument
import app.nastolki.prototype.catalog.GameFields
import app.nastolki.prototype.catalog.normalizeTitle
import kotlin.random.Random

internal data class TableFilters(
    val players: Int? = null, val minutes: Int? = null, val age: Int? = null, val level: Int? = null,
    val categories: List<String> = emptyList(), val played: Boolean? = null,
) {
    val isEmpty get() = this == TableFilters()

    fun accepts(fields: GameFields): Boolean {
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
    save = { listOf(it.players, it.minutes, it.age, it.level, it.played).map { v -> v?.toString().orEmpty() } + it.categories },
    restore = { TableFilters(it[0].toIntOrNull(), it[1].toIntOrNull(), it[2].toIntOrNull(), it[3].toIntOrNull(),
        it.drop(5), it[4].toBooleanStrictOrNull()) },
)

internal fun chooseRoomGame(games: List<GameDocument>, avoid: String?, rng: Random = Random.Default): GameDocument? {
    val pool = if (games.size > 1) games.filterNot { it.id == avoid } else games
    return pool.randomOrNull(rng)
}

internal enum class FilterKind(val title: String, val art: Int, val short: String) {
    PLAYERS("Сколько игроков?", R.drawable.room_meeple, "Игроки"),
    MINUTES("Сколько времени?", R.drawable.room_hourglass, "Время"),
    LEVEL("Какая сложность?", R.drawable.room_weight, "Сложность"),
    AGE("Возраст игрока", R.drawable.room_tile, "Возраст"),
    CATEGORY("Какие категории?", R.drawable.room_cards, "Категории"),
    PLAYED("Какие игры показать?", R.drawable.room_medal, "Игранность"),
}

@Composable
internal fun TableObjects(
    filters: TableFilters, hitText: String?, onFilter: (FilterKind) -> Unit,
    onRoll: () -> Unit, reset: () -> Unit, modifier: Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            val kinds = listOf(FilterKind.PLAYERS, FilterKind.MINUTES, FilterKind.LEVEL, FilterKind.AGE, FilterKind.CATEGORY)
            val values = listOf(
                filters.players?.let { if (it == 5) "5+" else it.toString() },
                filters.minutes?.let { "$it м" },
                filters.level?.let { listOf("Лёгкая", "Средняя", "Сложная")[it] },
                filters.age?.let { "$it+" },
                filters.categories.size.takeIf { it > 0 }?.toString(),
            )
            kinds.forEachIndexed { index, kind ->
                RoomTool(values[index] ?: kind.short, { onFilter(kind) }, Modifier.weight(1f), icon = kind.art)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            RoomTool(if (filters.played == null) "Игранность" else if (filters.played) "Сыгранные" else "Не играли",
                { onFilter(FilterKind.PLAYED) }, Modifier.height(46.dp).width(107.dp))
            if (hitText != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(hitText, style = roomCaption)
                if (!filters.isEmpty) TextButton(onClick = reset, contentPadding = PaddingValues(0.dp)) { Text("Сбросить", color = goldText) }
            }
            RoomTool("Кубик", onRoll, Modifier.width(64.dp), icon = R.drawable.room_die)
        }
    }
}

@Composable
internal fun TableFilterDialog(
    kind: FilterKind, filters: TableFilters, tags: List<String>,
    change: (TableFilters) -> Unit, close: () -> Unit,
) {
    fun select(next: TableFilters) { change(next); close() }
    AlertDialog(
        onDismissRequest = close, title = { Text(kind.title) },
        text = {
            Column(Modifier.heightIn(max = 310.dp).verticalScroll(rememberScrollState())) {
                when (kind) {
                    FilterKind.PLAYERS -> {
                        Choice("Любое количество", filters.players == null) { select(filters.copy(players = null)) }
                        listOf(1, 2, 3, 4, 5).forEach { value ->
                            Choice(if (value == 5) "5 и больше" else value.toString(), filters.players == value) { select(filters.copy(players = value)) }
                        }
                    }
                    FilterKind.MINUTES -> {
                        Choice("Любая длительность", filters.minutes == null) { select(filters.copy(minutes = null)) }
                        listOf(20, 45, 90).forEach { value ->
                            Choice("До $value мин", filters.minutes == value) { select(filters.copy(minutes = value)) }
                        }
                    }
                    FilterKind.LEVEL -> {
                        Choice("Любая сложность", filters.level == null) { select(filters.copy(level = null)) }
                        listOf("Лёгкая", "Средняя", "Сложная").forEachIndexed { value, label ->
                            Choice(label, filters.level == value) { select(filters.copy(level = value)) }
                        }
                    }
                    FilterKind.AGE -> {
                        Choice("Любой возраст", filters.age == null) { select(filters.copy(age = null)) }
                        listOf(8, 10, 12).forEach { value ->
                            Choice("Игроку $value лет", filters.age == value) { select(filters.copy(age = value)) }
                        }
                    }
                    FilterKind.PLAYED -> {
                        Choice("Все", filters.played == null) { select(filters.copy(played = null)) }
                        Choice("Уже играли", filters.played == true) { select(filters.copy(played = true)) }
                        Choice("Ещё не играли", filters.played == false) { select(filters.copy(played = false)) }
                    }
                    FilterKind.CATEGORY -> {
                        if (tags.isEmpty()) Text("У игр пока нет категорий.")
                        tags.forEach { tag ->
                            val checked = tag in filters.categories
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 49.dp).toggleable(checked, role = Role.Checkbox) {
                                    change(filters.copy(categories = if (checked) filters.categories - tag else filters.categories + tag))
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null)
                                Text(tag, Modifier.padding(start = 10.dp))
                            }
                        }
                        if (filters.categories.isNotEmpty()) TextButton(onClick = { change(filters.copy(categories = emptyList())) }) { Text("Сбросить категории") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Готово") } },
    )
}

@Composable
private fun Choice(text: String, current: Boolean, click: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 49.dp).toggleable(current, role = Role.RadioButton) { click() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = current, onClick = null)
        Text(text, Modifier.padding(start = 10.dp))
    }
}

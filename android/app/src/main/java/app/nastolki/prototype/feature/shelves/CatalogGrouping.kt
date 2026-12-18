package app.nastolki.prototype.feature.shelves

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.catalog.CatalogStore
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GroupAction
import app.nastolki.prototype.data.catalog.GroupHints
import app.nastolki.prototype.data.catalog.GroupSuggestion
import app.nastolki.prototype.data.catalog.groupChanges
import app.nastolki.prototype.data.catalog.suggestGroups
import app.nastolki.prototype.data.lookup.LookupClient
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.PaperField
import app.nastolki.prototype.ui.paperInk

/** Сборка в картотеке (PWA CatalogSheet): отмечаем игры → «серия» (название) или «дополнения» (какая основная). */
internal sealed interface GroupMode {
    val sel: List<String>
    data class Pick(override val sel: List<String>) : GroupMode
    data class Name(override val sel: List<String>, val name: String) : GroupMode
    data class Base(override val sel: List<String>) : GroupMode
}

private val hintInk = Color(0xFF5A3416)

internal fun hintText(s: GroupSuggestion): String = when (s) {
    is GroupSuggestion.Dlc -> {
        val names = s.dlc.joinToString(", ") { "«${it.title}»" }
        "$names — ${if (s.dlc.size > 1) "дополнения" else "дополнение"} к «${s.base.title}». Убрать в её коробку?"
    }
    is GroupSuggestion.Series -> "Похоже, это одна серия: ${s.games.joinToString(", ") { "«${it.title}»" }}. Собрать в одну стопку?"
}

/** Подсказка по BGG на бумаге с пунктирной рамкой: «собрать» / «не надо». */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupHint(s: GroupSuggestion, onAccept: () -> Unit, onDismiss: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
        .background(Color(0x59FFF8E6), RoundedCornerShape(6.dp)).border(1.dp, Color(0x8C7A4A22), RoundedCornerShape(6.dp))
        .padding(horizontal = 10.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(hintText(s), style = paperInk.copy(fontSize = 12.5.sp, lineHeight = 16.sp, color = hintInk, textAlign = TextAlign.Center))
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            PaperButton(if (s is GroupSuggestion.Dlc) "убрать в коробку" else "собрать", onAccept, link = true, small = true)
            PaperButton("не надо", onDismiss, link = true, small = true)
        }
    }
}

/** Кнопки режима сборки под заголовком. canUngroup — среди отмеченных есть серия или дополнения. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupBar(mode: GroupMode, canUngroup: Boolean, onMode: (GroupMode?) -> Unit, onSeries: (String) -> Unit, onUngroup: () -> Unit) {
    val row = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    val spaced = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    when (mode) {
        is GroupMode.Pick -> FlowRow(row, horizontalArrangement = spaced, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PaperButton("серия", { onMode(GroupMode.Name(mode.sel, "")) }, enabled = mode.sel.size >= 2, link = true, small = true)
            PaperButton("дополнения", { onMode(GroupMode.Base(mode.sel)) }, enabled = mode.sel.size >= 2, link = true, small = true)
            PaperButton("разгруппировать", onUngroup, enabled = canUngroup, link = true, small = true)
            PaperButton("готово", { onMode(null) }, link = true, small = true)
        }
        is GroupMode.Base -> FlowRow(row, horizontalArrangement = spaced) {
            PaperButton("назад", { onMode(GroupMode.Pick(mode.sel)) }, link = true, small = true)
        }
        is GroupMode.Name -> Column(row) {
            PaperField("", mode.name, { onMode(mode.copy(name = it.take(60))) }, placeholder = "Название серии",
                onSubmit = { if (mode.name.isNotBlank()) onSeries(mode.name) })
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = spaced) {
                PaperButton("собрать", { onSeries(mode.name) }, enabled = mode.name.isNotBlank(), link = true, small = true)
                PaperButton("отмена", { onMode(null) }, link = true, small = true)
            }
        }
    }
}

internal fun groupTitle(mode: GroupMode?): String? = when (mode) {
    is GroupMode.Pick -> if (mode.sel.isEmpty()) "Отметь игры, которые собрать вместе" else "Отмечено: ${mode.sel.size} ${plural(mode.sel.size, "игра", "игры", "игр")}"
    is GroupMode.Base -> "Какая из отмеченных — основная игра?"
    is GroupMode.Name -> "Как назвать серию?"
    null -> null
}

/**
 * Подсказки по BGG и запись сборки для картотеки. BGG спрашиваем, только пока картотека открыта, и только
 * о новых играх (или старше двух недель); ошибки сети молча пропускаем — подсказки не главное.
 */
@Composable
internal fun rememberIndexGrouping(
    store: CatalogStore, own: List<GameDocument>, pool: List<GameDocument>, ownIds: Set<String>, indexOpen: Boolean,
    onWritten: (String) -> Unit,
): IndexGrouping {
    val context = LocalContext.current
    val hints = remember(context) { GroupHints(context) }
    var links by remember { mutableStateOf(hints.links()) }
    var dismissed by remember { mutableStateOf(hints.dismissed()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(indexOpen, own) {
        if (!indexOpen) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val need = hints.stale(own.mapNotNull { it.bggId }, now)
        if (need.isEmpty()) return@LaunchedEffect
        try {
            hints.remember(LookupClient().bggLinks(need), now)
            links = hints.links()
        } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
    val suggestion = remember(own, links, dismissed) { suggestGroups(own, links, dismissed).firstOrNull() }
    val latestPool by rememberUpdatedState(pool)
    return IndexGrouping(ownIds, suggestion, onDismiss = { dismissed = hints.dismiss(it.key) }) { action ->
        scope.launch {
            try {
                store.group(groupChanges(action, latestPool, ownIds))
                onWritten(when (action) {
                    is GroupAction.MakeSeries -> "Серия «${action.name.trim()}» собрана в одну стопку"
                    is GroupAction.MakeDlc -> {
                        val n = action.ids.count { it != action.base && it in ownIds }
                        "$n ${plural(n, "дополнение", "дополнения", "дополнений")} — в коробке «${latestPool.firstOrNull { it.id == action.base }?.title.orEmpty()}»"
                    }
                    is GroupAction.Ungroup -> "Каждая игра снова сама по себе"
                })
            } catch (e: CancellationException) { throw e } catch (_: Exception) { onWritten("Не удалось собрать игры") }
        }
    }
}

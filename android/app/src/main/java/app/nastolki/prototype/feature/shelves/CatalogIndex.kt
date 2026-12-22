package app.nastolki.prototype.feature.shelves

import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.liftOnPress

import androidx.compose.foundation.interaction.MutableInteractionSource

import app.nastolki.prototype.ui.roomTap

import app.nastolki.prototype.ui.Sfx

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.CatalogEntry
import app.nastolki.prototype.data.catalog.CatalogItem
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GroupAction
import app.nastolki.prototype.data.catalog.GroupSuggestion
import app.nastolki.prototype.data.catalog.catalogItems
import app.nastolki.prototype.data.catalog.commonTitle
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomKurale
import app.nastolki.prototype.ui.roomSerif
import kotlinx.coroutines.launch

/** Visible top edge of every card in a stack (PWA --st). */
private val STRIP = 54.dp
/** The next card's rounded corners show a little of this one below its strip. */
private val CORNER = 26.dp
/** How far up a card's soft shadow reaches on the one behind it. */
private val SHADE = 11.dp
private val titleInk = Color(0xFF26140A)
private val metaInk = Color(0xFF6E4220)
private val tabInk = Color(0xFF4A2606)

/** One card in a stack: a game (sub = inside a series or under its base game) or a series header. */
private sealed interface IndexRow { val key: String }
private data class GameRow(val game: GameDocument, val sub: Boolean, val dlc: Int) : IndexRow { override val key get() = game.id }
private data class SeriesRow(val item: CatalogItem.Series, val open: Boolean) : IndexRow { override val key get() = "s:${item.key}" }

private val IndexRow.indented get() = this is GameRow && sub

private fun rowsOf(items: List<CatalogItem>, open: Set<String>, picking: Boolean): List<IndexRow> = items.flatMap { item ->
    fun entry(e: CatalogEntry, sub: Boolean) = listOf(GameRow(e.game, sub, e.dlc.size)) +
        if (picking) e.dlc.map { GameRow(it, true, 0) } else emptyList()
    when (item) {
        is CatalogItem.Single -> entry(item.entry, false)
        is CatalogItem.Series -> {
            val expanded = picking || item.key in open
            listOf(SeriesRow(item, expanded)) + if (expanded) item.entries.flatMap { entry(it, true) } else emptyList()
        }
    }
}

/** Everything the drawer needs to group games (PWA CatalogSheet props). */
internal class IndexGrouping(
    val mine: Set<String>, val suggestion: GroupSuggestion?,
    val onDismiss: (GroupSuggestion) -> Unit, val onGroup: (GroupAction) -> Unit,
)

/**
 * Картотека as in the PWA: a drawer of cards. Each letter is its own stack; the first card of a stack is the
 * divider with the brass tab and the letter, the rest overlap so only their top edge (title and the players /
 * minutes column) shows. A series is one card under its own letter and opens in place; add-ons sit in their game.
 */
@Composable
internal fun CatalogIndex(
    games: List<GameDocument>, shown: Set<String>?, total: Int, state: LazyListState, grouping: IndexGrouping,
    onOpen: (GameDocument) -> Unit, onResetFilters: () -> Unit, modifier: Modifier = Modifier,
) {
    var mode by remember { mutableStateOf<GroupMode?>(null) }
    var open by remember { mutableStateOf(emptySet<String>()) }
    val picking = mode != null
    val items = remember(games, shown, picking) { catalogItems(games, if (picking) null else shown) }
    val sections = remember(items, open, picking) { itemSections(items).map { (l, list) -> l to rowsOf(list, open, picking) } }
    val shownCount = remember(items) { items.sumOf { if (it is CatalogItem.Series) it.entries.size else 1 } }
    val byId = remember(games) { games.associateBy { it.id } }
    val scope = rememberCoroutineScope()
    // Only the stacks in sight when the drawer opens settle in; scrolling later must not replay it.
    val openedAt = remember { state.firstVisibleItemIndex }
    val seen = remember { mutableSetOf<String>() }
    val sway = rememberCardSway()
    fun tap(row: IndexRow) {
        val m = mode
        when {
            row is SeriesRow -> if (m == null) open = if (row.item.key in open) open - row.item.key else open + row.item.key
            row !is GameRow -> Unit
            m == null -> onOpen(row.game)
            row.game.id !in grouping.mine -> Unit
            m is GroupMode.Base -> if (row.game.id in m.sel) { grouping.onGroup(GroupAction.MakeDlc(m.sel, row.game.id)); mode = null }
            m is GroupMode.Pick -> mode = GroupMode.Pick(if (row.game.id in m.sel) m.sel - row.game.id else m.sel + row.game.id)
        }
    }
    fun nameFor(ids: List<String>, suggested: String? = null) {
        val picked = ids.mapNotNull(byId::get)
        mode = GroupMode.Name(ids, suggested ?: picked.firstNotNullOfOrNull { it.series } ?: commonTitle(picked.map { it.title }).orEmpty())
    }
    Column(modifier) {
        Subtitle(shownCount, total, shown != null, mode, grouping.mine.size > 1, onResetFilters) { mode = GroupMode.Pick(emptyList()) }
        mode?.let { m ->
            GroupBar(m, m.sel.any { id -> byId[id]?.series != null || byId[id]?.expansionOf != null || games.any { it.expansionOf == id } },
                onMode = { next -> if (next is GroupMode.Name && m is GroupMode.Pick) nameFor(next.sel) else mode = next },
                onSeries = { grouping.onGroup(GroupAction.MakeSeries(m.sel, it)); mode = null },
                onUngroup = { grouping.onGroup(GroupAction.Ungroup(m.sel)); mode = null })
        }
        val hint = grouping.suggestion
        if (mode == null && hint != null) GroupHint(hint, onAccept = {
            when (hint) {
                is GroupSuggestion.Dlc -> grouping.onGroup(GroupAction.MakeDlc(hint.dlc.map { it.id } + hint.base.id, hint.base.id))
                is GroupSuggestion.Series -> nameFor(hint.games.map { it.id }, hint.name)
            }
        }, onDismiss = { grouping.onDismiss(hint) })
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxHeight().nestedScroll(sway),
                contentPadding = PaddingValues(top = 2.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (sections.isEmpty()) item("empty") { EmptyDrawer(total > 0) }
                itemsIndexed(sections, key = { _, it -> "section:${it.first}" }) { index, (letter, rows) ->
                    val step = index - openedAt
                    val enter = step in 0..5 && seen.add(letter)
                    CardStack(letter, rows, last = letter == sections.last().first, mode, grouping.mine, sway, ::tap,
                        Modifier.settleIn(if (enter) step else -1))
                }
            }
            if (sections.size > 6) Column(Modifier.width(25.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally) {
                sections.forEachIndexed { index, (letter, _) ->
                    val latin = letter == LATIN_SECTION
                    Text(letter, Modifier.paperPress(label = "К букве $letter") {
                        scope.launch { state.animateScrollToItem(index) }
                    }.padding(top = if (latin) 5.dp else 0.dp),
                        style = paperInk.copy(fontFamily = roomKurale, color = Color(0xFF8A3416),
                            fontSize = if (latin) 11.sp else 15.5.sp, lineHeight = if (latin) 14.sp else 20.sp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Subtitle(shown: Int, total: Int, filtered: Boolean, mode: GroupMode?, canGroup: Boolean, onReset: () -> Unit, onGroup: () -> Unit) {
    val style = paperInk.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF5E3412), textAlign = TextAlign.Center)
    val link = style.copy(color = Color(0xFF8A3416))
    // Wraps by whole pieces: in a plain row the link was squeezed into a column of letters at a large phone font.
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.Center) {
        val title = groupTitle(mode)
        when {
            title != null -> Text(title, style = style)
            filtered -> {
                Text("Подходит $shown из $total · ", style = style)
                Text("показать все", Modifier.paperPress(onClick = onReset), style = link)
            }
            else -> {
                Text("$total ${plural(total, "игра", "игры", "игр")} по алфавиту", style = style)
                if (canGroup) Text(" · сгруппировать", Modifier.paperPress(label = "Сгруппировать игры", onClick = onGroup), style = link)
            }
        }
    }
}

@Composable
private fun CardStack(letter: String, rows: List<IndexRow>, last: Boolean, mode: GroupMode?, mine: Set<String>,
    sway: CardSway, onTap: (IndexRow) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val w = maxWidth
        val lead = w * .083f
        val tops = rows.indices.map { i -> if (i == 0) 0.dp else lead + STRIP * i }
        val height = if (last) tops.last() + if (rows.size == 1) w * .6f else w * .525f
        else tops.last() + STRIP + if (rows.size == 1) lead else 0.dp
        Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))) {
            rows.forEachIndexed { i, row -> IndexCard(row, if (i == 0) letter else null, w, tops[i], mode, mine,
                covered = rows.getOrNull(i + 1)?.let { !it.indented || row.indented } == true, sway, onTap) }
            if (!last) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = w * .035f).height(5.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x47461C0A)))))
        }
    }
}

@Composable
private fun IndexCard(row: IndexRow, tab: String?, w: Dp, top: Dp, mode: GroupMode?, mine: Set<String>, covered: Boolean, sway: CardSway, onTap: (IndexRow) -> Unit) {
    val tap = roomTap(Sfx.CARD, .34f)
    val press = remember(row.key) { MutableInteractionSource() }
    val h = if (tab != null) w * .6f else w * .525f
    val indent = if (row.indented) 14.dp else 0.dp
    val dim = mode != null && row is GameRow && row.game.id !in mine
    // Soft shadow of this card on the one above it (PWA drop-shadow 0 -2px 3px).
    if (top > 0.dp) Box(Modifier.offset(x = indent, y = top - SHADE).width(w - indent).padding(horizontal = w * .03f).height(SHADE + 3.dp)
        .background(Brush.verticalGradient(0f to Color.Transparent, .55f to Color(0x1F281405), 1f to Color(0x73281405))))
    // The stack is lower than the card: the card keeps its height and is cut, not squeezed.
    Box(Modifier.offset(x = indent, y = top).width(w - indent).wrapContentHeight(Alignment.Top, unbounded = true).height(h).tipped(sway).graphicsLayer { alpha = if (dim) .55f else 1f }
        .liftOnPress(press, 3.dp, .015f)
        .clickable(press, null, role = Role.Button, onClickLabel = if (row is SeriesRow) "Открыть серию" else "Открыть игру") { tap(); onTap(row) }) {
        ReliefArt(if (tab != null) Relief.DIVIDER else Relief.CARD, Modifier.fillMaxSize(), if (covered) STRIP + CORNER else Dp.Infinity)
        // PWA positions the tab in % of the card box (600:315), not of the taller divider picture.
        if (tab != null) Box(Modifier.offset(x = w * .216f, y = w * .525f * .054f).size(w * .162f, w * .525f * .096f), contentAlignment = Alignment.Center) {
            val latin = tab == LATIN_SECTION
            Text(tab, Modifier.wrapContentHeight(unbounded = true), maxLines = 1, style = paperInk.copy(fontFamily = roomKurale, color = tabInk, fontSize = if (latin) 11.sp else 14.sp, lineHeight = 14.sp,
                textAlign = TextAlign.Center, shadow = Shadow(Color(0xA6FFECAA), androidx.compose.ui.geometry.Offset(0f, 1.5f), 0f)))
        }
        val line = Modifier.padding(start = 16.dp, end = 16.dp, top = (if (tab != null) w * .083f else 0.dp) + 6.dp)
        when (row) {
            is GameRow -> CardLine(row.game, row.dlc, if (mode != null && row.game.id in mine) row.game.id in mode.sel else null, line)
            is SeriesRow -> SeriesLine(row.item, row.open, line)
        }
    }
}

/** [checked] — null outside the grouping mode (no check circle). */
@Composable
private fun CardLine(game: GameDocument, dlc: Int, checked: Boolean?, modifier: Modifier) {
    val f = game.fields()
    Row(modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (checked != null) Box(Modifier.size(16.dp).border(1.5.dp, Color(0xFF7A4A22), CircleShape)
            .background(if (checked) Color(0x59E8B64C) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
            if (checked) Text("✓", style = paperInk.copy(fontSize = 12.sp, lineHeight = 12.sp, color = Color(0xFF8A1F10)))
        }
        CardTitle(game.title, Modifier.weight(1f), if (checked == null && dlc > 0) " +$dlc" else "")
        Column(Modifier.widthIn(min = 84.dp), horizontalAlignment = Alignment.End) {
            MetaValue(range(f.minPlayers, f.maxPlayers), " игр.")
            MetaValue(range(f.minMinutes, f.maxMinutes), " мин")
        }
    }
}

/**
 * The title on a card, whole (owner, 18.12: «Архитекторы Западного коро…» was cut): one line, shrinking from 18.5sp
 * to 16; if it is still too long, two lines from 16sp down to 12. Only past that does it end in «…».
 */
@Composable
private fun CardTitle(title: String, modifier: Modifier, suffix: String = "") = BoxWithConstraints(modifier) {
    val measurer = rememberTextMeasurer()
    val width = constraints.maxWidth
    fun style(size: Float) = paperInk.copy(fontFamily = roomHand, color = titleInk, fontSize = size.sp,
        lineHeight = (size * 1.15f).sp, fontWeight = FontWeight.Bold)
    val (size, lines) = remember(title, suffix, width) {
        fun fits(size: Float, lines: Int) = !measurer.measure(title + suffix, style(size), maxLines = lines,
            constraints = Constraints(maxWidth = width)).hasVisualOverflow
        cardTitleSizes.firstOrNull { (s, l) -> fits(s, l) } ?: cardTitleSizes.last()
    }
    // «+N» — сколько дополнений в коробке этой игры (PWA .kplus).
    Text(buildAnnotatedString {
        append(title)
        if (suffix.isNotEmpty()) withStyle(SpanStyle(fontFamily = roomKurale, fontSize = (size * .75f).sp, color = Color(0xFF8A3416),
            fontWeight = FontWeight.Normal)) { append(suffix) }
    }, maxLines = lines, overflow = TextOverflow.Ellipsis, style = style(size))
}

private val cardTitleSizes = listOf(18.5f, 17.5f, 16.5f, 16f).map { it to 1 } + listOf(16f, 15f, 14f, 13f, 12f).map { it to 2 }

@Composable
private fun SeriesLine(series: CatalogItem.Series, open: Boolean, modifier: Modifier) {
    val n = series.entries.size
    Row(modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CardTitle(series.title, Modifier.weight(1f))
        Column(Modifier.widthIn(min = 84.dp), horizontalAlignment = Alignment.End) {
            Text("$n ${plural(n, "игра", "игры", "игр")}", maxLines = 1, style = paperInk.copy(fontFamily = roomSerif, color = metaInk, fontSize = 14.5.sp, lineHeight = 21.sp))
            Text(if (open) "свернуть" else "открыть", maxLines = 1, style = paperInk.copy(fontFamily = roomSerif, color = Color(0xFF8A3416), fontSize = 13.sp, lineHeight = 21.sp))
        }
    }
}

@Composable
private fun MetaValue(value: String, unit: String) {
    Text(buildAnnotatedString {
        if (value.isBlank()) append("—") else {
            append(value)
            withStyle(SpanStyle(fontSize = 12.5.sp)) { append(unit) }
        }
    }, maxLines = 1, softWrap = false, style = paperInk.copy(fontFamily = roomSerif, color = metaInk, fontSize = 14.5.sp, lineHeight = 21.sp))
}

@Composable
private fun EmptyDrawer(hasGames: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = maxWidth
        Column {
            Box(Modifier.fillMaxWidth().height(w * .6f)) {
                ReliefArt(Relief.DIVIDER, Modifier.fillMaxSize())
                Box(Modifier.offset(x = w * .216f, y = w * .525f * .054f).size(w * .162f, w * .525f * .096f), contentAlignment = Alignment.Center) {
                    Text("А", Modifier.wrapContentHeight(unbounded = true), style = paperInk.copy(fontFamily = roomKurale, color = tabInk, fontSize = 14.sp, lineHeight = 14.sp))
                }
                Text(if (hasGames) "Под фильтры ничего не подходит" else "Пока пусто",
                    Modifier.padding(start = 16.dp, top = w * .083f + 14.dp),
                    style = paperInk.copy(fontFamily = roomHand, color = titleInk, fontSize = 17.sp))
            }
            Text(if (hasGames) "Сбрось фильтры, и карточки вернутся." else "Добавь игры — карточки встанут сюда по алфавиту.",
                Modifier.fillMaxWidth().padding(top = 10.dp), style = paperInk.copy(fontSize = 15.sp, textAlign = TextAlign.Center))
        }
    }
}

private fun range(a: String, b: String): String = listOf(a, b).filter(String::isNotBlank).distinct().joinToString("–")

internal fun plural(n: Int, one: String, few: String, many: String): String {
    val d = n % 10; val dd = n % 100
    return when { d == 1 && dd != 11 -> one; d in 2..4 && dd !in 12..14 -> few; else -> many }
}

/** Stack [step] of the open drawer drops onto the one before it, a beat after it, with a small spring. -1 = no entrance. */
@Composable
private fun Modifier.settleIn(step: Int): Modifier {
    val k = remember { Animatable(if (step < 0) 1f else 0f) }
    if (step >= 0) LaunchedEffect(Unit) { delay(60L + step * 55L); k.animateTo(1f, spring(.7f, 380f)) }
    return graphicsLayer {
        val v = k.value
        translationY = (1f - v) * -26f * density
        alpha = v.coerceIn(0f, 1f)
    }
}

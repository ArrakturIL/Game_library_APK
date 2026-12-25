package app.nastolki.prototype.feature.shelves

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.catalog.CatalogEntry
import app.nastolki.prototype.data.catalog.CatalogItem
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GroupAction
import app.nastolki.prototype.data.catalog.GroupSuggestion
import app.nastolki.prototype.data.catalog.catalogItems
import app.nastolki.prototype.data.catalog.commonTitle
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.roomKurale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
 * Картотека: the pulled-out drawer with its cards (owner, 25.12). The cards stand one behind another, only their top edge
 * shows (title and the players / minutes column); the first of a letter carries the brass tab. A series is one card under
 * its own letter and opens in place; add-ons sit in their game.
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
    BoxWithConstraints(modifier) {
        val shape = rememberDrawerShape(maxWidth, maxHeight)
        Box(Modifier.fillMaxSize().drawerBox(shape))
        Column(Modifier.offset(x = shape.cardsLeft).width(shape.cards).height(shape.lip + BEHIND).padding(top = shape.u * 21f)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = shape.wallShift)) {
                Subtitle(shownCount, total, shown != null, mode, grouping.mine.size > 1, onResetFilters) { mode = GroupMode.Pick(emptyList()) }
                mode?.let { m -> DrawerNote {
                    GroupBar(m, m.sel.any { id -> byId[id]?.series != null || byId[id]?.expansionOf != null || games.any { it.expansionOf == id } },
                        onMode = { next -> if (next is GroupMode.Name && m is GroupMode.Pick) nameFor(next.sel) else mode = next },
                        onSeries = { grouping.onGroup(GroupAction.MakeSeries(m.sel, it)); mode = null },
                        onUngroup = { grouping.onGroup(GroupAction.Ungroup(m.sel)); mode = null })
                } }
                val hint = grouping.suggestion
                if (mode == null && hint != null) DrawerNote { GroupHint(hint, onAccept = {
                    when (hint) {
                        is GroupSuggestion.Dlc -> grouping.onGroup(GroupAction.MakeDlc(hint.dlc.map { it.id } + hint.base.id, hint.base.id))
                        is GroupSuggestion.Series -> nameFor(hint.games.map { it.id }, hint.name)
                    }
                }, onDismiss = { grouping.onDismiss(hint) }) }
            }
            val lip = with(LocalDensity.current) { shape.lip.toPx() }
            val behind = with(LocalDensity.current) { BEHIND.toPx() }
            LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(sway).depth(shape.wallShift),
                contentPadding = PaddingValues(top = 28.dp, bottom = BEHIND + 10.dp)) {
                if (sections.isEmpty()) item("empty") { EmptyDrawer(total > 0, shape.cards) }
                itemsIndexed(sections, key = { _, it -> "section:${it.first}" }) { index, (letter, rows) ->
                    val step = index - openedAt
                    // Decided once: a recomposition halfway must not stop the cards in the air.
                    val enter = remember { step in 0..5 && seen.add(letter) }
                    CardStack(index, letter, rows, last = index == sections.lastIndex, shape.cards, mode, grouping.mine, sway,
                        { section, top -> state.wayOf(section, top, lip, behind) }, ::tap, Modifier.settleIn(if (enter) step else -1))
                }
            }
        }
        if (sections.size > 6) LetterWall(sections.map { it.first }, shape) { scope.launch { state.animateScrollToItem(it) } }
        DrawerFront(shape, "Картотека")
    }
}

/** The cards run on this far behind the front, so a tab comes up over it whole. */
private val BEHIND = 44.dp

/** Where on the way from the back of the drawer (0) to its front (1) the edge [top] px down the stack [section] stands. */
private fun LazyListState.wayOf(section: Int, top: Float, lip: Float, behind: Float): Float {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == section } ?: return 1f
    val head = lip - (info.viewportSize.height - behind)
    return ((head + item.offset - info.viewportStartOffset + top) / lip).coerceIn(0f, 1f)
}

/** Light does not reach the back of the drawer: the cards darken towards it and are gone where the back wall begins, [inset] from the sides. */
private fun Modifier.depth(inset: Dp): Modifier = drawWithContent {
    drawContent()
    val side = Offset(inset.toPx(), 0f)
    val end = 13.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(Color(0x47180800), Color(0x00180800)), 0f, size.height * .6f), side * .8f,
        Size(size.width - side.x * 1.6f, size.height * .6f))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0A0301), Color(0x000A0301)), 0f, end), side, Size(size.width - side.x * 2f, end))
}

/** The alphabet on the side wall, leaning in with it. */
@Composable
private fun LetterWall(letters: List<String>, shape: DrawerShape, onLetter: (Int) -> Unit) {
    val top = shape.u * 48f
    val room = shape.lip - top - 8.dp
    val line = minOf(21.4f, room.value / (letters.size + .3f))
    Column(Modifier.offset(x = shape.wallLeft, y = top).width(shape.wall).height(room),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        letters.forEachIndexed { index, letter ->
            val latin = letter == LATIN_SECTION
            Box(Modifier.graphicsLayer {
                val y = top + (room - line.dp * letters.size) / 2 + line.dp * index
                translationX = -shape.wallShift.toPx() * (1f - (y / shape.lip).coerceIn(0f, 1f))
            }.width(shape.wall).height(line.dp).paperPress(label = "К букве $letter") { onLetter(index) }, Alignment.Center) {
                Text(letter, Modifier.wrapContentHeight(unbounded = true), maxLines = 1, softWrap = false, style = drawerGold.copy(fontFamily = roomKurale,
                    fontWeight = FontWeight.Normal, color = Color(0xFFF0C566), fontSize = (if (latin) 11f else minOf(16f, line * .8f)).sp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Subtitle(shown: Int, total: Int, filtered: Boolean, mode: GroupMode?, canGroup: Boolean, onReset: () -> Unit, onGroup: () -> Unit) {
    val style = drawerGold.copy(textAlign = TextAlign.Center)
    val link = style.copy(color = Color(0xFFFFDF9A), textDecoration = TextDecoration.Underline)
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
                if (canGroup) Text(" · ", style = style)
                if (canGroup) Text("сгруппировать", Modifier.paperPress(label = "Сгруппировать игры", onClick = onGroup), style = link)
            }
        }
    }
}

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
        compositingStrategy = CompositingStrategy.ModulateAlpha
        translationY = (1f - v) * -26f * density
        alpha = v.coerceIn(0f, 1f)
    }
}

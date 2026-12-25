package app.nastolki.prototype.feature.shelves

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.catalog.CatalogItem
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.ui.Sfx
import app.nastolki.prototype.ui.liftOnPress
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomKurale
import app.nastolki.prototype.ui.roomSerif
import app.nastolki.prototype.ui.roomTap

/** Visible top edge of every card in a stack (PWA --st). */
internal val STRIP = 54.dp
/** What the tab of the next letter takes above its card. */
private val TAB_ROOM = 23.dp
/** The next card's rounded corners show a little of this one below its strip. */
private val CORNER = 26.dp
/** How far up a card's soft shadow reaches on the one behind it. */
private val SHADE = 11.dp
/** A card is 600 × 315. */
internal const val CARD_HIGH = .525f
private val TAB_PLACES = listOf(.09f, .33f, .57f)
private val titleInk = Color(0xFF26140A)
private val metaInk = Color(0xFF6E4220)
private val tabInk = Color(0xFF4A2606)
/** Words on the wood of the drawer. */
internal val drawerGold = paperInk.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8B64C),
    shadow = Shadow(Color(0xFF000000), Offset(0f, 2f), 4f))

/** One card in a stack: a game (sub = inside a series or under its base game) or a series header. */
internal sealed interface IndexRow { val key: String }
internal data class GameRow(val game: GameDocument, val sub: Boolean, val dlc: Int) : IndexRow { override val key get() = game.id }
internal data class SeriesRow(val item: CatalogItem.Series, val open: Boolean) : IndexRow { override val key get() = "s:${item.key}" }

private val IndexRow.indented get() = this is GameRow && sub

/**
 * One letter: its cards stand close behind each other, the first carries the brass tab. The place under the last strip
 * belongs to the tab of the next letter; the last card goes on behind it, down into the drawer.
 */
@Composable
internal fun CardStack(section: Int, letter: String, rows: List<IndexRow>, last: Boolean, w: Dp, mode: GroupMode?, mine: Set<String>,
    sway: CardSway, way: (Int, Float) -> Float, onTap: (IndexRow) -> Unit, modifier: Modifier = Modifier) {
    val height = STRIP * (rows.size - 1) + if (last) w * CARD_HIGH else STRIP + TAB_ROOM
    Box(modifier.width(w).height(height)) {
        rows.forEachIndexed { i, row ->
            val next = rows.getOrNull(i + 1)
            IndexCard(row, w, STRIP * i, mode, mine, shown = when {
                next != null -> if (!next.indented || row.indented) STRIP + CORNER else Dp.Infinity
                last -> Dp.Infinity
                else -> STRIP + TAB_ROOM + CORNER
            }, sway, { px -> way(section, px) }, onTap) { if (i == 0) IndexTab(letter, section, w) }
        }
    }
}

/** The brass tab stands a third further to the right with every letter, as in a real card index. */
@Composable
private fun IndexTab(letter: String, section: Int, w: Dp) {
    val at = TAB_PLACES[section % TAB_PLACES.size]
    val width = w * .205f
    val high = width * (174f / 448f)
    Box(Modifier.offset(x = w * at, y = 3.dp - high).size(width, high), Alignment.Center) {
        ReliefArt(Relief.TAB, Modifier.fillMaxSize())
        Text(letter, Modifier.wrapContentHeight(unbounded = true), maxLines = 1, style = paperInk.copy(fontFamily = roomKurale, color = tabInk,
            fontSize = if (letter == LATIN_SECTION) 13.sp else 15.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, shadow = Shadow(Color(0xA6FFECAA), Offset(0f, 1.5f), 0f)))
    }
}

/** [way]: how far from the back of the drawer (0) to its front (1) the card with this top edge stands; the paper is as wide as it looks there. */
@Composable
private fun IndexCard(row: IndexRow, w: Dp, top: Dp, mode: GroupMode?, mine: Set<String>, shown: Dp, sway: CardSway,
    way: (Float) -> Float, onTap: (IndexRow) -> Unit, tab: @Composable () -> Unit) {
    val tap = roomTap(Sfx.CARD, .34f)
    val press = remember(row.key) { MutableInteractionSource() }
    val indent = if (row.indented) 14.dp else 0.dp
    val wide = w - indent
    val dim = mode != null && row is GameRow && row.game.id !in mine
    val topPx = with(LocalDensity.current) { top.toPx() }
    val latest by rememberUpdatedState(way)
    val shrink = remember(topPx) { { DrawerShape.shrink(latest(topPx)) } }
    // The stack is lower than the card: the card keeps its height and is cut, not squeezed.
    Box(Modifier.offset(x = indent, y = top).width(wide).wrapContentHeight(Alignment.Top, unbounded = true).height(w * CARD_HIGH).tipped(sway)
        .graphicsLayer { alpha = if (dim) .55f else 1f; compositingStrategy = CompositingStrategy.ModulateAlpha }
        .liftOnPress(press, 3.dp, .015f)
        .clickable(press, null, role = Role.Button, onClickLabel = if (row is SeriesRow) "Открыть серию" else "Открыть игру") { tap(); onTap(row) }) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = shrink() }) {
            // Soft shadow of this card on the one behind it.
            Box(Modifier.offset(y = -SHADE).fillMaxWidth().padding(horizontal = wide * .02f).height(SHADE + 4.dp)
                .background(Brush.verticalGradient(0f to Color.Transparent, .5f to Color(0x2E2A1002), 1f to Color(0x992A1002))))
            tab()
            ReliefArt(Relief.CARD, Modifier.fillMaxSize(), shown, dyes[Math.floorMod(row.key.hashCode(), dyes.size)])
        }
        val line = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)
        val aside: GraphicsLayerScope.(Float) -> Unit = { side -> translationX = side * wide.toPx() * (1f - shrink()) / 2f }
        when (row) {
            is GameRow -> CardLine(row.game, row.dlc, if (mode != null && row.game.id in mine) row.game.id in mode.sel else null, aside, line)
            is SeriesRow -> SeriesLine(row.item, row.open, aside, line)
        }
    }
}

/** Cards bought in different years: the same paper, whiter or yellower (saturation, brightness). A pale one keeps a warm tint, else it looks green in the shade. */
private val dyes = listOf(.92f to 1.03f, .78f to 1.07f, 1f to .99f, .86f to 1.05f, .72f to 1.08f).map { (rich, light) ->
    ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(rich); postConcat(ColorMatrix().apply { setScale(light * (1.14f - .14f * rich), light * (.9f + .1f * rich), light * (.85f + .15f * rich), 1f) }) })
}

/** [checked] — null outside the grouping mode (no check circle). */
@Composable
private fun CardLine(game: GameDocument, dlc: Int, checked: Boolean?, aside: GraphicsLayerScope.(Float) -> Unit, modifier: Modifier) {
    val f = game.fields()
    Row(modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (checked != null) Box(Modifier.graphicsLayer { aside(1f) }.size(16.dp).border(1.5.dp, Color(0xFF7A4A22), CircleShape)
            .background(if (checked) Color(0x59E8B64C) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
            if (checked) Text("✓", style = paperInk.copy(fontSize = 12.sp, lineHeight = 12.sp, color = Color(0xFF8A1F10)))
        }
        CardTitle(game.title, Modifier.weight(1f).padding(end = 14.dp).graphicsLayer { aside(1f) }, if (checked == null && dlc > 0) " +$dlc" else "")
        Column(Modifier.graphicsLayer { aside(-1f) }, horizontalAlignment = Alignment.End) {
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
    val high = constraints.maxHeight
    fun style(size: Float) = paperInk.copy(fontFamily = roomHand, color = titleInk, fontSize = size.sp,
        lineHeight = (size * 1.15f).sp, fontWeight = FontWeight.Bold)
    val (size, lines) = remember(title, suffix, width, high) {
        fun fits(size: Float, lines: Int) = !measurer.measure(title + suffix, style(size), maxLines = lines,
            constraints = Constraints(maxWidth = width, maxHeight = high)).hasVisualOverflow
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
private fun SeriesLine(series: CatalogItem.Series, open: Boolean, aside: GraphicsLayerScope.(Float) -> Unit, modifier: Modifier) {
    val n = series.entries.size
    Row(modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CardTitle(series.title, Modifier.weight(1f).padding(end = 14.dp).graphicsLayer { aside(1f) })
        Column(Modifier.graphicsLayer { aside(-1f) }, horizontalAlignment = Alignment.End) {
            Text("$n ${plural(n, "игра", "игры", "игр")}", maxLines = 1, style = paperInk.copy(fontFamily = roomSerif, color = metaInk, fontSize = 14.5.sp, lineHeight = 21.sp))
            Text(if (open) "свернуть" else "открыть", maxLines = 1, style = paperInk.copy(fontFamily = roomSerif, color = Color(0xFF8A3416), fontSize = 13.sp, lineHeight = 21.sp))
        }
    }
}

@Composable
private fun MetaValue(value: String, unit: String) {
    Text(buildAnnotatedString {
        // Nothing known: the line stays empty, as on a card nobody has filled in.
        if (value.isNotBlank()) {
            append(value)
            withStyle(SpanStyle(fontSize = 12.5.sp)) { append(unit) }
        }
    }, maxLines = 1, softWrap = false, style = paperInk.copy(fontFamily = roomSerif, color = metaInk, fontSize = 14.5.sp, lineHeight = 21.sp))
}

@Composable
internal fun EmptyDrawer(hasGames: Boolean, w: Dp) {
    Column(Modifier.width(w)) {
        // The only card stands at the back, where the drawer is narrower.
        Box(Modifier.fillMaxWidth().height(w * CARD_HIGH).graphicsLayer { scaleX = DrawerShape.shrink(.1f) }) {
            IndexTab("А", 0, w)
            ReliefArt(Relief.CARD, Modifier.fillMaxSize())
            Text(if (hasGames) "Под фильтры ничего не подходит" else "Пока пусто", Modifier.padding(start = 16.dp, top = 14.dp),
                style = paperInk.copy(fontFamily = roomHand, color = titleInk, fontSize = 17.sp))
        }
        Text(if (hasGames) "Сбрось фильтры, и карточки вернутся." else "Добавь игры — карточки встанут сюда по алфавиту.",
            Modifier.fillMaxWidth().padding(top = 12.dp, start = 12.dp, end = 12.dp), style = drawerGold.copy(textAlign = TextAlign.Center))
    }
}

private fun range(a: String, b: String): String = listOf(a, b).filter(String::isNotBlank).distinct().joinToString("–")

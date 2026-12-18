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
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomKurale
import app.nastolki.prototype.ui.roomSerif
import kotlinx.coroutines.launch

/** Visible top edge of every card in a stack (PWA --st). */
private val STRIP = 46.dp
private val titleInk = Color(0xFF26140A)
private val metaInk = Color(0xFF6E4220)
private val tabInk = Color(0xFF4A2606)

/**
 * Картотека as in the PWA: a drawer of cards. Each letter is its own stack; the first card of a stack is the
 * divider with the brass tab and the letter, the rest overlap so only their top edge (title and the players /
 * minutes column) shows. The last stack lies open at the bottom.
 */
@Composable
internal fun CatalogIndex(
    games: List<GameDocument>, total: Int, filtered: Boolean, state: LazyListState,
    onOpen: (GameDocument) -> Unit, onResetFilters: () -> Unit, modifier: Modifier = Modifier,
) {
    val sections = remember(games) { catalogSections(games) }
    val scope = rememberCoroutineScope()
    // Only the stacks in sight when the drawer opens settle in; scrolling later must not replay it.
    val openedAt = remember { state.firstVisibleItemIndex }
    val seen = remember { mutableSetOf<String>() }
    Column(modifier) {
        Subtitle(games.size, total, filtered, onResetFilters)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(top = 2.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (sections.isEmpty()) item("empty") { EmptyDrawer(total > 0) }
                itemsIndexed(sections, key = { _, it -> "section:${it.first}" }) { index, (letter, group) ->
                    val step = index - openedAt
                    val enter = step in 0..5 && seen.add(letter)
                    CardStack(letter, group, last = letter == sections.last().first, onOpen,
                        Modifier.settleIn(if (enter) step else -1))
                }
            }
            if (sections.size > 6) Column(Modifier.width(22.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally) {
                sections.forEachIndexed { index, (letter, _) ->
                    val latin = letter == LATIN_SECTION
                    Text(letter, Modifier.paperPress(label = "К букве $letter") {
                        scope.launch { state.animateScrollToItem(index) }
                    }.padding(top = if (latin) 5.dp else 0.dp),
                        style = paperInk.copy(fontFamily = roomKurale, color = Color(0xFF8A3416),
                            fontSize = if (latin) 8.5.sp else 12.5.sp, lineHeight = if (latin) 12.sp else 17.sp))
                }
            }
        }
    }
}

@Composable
private fun Subtitle(shown: Int, total: Int, filtered: Boolean, onReset: () -> Unit) {
    val style = paperInk.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7A4A22), textAlign = TextAlign.Center)
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.Center) {
        if (filtered) {
            Text("Подходит $shown из $total · ", style = style)
            Text("показать все", Modifier.paperPress(onClick = onReset),
                style = style.copy(color = Color(0xFF8A3416)))
        } else Text("$total ${plural(total, "игра", "игры", "игр")} по алфавиту", style = style)
    }
}

@Composable
private fun CardStack(letter: String, group: List<GameDocument>, last: Boolean, onOpen: (GameDocument) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val w = maxWidth
        val lead = w * .083f
        val tops = group.indices.map { i -> if (i == 0) 0.dp else lead + STRIP * i }
        val height = if (last) tops.last() + if (group.size == 1) w * .6f else w * .525f
        else tops.last() + STRIP + if (group.size == 1) lead else 0.dp
        Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))) {
            group.forEachIndexed { i, game -> IndexCard(game, if (i == 0) letter else null, w, tops[i], onOpen) }
            if (!last) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = w * .035f).height(5.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x47461C0A)))))
        }
    }
}

@Composable
private fun IndexCard(game: GameDocument, tab: String?, w: Dp, top: Dp, onOpen: (GameDocument) -> Unit) {
    val tap = roomTap(Sfx.CARD, .34f)
    val press = remember(game.id) { MutableInteractionSource() }
    val h = if (tab != null) w * .6f else w * .525f
    // Soft shadow of this card on the one above it (PWA drop-shadow 0 -2px 3px).
    if (top > 0.dp) Box(Modifier.offset(y = top - 4.dp).fillMaxWidth().padding(horizontal = w * .035f).height(4.dp)
        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x4D281405)))))
    Box(Modifier.offset(y = top).fillMaxWidth().height(h).liftOnPress(press, 3.dp, .015f).clickable(press, null, role = Role.Button, onClickLabel = "Открыть игру") { tap(); onOpen(game) }) {
        RoomArt(if (tab != null) R.drawable.room_kc_div else R.drawable.room_kc_card, Modifier.fillMaxSize(), ContentScale.FillBounds)
        // PWA positions the tab in % of the card box (600:315), not of the taller divider picture.
        if (tab != null) Box(Modifier.offset(x = w * .216f, y = w * .525f * .054f).size(w * .162f, w * .525f * .096f), contentAlignment = Alignment.Center) {
            val latin = tab == LATIN_SECTION
            Text(tab, maxLines = 1, style = paperInk.copy(fontFamily = roomKurale, color = tabInk, fontSize = if (latin) 9.5.sp else 13.sp,
                textAlign = TextAlign.Center, shadow = Shadow(Color(0xA6FFECAA), androidx.compose.ui.geometry.Offset(0f, 1.5f), 0f)))
        }
        CardLine(game, Modifier.padding(start = 16.dp, end = 16.dp, top = (if (tab != null) w * .083f else 0.dp) + 6.dp))
    }
}

@Composable
private fun CardLine(game: GameDocument, modifier: Modifier) {
    val f = game.fields()
    Row(modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CardTitle(game.title, Modifier.weight(1f))
        Column(Modifier.width(68.dp), horizontalAlignment = Alignment.End) {
            MetaValue(range(f.minPlayers, f.maxPlayers), " игр.")
            MetaValue(range(f.minMinutes, f.maxMinutes), " мин")
        }
    }
}

/**
 * The title on a card, whole (owner, 18.12: «Архитекторы Западного коро…» was cut): one line, shrinking from 16sp
 * to 12.5; if it is still too long, two lines from 13sp down to 10.5. Only past that does it end in «…».
 */
@Composable
private fun CardTitle(title: String, modifier: Modifier) = BoxWithConstraints(modifier) {
    val measurer = rememberTextMeasurer()
    val width = constraints.maxWidth
    fun style(size: Float) = paperInk.copy(fontFamily = roomHand, color = titleInk, fontSize = size.sp,
        lineHeight = (size * 1.15f).sp, fontWeight = FontWeight.Bold)
    val (size, lines) = remember(title, width) {
        fun fits(size: Float, lines: Int) = !measurer.measure(title, style(size), maxLines = lines,
            constraints = Constraints(maxWidth = width)).hasVisualOverflow
        cardTitleSizes.firstOrNull { (s, l) -> fits(s, l) } ?: cardTitleSizes.last()
    }
    Text(title, maxLines = lines, overflow = TextOverflow.Ellipsis, style = style(size))
}

private val cardTitleSizes = listOf(16f, 15f, 14f, 13f, 12.5f).map { it to 1 } + listOf(13f, 12f, 11f, 10.5f).map { it to 2 }

@Composable
private fun MetaValue(value: String, unit: String) {
    Text(buildAnnotatedString {
        if (value.isBlank()) append("—") else {
            append(value)
            withStyle(SpanStyle(fontSize = 10.sp, color = metaInk.copy(alpha = .85f))) { append(unit) }
        }
    }, maxLines = 1, style = paperInk.copy(fontFamily = roomSerif, color = metaInk, fontSize = 12.sp, lineHeight = 18.sp))
}

@Composable
private fun EmptyDrawer(hasGames: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = maxWidth
        Column {
            Box(Modifier.fillMaxWidth().height(w * .6f)) {
                RoomArt(R.drawable.room_kc_div, Modifier.fillMaxSize(), ContentScale.FillBounds)
                Box(Modifier.offset(x = w * .216f, y = w * .525f * .054f).size(w * .162f, w * .525f * .096f), contentAlignment = Alignment.Center) {
                    Text("А", style = paperInk.copy(fontFamily = roomKurale, color = tabInk, fontSize = 13.sp))
                }
                Text(if (hasGames) "Под фильтры ничего не подходит" else "Пока пусто",
                    Modifier.padding(start = 16.dp, top = w * .083f + 14.dp),
                    style = paperInk.copy(fontFamily = roomHand, color = titleInk, fontSize = 15.sp))
            }
            Text(if (hasGames) "Сбрось фильтры, и карточки вернутся." else "Добавь игры — карточки встанут сюда по алфавиту.",
                Modifier.fillMaxWidth().padding(top = 10.dp), style = paperInk.copy(fontSize = 12.5.sp, textAlign = TextAlign.Center))
        }
    }
}

private fun range(a: String, b: String): String = listOf(a, b).filter(String::isNotBlank).distinct().joinToString("–")

private fun plural(n: Int, one: String, few: String, many: String): String {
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

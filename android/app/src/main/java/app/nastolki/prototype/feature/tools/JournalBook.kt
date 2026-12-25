package app.nastolki.prototype.feature.tools

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.Feel
import app.nastolki.prototype.ui.LocalPassage
import app.nastolki.prototype.ui.Sfx
import app.nastolki.prototype.ui.feel
import app.nastolki.prototype.ui.pageTurn
import app.nastolki.prototype.ui.paperPress
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.rememberRoomSfx
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.sin

/** How long the journal opens out of the case and goes back into it, ms. */
internal const val JOURNAL_IN = 1900
internal const val JOURNAL_OUT = 1150

/*
 * The painted book (tools/ledger_art.py), shares of its width and height: the spine at its left, the paper, the cover
 * that lies on it when it is closed.
 */
private const val PAPER_LEFT = .064f
private const val PAPER_RIGHT = .872f
private const val PAPER_TOP = .041f
private const val PAPER_BOTTOM = .949f
private const val COVER_LEFT = .052f
private const val COVER_WIDE = .934f
private const val COVER_HIGH = .986f
private const val HINGE = .035f
/** Where the page begins right under the bookmarks: they come out from behind this edge. */
private const val PAPER_EDGE = .0375f
/** Room over the book for the bookmarks, dp; how far they stand out of the pages, the chosen one and the others; their width. */
private const val RIBBONS = 40
private const val PULLED = 60
private const val TUCKED = 54
private const val RIBBON_WIDE = 70
private const val RIBBON_LONG = 260f / 260f

private val slow = CubicBezierEasing(.45f, 0f, .2f, 1f)
private fun part(k: Float, from: Float, to: Float) = ((k - from) / (to - from)).coerceIn(0f, 1f)

/** What happens when, as the way of the screen runs from 0 (the book lies in the case) to 1 (open on the table). */
internal class BookOpening(private val fromCase: Boolean, private val at: () -> Float) {
    val done get() = at() >= 1f
    /** The green felt covers the case. */
    val felt get() = if (fromCase) part(at(), .02f, .26f) else 1f
    val flight get() = slow.transform(part(at(), 0f, .36f))
    val cover get() = slow.transform(part(at(), .30f, .80f))
    /** The blank first sheet goes over after the cover. */
    val leaf get() = FastOutSlowInEasing.transform(part(at(), .52f, .97f))
    /** The name plate, the ribbons and the button. */
    val words get() = part(at(), .66f, .94f)
}

/**
 * The journal is a book (owner, 22.12: «пусть открывается как книга»): it comes out of the case, its cover falls open,
 * and its three parts turn as pages. [from]: where the closed book lies in the case, in the pixels of the window.
 */
@Composable
internal fun JournalSpread(title: String, tabs: List<String>, tab: Int, onTab: (Int) -> Unit, from: Rect?, back: () -> Unit,
                           action: @Composable () -> Unit, page: @Composable (Int) -> Unit) {
    val passage = LocalPassage.current
    val opening = remember(passage) { BookOpening(from != null) { passage?.at?.value ?: 1f } }
    BookSounds(opening)
    val scrolls = tabs.map { rememberScrollState() }
    PartyShell(title, back, felt = { opening.felt }, words = { opening.words }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Its spine lies at the edge of the screen: the other page would be past it.
            val h = maxHeight - RIBBONS.dp
            val w = minOf(maxWidth + 17.dp, h * .78f)
            val x = if (w < maxWidth) (maxWidth - w) / 2 else (-12).dp
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset(x, RIBBONS.dp).size(w, h)) {
                Book(opening, from) { Ribbons(tabs, tab, onTab, opening, h); Pages(tab, scrolls, opening, w, h, page) }
            }
        }
        Box(Modifier.graphicsLayer { alpha = opening.words }) { action() }
    }
}

@Composable
private fun BookSounds(opening: BookOpening) {
    val passage = LocalPassage.current ?: return
    val sfx = rememberRoomSfx()
    val view = LocalView.current
    LaunchedEffect(passage.leaving) {
        if (passage.leaving) {
            snapshotFlow { opening.cover < .12f }.first { it }
            sfx.play(Sfx.CLOSE, .5f); view.feel(Feel.CONFIRM)
        } else if (!opening.done) {
            snapshotFlow { opening.cover > .04f }.first { it }
            sfx.play(Sfx.FOLDER, .45f); view.feel(Feel.TICK)
            snapshotFlow { opening.leaf > .15f }.first { it }
            sfx.play(Sfx.PAGE, .35f)
        }
    }
}

/** The book as a thing: it flies between the case and its place, and its cover turns on the spine. */
@Composable
private fun BoxScope.Book(opening: BookOpening, from: Rect?, pages: @Composable BoxScope.() -> Unit) {
    var place by remember { mutableStateOf<Offset?>(null) }
    Box(Modifier.matchParentSize().onPlaced { place = it.positionInRoot() }) {
        Box(Modifier.matchParentSize().graphicsLayer {
            val k = opening.flight
            val here = place
            if (k >= 1f || here == null) { alpha = if (k >= 1f) 1f else 0f; return@graphicsLayer }
            transformOrigin = TransformOrigin(0f, 0f)
            if (from == null) {
                // Not out of the case, but from another tool: it is put down where it opens.
                val s = .93f + .07f * k
                scaleX = s; scaleY = s; alpha = (k * 3f).coerceAtMost(1f)
                translationX = size.width * (1f - s) / 2; translationY = size.height * (1f - s) / 2
            } else {
                fun mix(a: Float, b: Float) = a + (b - a) * k
                scaleX = mix(from.width / size.width, 1f); scaleY = mix(from.height / size.height, 1f)
                translationX = mix(from.left - here.x, 0f); translationY = mix(from.top - here.y, 0f)
            }
        }) {
            ReliefArt(Relief.LEDGER, Modifier.matchParentSize())
            pages()
            val open by remember(opening) { derivedStateOf { opening.cover >= 1f } }
            if (!open) Cover(opening)
        }
    }
}

@Composable
private fun BoxScope.Cover(opening: BookOpening) {
    // The page lies in the shadow of the cover until that stands upright.
    Box(Modifier.matchParentSize().drawWithContent {
        val dark = .7f * (1f - part(opening.cover, .1f, .8f))
        drawRect(Color(0xFF2A1405).copy(alpha = dark), Offset(size.width * PAPER_LEFT, size.height * PAPER_TOP),
            androidx.compose.ui.geometry.Size(size.width * (PAPER_RIGHT - PAPER_LEFT), size.height * (PAPER_BOTTOM - PAPER_TOP)))
    })
    val inside by remember(opening) { derivedStateOf { opening.cover >= .5f } }
    Box(Modifier.matchParentSize().graphicsLayer {
        transformOrigin = TransformOrigin(HINGE, .5f)
        rotationY = -180f * opening.cover
        cameraDistance = 15f * density
    }) {
        BoxWithConstraints(Modifier.matchParentSize()) {
            val shade = Modifier.drawWithContent {
                drawContent()
                drawRect(Color.Black.copy(alpha = .42f * sin(PI.toFloat() * opening.cover)))
            }
            // Turned over it shows the other half of the spread, which is the same painting seen from its back.
            if (inside) PartyArt(R.drawable.room_ledger, Modifier.matchParentSize().clip(boards).then(shade), ContentScale.FillBounds)
            else PartyArt(R.drawable.room_ledger_cover, Modifier.offset(maxWidth * COVER_LEFT).size(maxWidth * COVER_WIDE, maxHeight * COVER_HIGH)
                .clip(RoundedCornerShape(topEnd = 9.dp, bottomEnd = 9.dp)).then(shade), ContentScale.FillBounds)
        }
    }
}

private val paper = GenericShape { size, _ ->
    addRoundRect(androidx.compose.ui.geometry.RoundRect(size.width * PAPER_LEFT, size.height * PAPER_TOP, size.width * PAPER_RIGHT,
        size.height * PAPER_BOTTOM, topRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * .03f),
        bottomRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * .03f)))
}
private val boards = GenericShape { size, _ ->
    addRect(Rect(size.width * PAPER_LEFT, 0f, size.width * .97f, size.height))
}

/** The page of [tab]; a chosen one is turned to, forwards over the spine or back from it. */
@Composable
private fun BoxScope.Pages(tab: Int, scrolls: List<ScrollState>, opening: BookOpening, w: Dp, h: Dp, page: @Composable (Int) -> Unit) {
    var settled by rememberSaveable { mutableIntStateOf(tab) }
    var turning by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val turn = remember { Animatable(0f) }
    LaunchedEffect(tab) {
        if (tab == settled) return@LaunchedEffect
        val ahead = tab > settled
        turn.snapTo(if (ahead) 0f else 1f)
        turning = minOf(tab, settled) to maxOf(tab, settled)
        try { turn.animateTo(if (ahead) 1f else 0f, tween(900, easing = slow)) }
        finally { settled = tab; turning = null }
    }
    val sheets = turning
    Sheet(scrolls[sheets?.second ?: settled], w, h) { page(sheets?.second ?: settled) }
    if (sheets != null) Box(Modifier.matchParentSize().pageTurn(PAPER_LEFT, PAPER_RIGHT) { turn.value }) {
        ReliefArt(Relief.LEDGER, Modifier.matchParentSize().clip(paper))
        Sheet(scrolls[sheets.first], w, h) { page(sheets.first) }
    }
    val leafed by remember(opening) { derivedStateOf { opening.leaf >= 1f } }
    if (!leafed) Box(Modifier.matchParentSize().pageTurn(PAPER_LEFT, PAPER_RIGHT) { opening.leaf }) {
        ReliefArt(Relief.LEDGER, Modifier.matchParentSize().clip(paper))
    }
}

@Composable
private fun Sheet(scroll: ScrollState, w: Dp, h: Dp, content: @Composable () -> Unit) {
    Column(Modifier.padding(start = w * (PAPER_LEFT + .045f), end = w * (1f - PAPER_RIGHT + .04f), top = h * PAPER_TOP + 20.dp,
        bottom = h * (1f - PAPER_BOTTOM) + 8.dp).fillMaxSize().verticalScroll(scroll)) { content() }
}

/** The bookmarks lie between the pages (owner, 22.12): only their ends stand out over the boards, the chosen one farther. */
@Composable
private fun BoxScope.Ribbons(tabs: List<String>, tab: Int, onTab: (Int) -> Unit, opening: BookOpening, h: Dp) {
    val sfx = rememberRoomSfx()
    val view = LocalView.current
    val room = (PULLED + 8).dp
    Row(Modifier.align(Alignment.TopCenter).offset(y = h * PAPER_EDGE - room).height(room).fillMaxWidth().clipToBounds(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
        tabs.forEachIndexed { i, label ->
            val selected = i == tab
            val out by animateDpAsState(if (selected) PULLED.dp else TUCKED.dp, tween(500, easing = slow), label = "bookmark")
            Box(Modifier.width(RIBBON_WIDE.dp).height(PULLED.dp).graphicsLayer {
                translationY = size.height - out.toPx() * opening.words
            }.paperPress(role = Role.Tab) {
                if (tab != i) { sfx.play(Sfx.PAGE, .32f, .95f + i * .05f); view.feel(Feel.TICK) }
                onTab(i)
            }) {
                Ribbon(selected, { out })
                PartyText(label, 16, Modifier.align(Alignment.TopCenter).padding(top = 20.dp),
                    Color(0xFFFFE9BE).copy(alpha = if (selected) 1f else .82f), shadow = Shadow(Color(0xCC2A0503), Offset(0f, 1.5f), 2f))
            }
        }
    }
}

@Composable
private fun BoxScope.Ribbon(bright: Boolean, out: () -> Dp) {
    val dark by animateFloatAsState(if (bright) 0f else .34f, tween(500), label = "ribbon")
    // The layer is a little larger than the ribbon, its shadow falls past the edges.
    Box(Modifier.matchParentSize().wrapContentSize(Alignment.TopCenter, unbounded = true).size((RIBBON_WIDE + 12).dp, (RIBBON_WIDE * RIBBON_LONG).dp + 6.dp)
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(Color(0xFF1A0302).copy(alpha = dark), blendMode = BlendMode.SrcAtop)
            // The page over it keeps the light off the place where it goes in.
            val edge = out().toPx() + 6.dp.toPx()
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB0120201)), edge - 9.dp.toPx(), edge), blendMode = BlendMode.SrcAtop)
        }) {
        ReliefArt(Relief.RIBBON, Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp).fillMaxSize())
    }
}

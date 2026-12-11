package app.nastolki.prototype.feature.shelves

import app.nastolki.prototype.data.catalog.GameDocument
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomHandTitle
import app.nastolki.prototype.ui.roomSerif
import kotlinx.coroutines.launch

private val spineColors = listOf(
    0xFF9B1D20 to 0xFFF7E6C4, 0xFF173A5E to 0xFFF2D27A, 0xFFEDE4CF to 0xFF2B2118,
    0xFF1F5A40 to 0xFFF3E6C4, 0xFFE0922A to 0xFF2A1608, 0xFF26262B to 0xFFEBC765,
    0xFF5E2D73 to 0xFFF6E7C8, 0xFFB8461C to 0xFFFFF1D6, 0xFF0F5F68 to 0xFFF8E7B8,
    0xFFF0C232 to 0xFF3A1D0A, 0xFF6E1A33 to 0xFFF3D9A4, 0xFFC8D2D9 to 0xFF1B2833,
)
internal fun boxInk(id: String) = spineColors[(spineHash(id) % spineColors.size).toInt()].let { (face, ink) -> Color(face) to Color(ink) }

@Composable
internal fun CatalogShelves(games: List<GameDocument>, state: LazyListState, onOpen: (GameDocument) -> Unit, modifier: Modifier = Modifier) {
    val rows = remember(games) { shelfRows(games.map { it.id }) }
    val map = remember(games) { games.associateBy { it.id } }
    LaunchedEffect(rows) { if (state.firstVisibleItemIndex >= rows.size) state.scrollToItem(0) }
    BoxWithConstraints(modifier) {
        val rowHeight = maxHeight / 4
        LazyColumn(
            modifier = Modifier.fillMaxSize(), state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
        ) {
            items(rows.size) { index ->
                val row = rows[index]
                Box(Modifier.fillMaxWidth().height(rowHeight)) {
                    Image(
                        painterResource(R.drawable.catalog_shelf), null, Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds,
                    )
                    Row(
                        Modifier.matchParentSize().padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        repeat(2) { number ->
                            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                                val unit = maxWidth / 99
                                val boxHeight = minOf(maxHeight * .86f, unit * 64)
                                Row(Modifier.align(Alignment.BottomStart), horizontalArrangement = Arrangement.spacedBy(unit)) {
                                    row.getOrNull(number).orEmpty().forEach { id ->
                                        map[id]?.let { game ->
                                            Spine(
                                                game, Modifier.width(unit * spineWidth(id)).height(boxHeight)
                                                    .semantics { contentDescription = game.title }
                                                    .clickable(role = Role.Button, onClickLabel = "Открыть игру") { onOpen(game) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Spine(game: GameDocument, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val (face, ink) = boxInk(game.id)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val depth = w * .11f
        val bevel = h * .075f
        drawPath(
            Path().apply { moveTo(0f, bevel); lineTo(depth, 0f); lineTo(w, 0f); lineTo(w - depth, bevel); close() },
            Color.LerpForPanel(face, Color.White, .2f),
        )
        drawRect(
            Brush.horizontalGradient(listOf(face, face, Color.LerpForPanel(face, Color.Black, .25f))),
            Offset(0f, bevel), Size(w - depth, h - bevel),
        )
        drawRect(Color.LerpForPanel(face, Color.Black, .4f), Offset(w - depth, bevel), Size(depth, h - bevel))
        drawLine(Color.Black.copy(alpha = .43f), Offset(0f, h * .74f), Offset(w, h * .74f), 1.dp.toPx())
        if (h >= 12.dp.toPx() && w >= 12.dp.toPx()) {
            val text = measurer.measure(
                AnnotatedString(game.title),
                TextStyle(
                    color = ink, fontFamily = roomSerif, fontWeight = FontWeight.Bold,
                    fontSize = if (h < 57.dp.toPx()) 9.sp else 11.sp,
                ),
                overflow = TextOverflow.Ellipsis, maxLines = 1,
                constraints = Constraints(maxWidth = (h * .82f).toInt().coerceAtLeast(1)),
            )
            val middle = Offset((w - depth) / 2f, h * .52f)
            rotate(-90f, middle) {
                drawText(text, topLeft = Offset(middle.x - text.size.width / 2f, middle.y - text.size.height / 2f))
            }
        }
    }
}

private fun Color.Companion.LerpForPanel(from: Color, to: Color, fraction: Float) =
    androidx.compose.ui.graphics.lerp(from, to, fraction)

@Composable
internal fun CatalogIndex(games: List<GameDocument>, state: LazyListState, onOpen: (GameDocument) -> Unit, modifier: Modifier = Modifier) {
    val sections = remember(games) { catalogSections(games) }
    val indices = remember(sections) {
        var index = 0
        sections.associate { (letter, group) -> (letter to index).also { index += group.size + 1 } }
    }
    val scope = rememberCoroutineScope()
    Row(modifier) {
        LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for ((letter, group) in sections) {
                item("section:$letter") {
                    Box(Modifier.fillMaxWidth().height(50.dp), contentAlignment = Alignment.CenterStart) {
                        RoomArt(R.drawable.room_kc_div, Modifier.matchParentSize(), ContentScale.FillBounds)
                        Text(letter, Modifier.padding(start = 26.dp), style = paperInk.copy(fontFamily = roomHandTitle, fontSize = 20.sp))
                    }
                }
                items(group, key = { "game:${it.id}" }) { game ->
                    val f = game.fields()
                    val players = listOf(f.minPlayers, f.maxPlayers).filter(String::isNotBlank).distinct().joinToString("–")
                    val mins = listOf(f.minMinutes, f.maxMinutes).filter(String::isNotBlank).distinct().joinToString("–")
                    val info = listOfNotNull(players.takeIf(String::isNotEmpty)?.let { "$it игроков" },
                        mins.takeIf(String::isNotEmpty)?.let { "$it мин" }).joinToString(" · ")
                    Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable(role = Role.Button, onClickLabel = "Открыть игру") {
                        onOpen(game)
                    }) {
                        RoomArt(R.drawable.room_kc_card, Modifier.matchParentSize(), ContentScale.FillBounds)
                        Column(Modifier.padding(start = 17.dp, top = 9.dp, bottom = 8.dp, end = 12.dp)) {
                            Text(game.title, style = paperInk.copy(fontFamily = roomHand, fontSize = 15.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (info.isNotBlank()) Text(info, style = paperInk.copy(fontSize = 11.sp), maxLines = 1)
                        }
                    }
                }
            }
        }
        LazyColumn(Modifier.width(27.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)) {
            items(sections.map { it.first }) { letter ->
                Box(Modifier.fillMaxWidth().heightIn(min = 26.dp).clickable(role = Role.Button) {
                    indices[letter]?.let { section -> scope.launch { state.scrollToItem(section) } }
                }, contentAlignment = Alignment.Center) {
                    Text(letter, style = paperInk.copy(fontFamily = roomHand, fontSize = 12.sp), maxLines = 1)
                }
            }
        }
    }
}

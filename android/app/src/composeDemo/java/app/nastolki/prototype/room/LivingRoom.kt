package app.nastolki.prototype.room

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.catalog.GameDocument
import app.nastolki.prototype.catalog.boxInk
import app.nastolki.prototype.catalog.shelfRows
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private data class Flight(val id: String, val source: RoomRect, val game: GameDocument)

@Composable
internal fun LivingRoom(
    games: List<GameDocument>,
    matching: List<GameDocument>,
    filters: TableFilters,
    loading: Boolean,
    loadError: Boolean,
    demo: Boolean,
    selectedId: String?,
    rollId: String?,
    searchOpen: Boolean,
    query: String,
    soundEnabled: Boolean,
    shelf: LazyListState,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onSelect: (GameDocument) -> Unit,
    onClose: () -> Unit,
    onIndex: () -> Unit,
    onAdd: () -> Unit,
    onInfo: (GameDocument) -> Unit,
    onPlayed: (GameDocument) -> Unit,
    onFilter: (FilterKind) -> Unit,
    onRoll: () -> Unit,
    onRollFinished: (String) -> Unit,
    onMode: () -> Unit,
    onReset: () -> Unit,
    onRetry: () -> Unit,
    onSound: () -> Unit,
) {
    val rows = remember(games) { shelfRows(games.map { it.id }) }
    val byId = remember(games) { games.associateBy { it.id } }
    val ids = remember(games, matching) { if (games.size == matching.size) null else matching.mapTo(mutableSetOf()) { it.id } }
    val bounds = remember { mutableMapOf<String, Rect>() }
    var clickedFrom by remember { mutableStateOf<Pair<String, Rect>?>(null) }
    var sceneOrigin by remember { mutableStateOf(Offset.Zero) }
    val flightProgress = remember { Animatable(0f) }
    var flight by remember { mutableStateOf<Flight?>(null) }
    val diceProgress = remember { Animatable(0f) }
    var highlightedId by remember { mutableStateOf<String?>(null) }
    val finishRoll by rememberUpdatedState(onRollFinished)
    val context = LocalContext.current
    val view = LocalView.current
    val focus = LocalFocusManager.current
    val tilt = rememberRoomTilt()
    val focusProgress = remember { derivedStateOf { flightProgress.value } }
    val density = LocalDensity.current
    val sound = remember(context) { RoomEffects(context) }
    val playEffects by rememberUpdatedState(soundEnabled)
    DisposableEffect(sound) { onDispose { sound.release() } }
    val prefs = remember(context) { RoomSideShelves(context) }
    var shelfChanges by remember { mutableIntStateOf(0) }
    val favorites = remember(shelfChanges, byId) { prefs.favoriteIds().mapNotNull(byId::get) }
    val frequent = remember(shelfChanges, byId, demo) { if (demo) matching.takeLast(4) else prefs.frequentIds(byId.keys).mapNotNull(byId::get) }
    val left = if (demo) games.take(4) else favorites
    val focusRequester = remember { FocusRequester() }

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(Color(0xFF1B1009))
        .onGloballyPositioned { sceneOrigin = it.positionInRoot() }) {
        val width = maxWidth.value
        val height = maxHeight.value
        val layout = remember(width, height) { RoomLayout(width, height) }
        val p = flightProgress.value.coerceIn(0f, 1f)
        val interactive = flight == null && selectedId == null
        val inputReady = interactive && rollId == null
        val activeGame = flight?.let { byId[it.id] ?: it.game }

        fun rectOf(rect: Rect?): RoomRect? {
            if (rect == null) return null
            if (rect.width < 3 || rect.height < 6) return null
            with(density) {
                val at = RoomRect(
                    (rect.left - sceneOrigin.x).toDp().value, (rect.top - sceneOrigin.y).toDp().value,
                    rect.width.toDp().value, rect.height.toDp().value,
                )
                return at.takeIf { it.centerY in (layout.cabinet.top - 4f)..(layout.cabinet.bottom + 4f) }
            }
        }

        LaunchedEffect(selectedId) {
            val target = selectedId?.let(byId::get)
            if (target == null) {
                if (flight != null) {
                    flightProgress.animateTo(0f, spring(.90f, 205f))
                    if (playEffects) sound.close()
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    flight = null
                }
                return@LaunchedEffect
            }
            focus.clearFocus()
            if (flight?.id != target.id) {
                if (flight != null) {
                    flightProgress.animateTo(0f, spring(.96f, 280f))
                    flight = null
                    withFrameMillis { }
                }
                val origin = clickedFrom?.takeIf { it.first == target.id }?.second
                clickedFrom = null
                val row = rows.indexOfFirst { it.any { cell -> target.id in cell } }
                val visible = row >= 0 && shelf.layoutInfo.visibleItemsInfo.any { it.index == row && it.size > 0 &&
                    it.offset >= shelf.layoutInfo.viewportStartOffset &&
                    it.offset + it.size <= shelf.layoutInfo.viewportEndOffset }
                if (row >= 0 && !visible && origin == null) {
                    shelf.scrollToItem(row)
                    repeat(2) { withFrameMillis { } }
                }
                flight = Flight(target.id, rectOf(origin ?: bounds[target.id]) ?: layout.fallbackSpine, target)
                if (!demo) {
                    prefs.opened(target.id)
                    shelfChanges++
                }
            }
            flightProgress.animateTo(1f, spring(.91f, 163f))
            if (playEffects) sound.open()
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }

        LaunchedEffect(rollId) {
            if (rollId != null) {
                try {
                    // The PWA puts the previous box back first, rolls the die, then lights the selected spine.
                    snapshotFlow { flight == null }.first { it }
                    focus.clearFocus()
                    val moving = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
                    if (moving) {
                        diceProgress.snapTo(0f)
                        diceProgress.animateTo(1f, tween(600, easing = CubicBezierEasing(0f, 0f, .58f, 1f)))
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    highlightedId = rollId
                    val row = rows.indexOfFirst { it.any { cell -> rollId in cell } }
                    val visible = shelf.layoutInfo.visibleItemsInfo.any {
                        it.index == row && it.offset >= shelf.layoutInfo.viewportStartOffset &&
                            it.offset + it.size <= shelf.layoutInfo.viewportEndOffset
                    }
                    if (row >= 0 && !visible) {
                        if (moving) shelf.animateScrollToItem(row) else shelf.scrollToItem(row)
                    }
                    if (moving) delay(800)
                    finishRoll(rollId)
                } finally {
                    highlightedId = null
                }
            }
        }

        LaunchedEffect(searchOpen) { if (searchOpen) focusRequester.requestFocus() }

        RoomArt(
            R.drawable.room_room,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.045f + p * .08f; scaleY = scaleX
                translationX = tilt.value.x * 6.dp.toPx(); translationY = tilt.value.y * 3.dp.toPx()
            },
            ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = 1f - p * .75f
            translationY = -p * 22.dp.toPx() + tilt.value.y * 1.5.dp.toPx()
            translationX = tilt.value.x * 2.dp.toPx()
            scaleX = 1f + p * .04f; scaleY = scaleX; transformOrigin = TransformOrigin(.5f, .55f)
        }) {
            RoomArt(R.drawable.room_cab_frame, Modifier.roomPlace(layout.cabinet), ContentScale.FillBounds)
            BookcaseWindow(byId, rows, ids, flight?.id, highlightedId, inputReady, tilt, shelf, bounds, { game ->
                clickedFrom = bounds[game.id]?.let { game.id to it }
                onSelect(game)
            }, Modifier.roomPlace(layout.window))
            val openSide: (GameDocument, Rect?) -> Unit = { game, rect ->
                clickedFrom = rect?.let { game.id to it }
                onSelect(game)
            }
            SideShelf(left, false, layout.cabinet, flight?.id, inputReady, openSide)
            SideShelf(frequent, true, layout.cabinet, flight?.id, inputReady, openSide)
        }
        RoomArt(R.drawable.catalog_table, Modifier.roomPlace(layout.table.to(layout.focusedTable, p)), ContentScale.FillBounds)
        RoomLight(tilt, focusProgress, Modifier.fillMaxSize())

        if (interactive) {
            if (searchOpen) {
                Box(
                    Modifier.roomPlace(RoomRect(width * .042f, 11f, width * .916f, (layout.header.height - 12f).coerceAtLeast(44f))),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    RoomArt(R.drawable.room_nameplate, Modifier.matchParentSize(), ContentScale.FillBounds)
                    BasicTextField(
                        query, onQuery, Modifier.fillMaxWidth().padding(start = 24.dp, end = 51.dp)
                            .focusRequester(focusRequester).semantics { contentDescription = "Поиск по названию" },
                        singleLine = true, textStyle = TextStyle(color = goldText, fontSize = 17.sp),
                        cursorBrush = SolidColor(goldText),
                        decorationBox = { field ->
                            Box {
                                if (query.isEmpty()) Text("Название игры", color = calmIvory.copy(alpha = .72f))
                                field()
                            }
                        },
                    )
                    TextButton(onClick = onSearch, modifier = Modifier.align(Alignment.CenterEnd)) { Text("×", color = goldText, fontSize = 22.sp) }
                }
                if (query.isNotBlank()) Box(
                    Modifier.roomPlace(RoomRect(width * .30f, layout.header.bottom + 3f, width * .40f, 24f))
                        .background(Color(0xDD241207)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Подходит ${matching.size}", style = roomCaption, maxLines = 1)
                }
            } else {
                RoomPlaque("Мои игры", Modifier.roomPlace(RoomRect(width * .19f, 2f, width * .62f, layout.header.height - 1f)))
                Box(
                    Modifier.roomPlace(RoomRect(width * .82f, 8f, width * .15f, 45f)).clickable(role = Role.Button, onClickLabel = "Звук") { onSound() },
                    contentAlignment = Alignment.Center,
                ) {
                    RoomArt(R.drawable.room_medal, Modifier.matchParentSize())
                    Text(if (soundEnabled) "♪" else "×", color = Color(0xFF39200D), fontSize = 20.sp)
                }
            }
            if (loading || loadError || games.isEmpty()) Column(
                Modifier.roomPlace(RoomRect(layout.window.left, layout.window.top + layout.window.height * .20f, layout.window.width, layout.window.height * .60f)),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (loading) "Открываю библиотеку…" else if (loadError) "Не удалось открыть каталог" else "Твоя полка пока пуста",
                    style = roomCaption, modifier = Modifier.padding(8.dp),
                )
                if (loadError) TextButton(onClick = onRetry) { Text("Повторить", color = goldText) }
                else if (!loading) TextButton(onClick = onAdd) { Text("Добавить первую игру", color = goldText) }
            }
            TableObjects(
                filters, if (!searchOpen && (ids != null || !filters.isEmpty)) "Подходит ${matching.size}" else null,
                onFilter, onRoll, onReset, diceProgress.asState(), inputReady,
                Modifier.roomPlace(RoomRect(8f, layout.table.top + 12f, width - 16f, layout.table.height - 14f)),
            )
            if (!loading && !loadError) Text(
                if (demo) "Демо · игры не записаны в коллекцию" else if (games.isEmpty()) "Посмотреть пример" else "${games.size} в коллекции",
                style = roomCaption.copy(color = Color(0xFFF1CD91), fontSize = 12.sp),
                modifier = Modifier.roomPlace(RoomRect(0f, minOf(layout.table.bottom + 5f, layout.tools.top - 24f), width, 24f))
                    .then(if (demo || games.isEmpty()) Modifier.clickable(role = Role.Button, onClickLabel = if (demo) "Показать свои игры" else "Показать пример") { onMode() }
                    else Modifier),
            )
            Row(Modifier.roomPlace(layout.tools), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                RoomTool("Картотека", onIndex, Modifier.weight(1f), icon = R.drawable.room_drawer, enabled = inputReady)
                RoomTool("Добавить", onAdd, Modifier.weight(1f), icon = R.drawable.room_roundbtn, mark = "+", enabled = inputReady)
                RoomTool("Найти", onSearch, Modifier.weight(1.65f).height(49.dp), red = true, searchMark = true, enabled = inputReady)
            }
        }

        if (flight != null && activeGame != null) {
            val selected = activeGame
            if (p >= .93f) {
                Box(Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Вернуть коробку на полку") { onClose() })
            }
            FlyingBox(selected, layout.boxAt(flight!!.source, p), p)
            if (p >= .93f) {
                val fields = selected.fields()
                val title = if (fields.year.isEmpty()) selected.title else "${selected.title}  ·  ${fields.year}"
                RoomPlaque(title, Modifier.roomPlace(layout.detailTitle), brass = true)
                TableStats(selected, Modifier.roomPlace(layout.stats))
                Box(Modifier.roomPlace(layout.note), contentAlignment = Alignment.TopCenter) {
                    Text(listOf(fields.categories, fields.note).filter(String::isNotBlank).joinToString("\n"), style = roomCaption,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 3.dp))
                }
                // Captures an upward flick on the physical box without making the background or tools drag targets.
                Box(Modifier.roomPlace(layout.openBox).pointerInput(selected.id) {
                    var moved = 0f
                    detectVerticalDragGestures(onDragStart = { moved = 0f }, onDragEnd = { if (moved < -42.dp.toPx()) onClose() }) { change, drag ->
                        moved += drag
                        change.consume()
                    }
                })
                Row(Modifier.roomPlace(layout.tools), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoomTool("На полку", onClose, Modifier.weight(1.04f), icon = R.drawable.room_roundbtn, mark = "↶", dock = true)
                    RoomTool("Карточка", { onInfo(selected) }, Modifier.weight(1f).height(52.dp))
                    if (!demo) RoomTool(if (fields.played == "yes") "Играли ✓" else "Играли",
                        { onPlayed(selected) }, Modifier.weight(.90f).height(52.dp), red = true)
                    RoomTool("Ещё раз", onRoll, Modifier.weight(.94f), icon = R.drawable.room_die, dock = true, enabled = rollId == null)
                }
                if (!demo) {
                    val isLiked = favorites.any { it.id == selected.id }
                    RoomTool(
                        if (isLiked) "Убрать из любимых" else "В любимые",
                        { prefs.toggleFavorite(selected.id); shelfChanges++ },
                        Modifier.roomPlace(RoomRect(width * .25f, height * .232f, width * .50f, 46f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun SideShelf(
    items: List<GameDocument>, right: Boolean, cabinet: RoomRect, hidden: String?,
    interactive: Boolean, choose: (GameDocument, Rect?) -> Unit,
) {
    items.take(4).forEachIndexed { i, game ->
        if (game.id == hidden) return@forEachIndexed
        var origin by remember(game.id) { mutableStateOf<Rect?>(null) }
        val box = minOf(35f, cabinet.width * .107f)
        val x = cabinet.left + cabinet.width * (if (right) .866f else .061f)
        val y = cabinet.top + cabinet.height * (.17f + i * .218f)
        val (face, ink) = boxInk(game.id)
        Box(
            Modifier.roomPlace(RoomRect(x,y,box,box * 1.19f)).background(face)
                .onGloballyPositioned { origin = it.boundsInRoot() }
                .then(if (interactive) Modifier.semantics { contentDescription = game.title }
                    .clickable(role = Role.Button, onClickLabel = if (right) "Открыть часто играемую" else "Открыть любимую") { choose(game, origin) }
                    else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val cover = demoCover(game.id)
            if (cover != null) RoomArt(cover, Modifier.matchParentSize(), ContentScale.Crop)
            else Text(game.title.take(1), color = ink, style = roomTitle.copy(fontSize = 14.sp))
        }
    }
}

private class RoomEffects(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(1)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val setDown = pool.load(context, R.raw.case_close, 1)
    private val slide = pool.load(context, R.raw.case_slide, 1)
    fun open() { pool.play(setDown, .34f, .34f, 1, 0, 1f) }
    fun close() { pool.play(slide, .27f, .27f, 1, 0, 1f) }
    fun release() = pool.release()
}

private class RoomSideShelves(context: Context) {
    private val data = context.getSharedPreferences("room_side_shelves", Context.MODE_PRIVATE)
    fun favoriteIds() = data.getString("favorites", "").orEmpty().split('|').filter(String::isNotBlank)
    fun toggleFavorite(id: String) {
        val list = favoriteIds()
        val next = if (id in list) list - id else (listOf(id) + list).take(4)
        data.edit().putString("favorites", next.joinToString("|")).apply()
    }
    fun opened(id: String) {
        val count = data.getInt("seen:$id", 0)
        data.edit().putInt("seen:$id", (count + 1).coerceAtMost(100_000)).apply()
    }
    fun frequentIds(ids: Set<String>) = ids.map { it to data.getInt("seen:$it", 0) }.filter { it.second > 0 }
        .sortedWith(compareByDescending<Pair<String,Int>> { it.second }.thenBy { it.first }).take(4).map { it.first }
}

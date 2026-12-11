package app.nastolki.prototype.feature.room

import app.nastolki.prototype.ui.roomPlace
import app.nastolki.prototype.feature.filters.FilterKind
import app.nastolki.prototype.ui.PlayedPill
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.RoomCloseButton
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.RoomLight
import app.nastolki.prototype.feature.filters.RoomOwner
import app.nastolki.prototype.ui.RoomRect
import app.nastolki.prototype.feature.filters.TableFilters
import app.nastolki.prototype.feature.filters.TableObjects
import app.nastolki.prototype.ui.calmIvory
import app.nastolki.prototype.ui.goldText
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.rememberRoomTilt
import app.nastolki.prototype.ui.roomCaption
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomSerif
import app.nastolki.prototype.ui.roomTitle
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.feature.shelves.boxInk
import app.nastolki.prototype.feature.shelves.shelfRows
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
    onEdit: (GameDocument) -> Unit,
    onPlay: (GameDocument) -> Unit,
    onPlayed: (GameDocument) -> Unit,
    onFilter: (FilterKind) -> Unit,
    onRoll: () -> Unit,
    onRollFinished: (String) -> Unit,
    onReset: () -> Unit,
    onRetry: () -> Unit,
    shelfName: String,
    ownIds: Set<String>,
    owners: List<RoomOwner>,
    onRefreshMedal: () -> Unit,
    onShelves: () -> Unit,
    onProfile: () -> Unit,
    onTools: () -> Unit,
    contentPadding: PaddingValues,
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

    val latestTools by rememberUpdatedState(onTools)
    RoomBackdrop(contentPadding, flightProgress.asState(), tilt,
        Modifier.fillMaxSize().clipToBounds().pointerInput(selectedId, rollId, searchOpen) {
            if (selectedId == null && rollId == null && !searchOpen) {
                var delta = 0f
                detectHorizontalDragGestures(onDragStart = { delta = 0f }, onDragEnd = {
                    if (delta < -52.dp.toPx()) latestTools()
                }) { change, amount ->
                    delta += amount
                    change.consume()
                }
            }
        }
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

        Box(Modifier.fillMaxSize().graphicsLayer {
            translationY = p * layout.selectionShift.dp.toPx() + tilt.value.y * 1.5.dp.toPx()
            translationX = tilt.value.x * 2.dp.toPx()
            scaleX = 1f + p; scaleY = scaleX; transformOrigin = TransformOrigin(.5f, layout.worldOriginY / height)
        }) {
            RoomArt(R.drawable.room_cab_frame, Modifier.roomPlace(layout.cabinet), ContentScale.FillBounds)
            BookcaseWindow(byId, rows, ids, flight?.id, highlightedId, layout.shelfRowsVisible, layout.unit, inputReady, tilt, shelf, bounds, { game ->
                clickedFrom = bounds[game.id]?.let { game.id to it }
                onSelect(game)
            }, Modifier.roomPlace(layout.window))
            val openSide: (GameDocument, Rect?) -> Unit = { game, rect ->
                clickedFrom = rect?.let { game.id to it }
                onSelect(game)
            }
            if (games.isNotEmpty()) {
                SideShelf(left, false, layout.cabinet, flight?.id, inputReady, openSide)
                SideShelf(frequent, true, layout.cabinet, flight?.id, inputReady, openSide)
            }
            if (p > 0f) Box(Modifier.roomPlace(layout.cabinet).background(Color(0xFF0A0502).copy(alpha = p * .62f)))
        }
        RoomArt(R.drawable.catalog_table, Modifier.roomPlace(layout.table.to(layout.focusedTable, p)), ContentScale.FillBounds)
        RoomLight(tilt, focusProgress, Modifier.fillMaxSize())

        if (interactive) {
            if (searchOpen) {
                Box(
                    Modifier.roomPlace(layout.search),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    RoomArt(R.drawable.room_nameplate, Modifier.matchParentSize(), ContentScale.FillBounds)
                    BasicTextField(
                        query, onQuery, Modifier.fillMaxWidth().padding(start = 24.dp, end = 51.dp)
                            .focusRequester(focusRequester).semantics { contentDescription = "Поиск по названию" },
                        singleLine = true, textStyle = TextStyle(color = goldText, fontSize = (18 * layout.unit).sp, fontFamily = roomSerif),
                        cursorBrush = SolidColor(goldText),
                        decorationBox = { field ->
                            Box {
                                if (query.isEmpty()) Text("Название игры…", style = TextStyle(
                                    color = calmIvory.copy(alpha = .72f), fontSize = (18 * layout.unit).sp, fontFamily = roomSerif,
                                ))
                                field()
                            }
                        },
                    )
                    RoomCloseButton(onSearch, Modifier.align(Alignment.CenterEnd).size(44.dp),
                        label = "Закрыть поиск", brass = false)
                }
            }
            if (!searchOpen) RoomHeader(layout, games.size, shelfName, inputReady, onShelves, onRefreshMedal)
            if (loading || loadError || games.isEmpty()) Column(
                Modifier.roomPlace(RoomRect(layout.window.left, layout.window.top + layout.window.height * .20f, layout.window.width, layout.window.height * .60f)),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (loading || loadError) {
                    Text(if (loading) "Открываю библиотеку…" else "Не удалось открыть каталог", style = roomCaption)
                    if (loadError) TextButton(onClick = onRetry) { Text("Повторить", color = goldText) }
                } else {
                    val radius = RoundedCornerShape((10 * layout.unit).dp)
                    val emptyText = roomCaption.copy(
                        color = Color(0xFFF2E3C2), fontSize = (14 * layout.unit).sp,
                        lineHeight = (18.2f * layout.unit).sp, textAlign = TextAlign.Center,
                    )
                    Column(
                        Modifier.widthIn(max = (195 * layout.unit).dp)
                            .shadow((6 * layout.unit).dp, radius)
                            .background(Color(0xBF140A04), radius)
                            .border(layout.unit.dp, Color(0x73E8BE6E), radius)
                            .padding(horizontal = (14 * layout.unit).dp, vertical = (13 * layout.unit).dp),
                        verticalArrangement = Arrangement.spacedBy((3 * layout.unit).dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Полки пока пусты.", style = emptyText)
                        Text("Нажми «Добавить», чтобы поставить первую игру.", style = emptyText)
                    }
                }
            }
            TableObjects(filters, onFilter, onRoll, diceProgress.asState(), inputReady, layout.unit,
                Modifier.roomPlace(layout.felt), owners)
            if (query.isNotBlank() || !filters.isEmpty) Row(
                Modifier.roomPlace(layout.hits), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Подходит ${matching.size} ${gameWord(matching.size)}", style = roomCaption.copy(fontSize = (13.5f * layout.unit).sp))
                if (!filters.isEmpty) TextButton(onClick = onReset, enabled = inputReady) { Text("сбросить", color = goldText) }
            }
            RoomBottom(layout, inputReady, onIndex, onAdd, onSearch, onProfile)
            RoomCaseEdge(layout, inputReady, onTools)

        }

        if (flight != null && activeGame != null) {
            val selected = activeGame
            if (p >= .93f) {
                Box(Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Вернуть коробку на полку") { onClose() })
            }
            val boxTarget = if (selected.fields().coverUrl.isBlank()) layout.blankBox else layout.openBox
            FlyingBox(selected, layout.boxAt(flight!!.source, p, boxTarget), p)
            if (p >= .93f) {
                val fields = selected.fields()
                val mid = layout.selectedMid
                val u = layout.unit
                Box(Modifier.roomPlace(layout.detailTitle), contentAlignment = Alignment.Center) {
                    RoomArt(R.drawable.room_nameplate, Modifier.matchParentSize(), ContentScale.FillBounds)
                    Column(Modifier.padding(horizontal = (27 * u).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(selected.title, style = roomTitle.copy(fontSize = (24 * u).sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (fields.year.isNotBlank()) Text("${fields.year} г.", style = roomCaption.copy(fontSize = (11 * u).sp, color = goldText))
                    }
                }
                TableStats(selected, layout)
                if (fields.note.isNotBlank()) Box(
                    Modifier.roomPlace(layout.rect(30f, 84f + mid, 262f, 128f)).clickable(role = Role.Button, onClickLabel = "Открыть заметку") { onInfo(selected) },
                ) {
                    RoomArt(R.drawable.room_note, Modifier.matchParentSize(), ContentScale.FillBounds)
                    RoomArt(R.drawable.room_pin, Modifier.align(Alignment.TopCenter).size((22 * u).dp, (25 * u).dp))
                    Column(Modifier.padding(start = (20 * u).dp, top = (29 * u).dp, end = (20 * u).dp, bottom = (15 * u).dp)) {
                        Text(fields.note, style = paperInk.copy(fontSize = (13 * u).sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text("читать", Modifier.align(Alignment.End), style = paperInk.copy(fontSize = (11 * u).sp))
                    }
                }
                val isLiked = favorites.any { it.id == selected.id }
                TableAction(if (isLiked) "Убрать из любимых" else "В любимые", "heart",
                    Modifier.roomPlace(layout.rect(330f, 94f + mid, 46f, 46f)),
                    { prefs.toggleFavorite(selected.id); shelfChanges++ }, active = isLiked)
                if (selected.id in ownIds) TableAction("Править игру", "edit", Modifier.roomPlace(layout.rect(330f, 150f + mid, 46f, 46f)),
                    { onEdit(selected) })
                if (fields.note.isBlank()) Column(Modifier.roomPlace(layout.rect(12f, 146f + mid, 62f, 72f))
                    .clickable(role = Role.Button, onClickLabel = "Играем: блокнот счёта") { onPlay(selected) },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    RoomArt(R.drawable.room_quill, Modifier.size((50 * u).dp))
                    Text("играем", style = roomCaption.copy(fontSize = (13 * u).sp, fontFamily = roomHand))
                }
                // Captures an upward flick on the physical box without making the background or tools drag targets.
                Box(Modifier.roomPlace(boxTarget).pointerInput(selected.id) {
                    var moved = 0f
                    detectVerticalDragGestures(onDragStart = { moved = 0f }, onDragEnd = { if (moved < -42.dp.toPx()) onClose() }) { change, drag ->
                        moved += drag
                        change.consume()
                    }
                })
                Row(Modifier.roomPlace(layout.tools), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    RoomNavControl("На полку", "back", u, action = onClose)
                    if (selected.id in ownIds) PlayedPill(fields.played == "yes", u, { onPlayed(selected) },
                        Modifier.padding(bottom = (14 * u).dp).width((176 * u).dp).height((59 * u).dp))
                    RoomNavControl("Ещё раз", "die", u, enabled = rollId == null, action = onRoll)
                }

            }
        }
    }
}

@Composable
private fun RoomBackdrop(
    contentPadding: PaddingValues,
    flight: State<Float>,
    tilt: State<Offset>,
    stageModifier: Modifier,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().clipToBounds().background(Color(0xFF1B1009))) {
        RoomArt(
            R.drawable.room_room,
            Modifier.matchParentSize().graphicsLayer {
                scaleX = 1f + flight.value.coerceIn(0f, 1f) * .08f; scaleY = scaleX
                translationX = tilt.value.x * 6.dp.toPx(); translationY = tilt.value.y * 3.dp.toPx()
            },
            ContentScale.FillHeight,
        )
        BoxWithConstraints(Modifier.padding(contentPadding).consumeWindowInsets(contentPadding).then(stageModifier), content = content)
    }
}

@Composable
private fun SideShelf(
    items: List<GameDocument>, right: Boolean, cabinet: RoomRect, hidden: String?,
    interactive: Boolean, choose: (GameDocument, Rect?) -> Unit,
) {
    val sideX = cabinet.left + cabinet.width * (if (right) 318.5f / 390f else 17.5f / 390f)
    val u = cabinet.width / 390f
    Box(Modifier.roomPlace(RoomRect(sideX - 6*u, cabinet.top + 17*u, 66*u, 20*u)), contentAlignment = Alignment.Center) {
        Text(if (right) "Частые" else "Любимые", style = roomCaption.copy(fontFamily = roomHand, color = goldText, fontSize = (11*u).sp))
    }
    if (items.isEmpty()) Box(Modifier.roomPlace(RoomRect(sideX, cabinet.top + 57*u, 54*u, 43*u)), contentAlignment = Alignment.BottomCenter) {
        Text(if (right) "встанут сами" else "отметь ♥ на столе",
            style = roomCaption.copy(fontFamily = roomHand, color = goldText.copy(alpha = .7f), fontSize = (9.5f*u).sp))
    }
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
            Text(game.title.take(1), color = ink, style = roomTitle.copy(fontSize = 14.sp))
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

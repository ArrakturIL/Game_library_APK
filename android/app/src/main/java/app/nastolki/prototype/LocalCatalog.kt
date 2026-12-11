package app.nastolki.prototype

import app.nastolki.prototype.feature.room.gameWord
import app.nastolki.prototype.ui.ArtChoice
import app.nastolki.prototype.ui.ArtChoices
import app.nastolki.prototype.feature.card.CatalogForm
import app.nastolki.prototype.feature.shelves.CatalogIndex
import app.nastolki.prototype.data.catalog.CatalogProfileState
import app.nastolki.prototype.data.catalog.CatalogStore
import app.nastolki.prototype.feature.filters.FilterKind
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.feature.importing.ImportPanel
import app.nastolki.prototype.feature.room.LivingRoom
import app.nastolki.prototype.data.catalog.PERSONAL_LIBRARY
import app.nastolki.prototype.feature.profile.ProfilePanel
import app.nastolki.prototype.feature.room.RoomCamera
import app.nastolki.prototype.feature.filters.RoomOwner
import app.nastolki.prototype.ui.RoomPaper
import app.nastolki.prototype.feature.filters.TableFilterTray
import app.nastolki.prototype.feature.filters.TableFilters
import app.nastolki.prototype.feature.filters.chooseRoomGame
import app.nastolki.prototype.data.catalog.exportLibrary
import app.nastolki.prototype.feature.filters.filtersSaver
import app.nastolki.prototype.feature.card.gameFieldsSaver
import app.nastolki.prototype.data.catalog.normalizeTitle
import app.nastolki.prototype.ui.paperBrown
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.feature.shelves.shelfRows
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.data.cloud.scheduleCatalogCloudPush
import app.nastolki.prototype.feature.tools.PlayRoom
import app.nastolki.prototype.data.lookup.DeferredBarcodeStore
import app.nastolki.prototype.data.lookup.LookupDraft
import app.nastolki.prototype.data.lookup.LookupMode
import app.nastolki.prototype.feature.lookup.LookupSheetContent
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocalCatalog(store: CatalogStore) {
    var viewId by rememberSaveable { mutableStateOf(PERSONAL_LIBRARY) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var playId by rememberSaveable { mutableStateOf<String?>(null) }
    var panel by rememberSaveable { mutableStateOf<String?>(null) }
    var showIndex by rememberSaveable { mutableStateOf(false) }
    var rollId by remember { mutableStateOf<String?>(null) }
    var lastRollId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var lookupDraft by remember { mutableStateOf<LookupDraft?>(null) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by rememberSaveable(stateSaver = gameFieldsSaver) { mutableStateOf(GameFields()) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var filters by rememberSaveable(stateSaver = filtersSaver) { mutableStateOf(TableFilters()) }
    var openFilter by rememberSaveable { mutableStateOf<FilterKind?>(null) }
    LaunchedEffect(openFilter) { android.util.Log.d("NastolkiFilter", "openFilter=$openFilter") }
    val profile by remember(store) { store.profileFlow() }.collectAsState(CatalogProfileState())
    val circles by remember(store) { store.circlesFlow() }.collectAsState(emptyList())
    val ownGames by remember(store) { store.observe() }.collectAsState(emptyList())
    val syncedAt by rememberUpdatedState(profile.syncedAt)
    val ownIds = remember(ownGames) { ownGames.mapTo(mutableSetOf()) { it.id } }
    val circle = circles.firstOrNull { it.id == viewId && it.joined && !it.gone }
    var writeSequence by remember { mutableIntStateOf(0) }
    var readRetry by remember { mutableIntStateOf(0) }
    var writeBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val toast = remember { SnackbarHostState() }
    val context = LocalContext.current
    val life = LocalLifecycleOwner.current.lifecycle
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val json = exportLibrary(store.ownSnapshot(), "Мои игры", System.currentTimeMillis())
                    requireNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                }
                toast.showSnackbar("Копия сохранена")
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { toast.showSnackbar("Не получилось сохранить копию") }
        }
    }
    fun refresh() {
        scope.launch {
            if (!profile.signedIn) toast.showSnackbar("Обновлять нечего: войди в профиль, и игры будут в облаке")
            else try {
                store.cloud.syncAll()
                toast.showSnackbar("Полки обновлены")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { toast.showSnackbar(e.message ?: "Не удалось обновить полки") }
        }
    }
    LaunchedEffect(profile.signedIn, life) {
        if (!profile.signedIn) return@LaunchedEffect
        life.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (System.currentTimeMillis() - (syncedAt ?: 0L) >= 60_000L) {
                try { store.cloud.syncAll() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            }
            while (true) {
                delay(300_000)
                try { store.cloud.syncAll() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            }
        }
    }
    LaunchedEffect(writeSequence) {
        if (writeSequence > 0 && profile.signedIn) scheduleCatalogCloudPush(context)
    }
    val roomPrefs = remember(context) { context.getSharedPreferences("room_accessibility", Context.MODE_PRIVATE) }
    var sound by remember { mutableStateOf(roomPrefs.getBoolean("sound", true)) }
    var local by remember { mutableStateOf<List<GameDocument>?>(null) }
    var readError by remember { mutableStateOf(false) }
    LaunchedEffect(store, readRetry, viewId) {
        readError = false
        local = null
        store.observeLibrary(viewId).catch { readError = true }.collect { local = it }
    }
    val pool = local.orEmpty()
    val owners = remember(pool, circle?.id, profile.accountId) {
        if (circle == null) emptyList() else pool.mapNotNull { item ->
            val raw = JSONObject(item.raw)
            raw.optString("ownerId").takeIf(String::isNotBlank)?.let { id ->
                RoomOwner(id, if (id == profile.accountId) "мои" else raw.optString("ownerName").ifBlank { "?" })
            }
        }.distinctBy { it.id }.sortedWith(compareBy({ if (it.id == profile.accountId) 0 else 1 }, { it.label }))
    }
    val selected = pool.firstOrNull { it.id == selectedId }
    val pendingDelete = ownGames.firstOrNull { it.id == pendingDeleteId }
    val tags = remember(pool) { pool.flatMap { it.fields().categories.split(',') }.map(String::trim)
        .filter(String::isNotEmpty).distinctBy(::normalizeTitle).sorted() }
    val q = normalizeTitle(query)
    val matching = remember(pool, q, filters) {
        pool.filter { normalizeTitle(it.title).contains(q) && (filters.isEmpty || filters.accepts(it.fields(), if (filters.owner != null) JSONObject(it.raw).optString("ownerId") else null)) }
    }
    val shelf = rememberLazyListState()
    val index = rememberLazyListState()

    LaunchedEffect(q, filters) {
        if (q.isEmpty() && filters.isEmpty) return@LaunchedEffect
        if (selectedId == null && matching.isNotEmpty()) {
            val target = matching.first().id
            val row = shelfRows(pool.map { it.id }).indexOfFirst { it.any { cell -> target in cell } }
            if (row >= 0) shelf.requestScrollToItem(row)
            index.requestScrollToItem(0)
        }
    }

    fun edit(game: GameDocument?) {
        if (game != null && game.id !in ownIds) return
        lookupDraft = null
        editorId = game?.id
        draft = game?.fields() ?: GameFields()
        message = null
        infoOpen = false
        editorOpen = true
    }
    fun open(game: GameDocument) { showIndex = false; selectedId = game.id }
    fun roll() {
        if (rollId != null) return
        val game = chooseRoomGame(matching, selectedId ?: lastRollId)
        if (game != null) {
            selectedId = null
            rollId = game.id
        } else scope.launch {
            toast.showSnackbar(if (pool.isEmpty()) "Добавь игры, чтобы бросить кубик." else "Нет игр под эти условия.")
        }
    }
    fun save() {
        if (writeBusy) return
        val form = draft
        try { GameDocument.manual(form, 0) } catch (invalid: IllegalArgumentException) {
            message = invalid.message ?: "Проверь поля игры."
            return
        }
        writeBusy = true
        scope.launch {
            try {
                val found = lookupDraft
                val saved = if (editorId == null && found != null) store.saveDraft(found.toGameDocument(System.currentTimeMillis()), form)
                else store.save(editorId, form)
                found?.fields?.barcodes?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)?.forEach {
                    DeferredBarcodeStore(context).remove(it)
                }
                lookupDraft = null
                writeSequence++
                editorOpen = false
                if (editorId != null) selectedId = saved.id
                else {
                    query = ""
                    filters = TableFilters()
                    scope.launch { toast.showSnackbar("Игра на полке") }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message = "Не удалось сохранить. Введённый текст остался." }
            finally { writeBusy = false }
        }
    }
    fun togglePlayed(game: GameDocument) {
        if (game.id !in ownIds || writeBusy) return
        writeBusy = true
        val fields = game.fields()
        scope.launch {
            try { store.save(game.id, fields.copy(played = if (fields.played == "yes") "no" else "yes")); writeSequence++ }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { toast.showSnackbar("Не удалось сохранить отметку.") }
            finally { writeBusy = false }
        }
    }
    fun closeSearch() { searchOpen = false; query = "" }
    BackHandler(
        (rollId != null || selectedId != null || searchOpen) && !editorOpen && pendingDeleteId == null && !showIndex && !infoOpen && openFilter == null && panel == null,
    ) {
        when {
            rollId != null -> rollId = null
            selectedId != null -> selectedId = null
            else -> closeSearch()
        }
    }

    RoomCamera(
        showTools = panel == "tools",
        library = {
            Scaffold(snackbarHost = { SnackbarHost(toast) }, contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                Box(Modifier.fillMaxSize()) {
                    LivingRoom(
                        pool, matching, filters, local == null && !readError, readError, false,
                        selectedId, rollId, searchOpen, query, sound, shelf,
                        onQuery = { query = it }, onSearch = { if (searchOpen) closeSearch() else searchOpen = true },
                        onSelect = ::open, onClose = { selectedId = null }, onIndex = { showIndex = true },
                        onAdd = { panel = "add" }, onInfo = { infoOpen = true }, onEdit = ::edit,
                        onPlay = { playId = it.id; selectedId = null; panel = "tools" }, onPlayed = ::togglePlayed,
                        onFilter = { android.util.Log.d("NastolkiFilter", "onFilter $it", Throwable()); openFilter = it }, onRoll = ::roll,
                        onRollFinished = { id ->
                            if (rollId == id) {
                                rollId = null
                                matching.firstOrNull { it.id == id }?.let {
                                    lastRollId = id
                                    open(it)
                                }
                            }
                        },
                        onReset = { filters = TableFilters() }, onRetry = { readRetry++ },
                        shelfName = circle?.name ?: "Мои игры", ownIds = ownIds, owners = owners,
                        onRefreshMedal = ::refresh, onShelves = { panel = "shelves" }, onProfile = { panel = "profile" }, onTools = { playId = null; panel = "tools" },
                        contentPadding = padding,
                    )
                    openFilter?.let { kind ->
                        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                            TableFilterTray(kind, filters, tags, pool, { filters = it }, { android.util.Log.d("NastolkiFilter", "close called", Throwable()); openFilter = null }, owners)
                        }
                    }
                }
            }
        },
        tools = {
            PlayRoom(games = pool, startGame = pool.firstOrNull { it.id == playId },
                active = panel == "tools", onReturn = { panel = null })
        },
    )

    if (showIndex) RoomPaper("Картотека", { showIndex = false }) {
        if (matching.isEmpty()) Text(
            if (pool.isEmpty()) "Полки пока пусты." else "По этим условиям игр нет.", style = paperInk,
        )
        else CatalogIndex(matching, index, ::open, Modifier.fillMaxSize())
    }

    when (panel) {
        "add" -> RoomPaper("Добавить", { panel = null }) {
            ArtChoices {
                val choices = listOf(
                    Triple("Через ИИ по фото полок", "Твой ИИ-помощник соберёт файл со всеми играми", "import"),
                    Triple("Коллекция с BGG", "Если игры уже отмечены на BoardGameGeek — по нику", "collection"),
                    Triple("Из файла", "Копия библиотеки или готовый файл «Настолок»", "file"),
                    Triple("Штрихкод", "Камерой, одну коробку или подряд", "scan"),
                    Triple("Найти по названию", "В BoardGameGeek, параметры и обложка подтянутся сами", "bgg"),
                    Triple("Вручную", "Название и параметры, всё остальное по желанию", "manual"),
                )
                choices.forEachIndexed { i, (title, hint, target) ->
                    if (i == 0 || i == 3) Text(if (i == 0) "Много сразу" else "По одной", style = paperInk)
                    ArtChoice(title, hint) { if (target == "manual") { panel = null; edit(null) } else panel = target }
                }
            }
        }
        "import", "file" -> ImportPanel(panel == "file", ownGames, { panel = null }, store::importLibrary) {
            panel = null
            viewId = PERSONAL_LIBRARY
            writeSequence++
            scope.launch { toast.showSnackbar("Добавлено: ${it.added}. Дополнено: ${it.supplemented}.") }
        }
        "scan", "bgg", "collection" -> {
            val mode = when (panel) { "scan" -> LookupMode.BARCODE; "collection" -> LookupMode.COLLECTION; else -> LookupMode.SEARCH }
            RoomPaper(when (mode) {
                LookupMode.BARCODE -> "Штрихкод"
                LookupMode.COLLECTION -> "Коллекция с BGG"
                LookupMode.SEARCH -> "Найти по названию"
            }, { panel = null }) {
                LookupSheetContent(
                    mode, ownGames,
                    onDraft = { found ->
                        panel = null
                        edit(null)
                        lookupDraft = found
                        draft = found.fields
                    },
                    onCollection = { found ->
                        scope.launch {
                            try {
                                val imported = store.importLibrary(JSONArray(found.map { it.toImportObject() }).toString())
                                panel = null
                                viewId = PERSONAL_LIBRARY
                                writeSequence++
                                toast.showSnackbar("Добавлено: ${imported.added}. Дополнено: ${imported.supplemented}.")
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { toast.showSnackbar("Не удалось добавить коллекцию BGG") }
                        }
                    },
                    onExisting = { game, newCode, cover ->
                        scope.launch {
                            val f = game.fields()
                            val codes = (f.barcodes.split(',').map(String::trim).filter(String::isNotEmpty) + listOfNotNull(newCode)).distinct()
                            try {
                                if (newCode != null || (cover != null && f.coverUrl.isBlank())) {
                                    store.save(game.id, f.copy(barcodes = codes.joinToString(", "), coverUrl = f.coverUrl.ifBlank { cover.orEmpty() }))
                                    writeSequence++
                                }
                                panel = null
                                open(game)
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { toast.showSnackbar("Не удалось обновить игру") }
                        }
                    }, modifier = Modifier.fillMaxSize(),
                    onBatchAdd = { found ->
                        store.acceptScanned(found.toGameDocument(System.currentTimeMillis()))
                        writeSequence++
                    },
                    onBatchExisting = { game, code, cover ->
                        val current = store.ownSnapshot().firstOrNull { it.id == game.id }
                            ?: throw IllegalArgumentException("Игра больше не в каталоге")
                        val f = current.fields()
                        val codes = (f.barcodes.split(',').map(String::trim).filter(String::isNotEmpty) + code).distinct()
                        store.save(current.id, f.copy(barcodes = codes.joinToString(", "), coverUrl = f.coverUrl.ifBlank { cover.orEmpty() }))
                        writeSequence++
                    },
                )
            }
        }
        "shelves" -> RoomPaper("Полки", { panel = null }) {
            ArtChoices {
                ArtChoice("Мои игры", "${ownGames.size} ${gameWord(ownGames.size)}, только твои", selected = viewId == PERSONAL_LIBRARY) {
                    viewId = PERSONAL_LIBRARY; panel = null
                }
                circles.filter { it.joined || it.gone }.forEach { library ->
                    ArtChoice(library.name, if (library.gone) "код больше не действует" else
                        library.members.joinToString(", ") { it.name }.ifBlank { "общая библиотека" },
                        selected = viewId == library.id) { if (!library.gone) { viewId = library.id; panel = null } }
                }
                Text("Общие библиотеки", style = paperInk)
                ArtChoice(if (circles.isEmpty()) "Семья, друзья, клуб" else "Создать или войти по коду",
                    if (profile.signedIn) "В профиле: новая общая библиотека или вход по коду"
                    else "Сначала войди в профиль — потом общая библиотека по коду") { panel = "profile" }
            }
        }
        "profile" -> ProfilePanel(store.cloud, profile, circles, sound, onSound = {
            sound = !sound
            roomPrefs.edit().putBoolean("sound", sound).apply()
        }, onExport = { export.launch("nastolki.json") }, close = { panel = null },
            onView = { viewId = it; panel = null })
        null -> Unit
        else -> Unit
    }

    if (editorOpen) MaterialTheme(colorScheme = vellum) {
        CatalogForm(draft, { draft = it; message = null }, editorId != null, writeBusy, message,
            onCancel = { editorOpen = false }, onSave = ::save, onDelete = if (editorId != null) ({
                pendingDeleteId = editorId
                editorOpen = false
            }) else null)
    }

    if (infoOpen && selected != null) RoomPaper("Заметка", { infoOpen = false }, compact = true) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Text(selected.fields().note, style = paperInk)
            TextButton(onClick = { infoOpen = false }) { Text("Закрыть", color = paperBrown) }
        }
    }

    if (pendingDelete != null) MaterialTheme(colorScheme = vellum) {
        AlertDialog(
            onDismissRequest = { if (!writeBusy) pendingDeleteId = null },
            title = { Text("Удалить игру?") },
            text = { Text("«${pendingDelete.title}» исчезнет из этой коллекции.") },
            confirmButton = {
                TextButton(onClick = {
                    if (!writeBusy) {
                        writeBusy = true
                        scope.launch {
                            try {
                                store.delete(pendingDelete.id)
                                writeSequence++
                                if (selectedId == pendingDelete.id) selectedId = null
                                pendingDeleteId = null
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) {
                                pendingDeleteId = null
                                toast.showSnackbar("Не удалось удалить игру.")
                            } finally { writeBusy = false }
                        }
                    }
                }, enabled = !writeBusy) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteId = null }, enabled = !writeBusy) { Text("Отмена") } },
        )
    }
}

private val vellum = lightColorScheme(
    primary = Color(0xFF6C361D), onPrimary = Color(0xFFFFF0D3),
    surface = Color(0xFFF9EBD0), surfaceContainer = Color(0xFFF3E4C6),
    surfaceContainerHigh = Color(0xFFF1E2C1), onSurface = Color(0xFF362113),
    onSurfaceVariant = Color(0xFF61412A), outline = Color(0xFF876442),
    error = Color(0xFF932E23),
)

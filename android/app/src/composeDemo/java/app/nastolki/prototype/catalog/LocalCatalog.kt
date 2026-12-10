package app.nastolki.prototype.catalog

import android.content.Context
import androidx.activity.compose.BackHandler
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
import app.nastolki.prototype.room.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocalCatalog(store: CatalogStore) {
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var showIndex by rememberSaveable { mutableStateOf(false) }
    var rollId by remember { mutableStateOf<String?>(null) }
    var lastRollId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by rememberSaveable(stateSaver = gameFieldsSaver) { mutableStateOf(GameFields()) }
    var deleteOpen by rememberSaveable { mutableStateOf(false) }
    var filters by rememberSaveable(stateSaver = filtersSaver) { mutableStateOf(TableFilters()) }
    var openFilter by rememberSaveable { mutableStateOf<FilterKind?>(null) }
    var readRetry by remember { mutableIntStateOf(0) }
    var writeBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val toast = remember { SnackbarHostState() }
    val context = LocalContext.current
    val roomPrefs = remember(context) { context.getSharedPreferences("room_accessibility", Context.MODE_PRIVATE) }
    var sound by remember { mutableStateOf(roomPrefs.getBoolean("sound", true)) }
    var showDemo by remember { mutableStateOf(roomPrefs.getBoolean("show_example", true)) }

    fun switchExample(enabled: Boolean) {
        showDemo = enabled
        roomPrefs.edit().putBoolean("show_example", enabled).apply()
    }

    var local by remember { mutableStateOf<List<GameDocument>?>(null) }
    var readError by remember { mutableStateOf(false) }
    LaunchedEffect(store, readRetry) {
        readError = false
        store.observe().catch { readError = true }.collect { local = it }
    }
    LaunchedEffect(local?.isNotEmpty()) {
        if (local?.isNotEmpty() == true && showDemo) switchExample(false)
    }
    val demo = local?.isEmpty() == true && showDemo && !readError
    val pool = remember(local, demo) { roomSource(local.orEmpty(), demoGames, demo) }
    val selected = pool.firstOrNull { it.id == selectedId }
    val tags = remember(pool) { pool.flatMap { it.fields().categories.split(',') }.map(String::trim)
        .filter(String::isNotEmpty).distinctBy(::normalizeTitle).sorted() }
    val q = normalizeTitle(query)
    val matching = remember(pool, q, filters) {
        pool.filter { normalizeTitle(it.title).contains(q) && (filters.isEmpty || filters.accepts(it.fields())) }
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
        if (game != null && isRoomDemo(game.id)) return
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
                val saved = store.save(editorId, form)
                editorOpen = false
                if (editorId != null) selectedId = saved.id
                else {
                    switchExample(false)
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
        if (isRoomDemo(game.id) || writeBusy) return
        writeBusy = true
        val fields = game.fields()
        scope.launch {
            try { store.save(game.id, fields.copy(played = if (fields.played == "yes") "no" else "yes")) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { toast.showSnackbar("Не удалось сохранить отметку.") }
            finally { writeBusy = false }
        }
    }
    fun closeSearch() { searchOpen = false; query = "" }
    BackHandler(
        (rollId != null || selectedId != null || searchOpen) && !editorOpen && !deleteOpen && !showIndex && !infoOpen && openFilter == null,
    ) {
        when {
            rollId != null -> rollId = null
            selectedId != null -> selectedId = null
            else -> closeSearch()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(toast) }, contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            LivingRoom(
                pool, matching, filters, local == null && !readError, readError, demo,
                selectedId, rollId, searchOpen, query, sound, shelf,
                onQuery = { query = it }, onSearch = { if (searchOpen) closeSearch() else searchOpen = true },
                onSelect = ::open, onClose = { selectedId = null }, onIndex = { showIndex = true },
                onAdd = { edit(null) }, onInfo = { infoOpen = true }, onPlayed = ::togglePlayed,
                onFilter = { openFilter = it }, onRoll = ::roll,
                onRollFinished = { id ->
                    if (rollId == id) {
                        rollId = null
                        matching.firstOrNull { it.id == id }?.let {
                            lastRollId = id
                            open(it)
                        }
                    }
                },
                onMode = { switchExample(!showDemo); filters = TableFilters(); closeSearch() },
                onReset = { filters = TableFilters() }, onRetry = { readRetry++ },
                onSound = { sound = !sound; roomPrefs.edit().putBoolean("sound", sound).apply() },
            )
        }
    }

    if (showIndex) MaterialTheme(colorScheme = vellum) {
        ModalBottomSheet(
            onDismissRequest = { showIndex = false },
            containerColor = Color(0xFFF3E5C8), contentColor = Color(0xFF392413),
        ) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.77f).padding(horizontal = 18.dp)) {
                Text("Картотека", style = MaterialTheme.typography.headlineMedium)
                if (matching.isEmpty()) Text(if (pool.isEmpty()) "Коллекция пока пуста." else "По этим условиям игр нет.", Modifier.padding(vertical = 16.dp))
                else CatalogIndex(matching, index, ::open, Modifier.weight(1f))
            }
        }
    }

    if (editorOpen) MaterialTheme(colorScheme = vellum) {
        CatalogForm(draft, { draft = it; message = null }, editorId != null, writeBusy, message,
            onCancel = { editorOpen = false }, onSave = ::save)
    }

    openFilter?.let { kind ->
        TableFilterDialog(kind, filters, tags, { filters = it }, { openFilter = null })
    }

    if (infoOpen && selected != null) MaterialTheme(colorScheme = vellum) {
        val f = selected.fields()
        AlertDialog(
            onDismissRequest = { infoOpen = false },
            title = { Text(selected.title) },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (f.note.isNotBlank()) Text(f.note)
                    if (f.categories.isNotBlank()) Text(f.categories)
                    if (f.barcodes.isNotBlank()) Text("Штрихкоды: ${f.barcodes}")
                    if (isRoomDemo(selected.id)) Text("Это пример, он не сохранён в твою библиотеку.")
                    else TextButton(onClick = { infoOpen = false; deleteOpen = true }) { Text("Удалить игру", color = Color(0xFF8A281D)) }
                }
            },
            confirmButton = {
                if (isRoomDemo(selected.id)) TextButton(onClick = { infoOpen = false }) { Text("Закрыть") }
                else TextButton(onClick = { edit(selected) }) { Text("Изменить") }
            },
            dismissButton = { if (!isRoomDemo(selected.id)) TextButton(onClick = { infoOpen = false }) { Text("Закрыть") } },
        )
    }

    if (deleteOpen && selected != null) MaterialTheme(colorScheme = vellum) {
        AlertDialog(
            onDismissRequest = { if (!writeBusy) deleteOpen = false },
            title = { Text("Удалить игру?") },
            text = { Text("«${selected.title}» исчезнет из этой коллекции.") },
            confirmButton = {
                TextButton(onClick = {
                    if (!writeBusy) {
                        writeBusy = true
                        scope.launch {
                            try {
                                store.delete(selected.id)
                                selectedId = null
                                deleteOpen = false
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) {
                                deleteOpen = false
                                toast.showSnackbar("Не удалось удалить игру.")
                            } finally { writeBusy = false }
                        }
                    }
                }, enabled = !writeBusy) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleteOpen = false }, enabled = !writeBusy) { Text("Отмена") } },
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

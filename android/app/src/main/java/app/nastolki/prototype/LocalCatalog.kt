package app.nastolki.prototype

import app.nastolki.prototype.ui.BoxColorProvider
import app.nastolki.prototype.ui.PaperToast
import app.nastolki.prototype.feature.card.CatalogForm
import app.nastolki.prototype.feature.lookup.EnrichmentSheet
import app.nastolki.prototype.feature.lookup.EnrichmentHint
import app.nastolki.prototype.feature.lookup.rememberCatalogEnrichment
import app.nastolki.prototype.feature.shelves.CatalogIndex
import app.nastolki.prototype.data.catalog.CatalogProfileState
import app.nastolki.prototype.data.catalog.CatalogStore
import app.nastolki.prototype.feature.filters.FilterKind
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.feature.importing.ImportPanel
import app.nastolki.prototype.feature.room.CatalogAddPicker
import app.nastolki.prototype.feature.room.CatalogNote
import app.nastolki.prototype.feature.room.CatalogShelfPicker
import app.nastolki.prototype.feature.room.catalogVellum
import app.nastolki.prototype.feature.room.LivingRoom
import app.nastolki.prototype.data.catalog.PERSONAL_LIBRARY
import app.nastolki.prototype.feature.profile.CloudHeartbeat
import app.nastolki.prototype.feature.profile.LastShelf
import app.nastolki.prototype.feature.profile.ProfilePanel
import app.nastolki.prototype.feature.profile.sameCode
import app.nastolki.prototype.feature.shelves.LocalShelfMarks
import app.nastolki.prototype.feature.shelves.shelfMarks
import kotlinx.coroutines.flow.first
import app.nastolki.prototype.feature.room.RoomCamera
import app.nastolki.prototype.feature.filters.roomOwners
import app.nastolki.prototype.ui.RoomPaper
import app.nastolki.prototype.feature.filters.TableFilterTray
import app.nastolki.prototype.feature.filters.TableFilters
import app.nastolki.prototype.feature.filters.chooseRoomGame
import app.nastolki.prototype.data.catalog.exportLibrary
import app.nastolki.prototype.feature.filters.filtersSaver
import app.nastolki.prototype.feature.card.gameFieldsSaver
import app.nastolki.prototype.data.catalog.normalizeTitle
import app.nastolki.prototype.feature.shelves.shelfRows
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.nastolki.prototype.data.cloud.scheduleCatalogCloudPush
import app.nastolki.prototype.feature.tools.PlayRoom
import app.nastolki.prototype.data.lookup.DeferredBarcodeStore
import app.nastolki.prototype.data.lookup.LookupDraft
import app.nastolki.prototype.data.lookup.LookupMode
import app.nastolki.prototype.feature.lookup.LookupSheetContent
import org.json.JSONArray
import app.nastolki.prototype.feature.news.WhatsNewOnce
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocalCatalog(store: CatalogStore, invite: String? = null, onInviteSeen: () -> Unit = {}) {
    var viewId by rememberSaveable { mutableStateOf(PERSONAL_LIBRARY) }
    var shelfRestored by rememberSaveable { mutableStateOf(false) }
    var profileInvite by rememberSaveable { mutableStateOf<String?>(null) }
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
    val profile by remember(store) { store.profileFlow() }.collectAsState(CatalogProfileState())
    val circles by remember(store) { store.circlesFlow() }.collectAsState(emptyList())
    val ownGames by remember(store) { store.observe() }.collectAsState(emptyList())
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
    CloudHeartbeat(store, profile)
    LastShelf(store, viewId, shelfRestored) { id -> if (id != null && viewId == PERSONAL_LIBRARY) viewId = id; shelfRestored = true }
    // Invitation link (…/#join=CODE): a library I am already in just opens; otherwise the folder opens on «Войти по коду».
    LaunchedEffect(invite) {
        val code = invite ?: return@LaunchedEffect
        val known = store.circlesFlow().first().firstOrNull { it.joined && !it.gone && sameCode(it.code, code) }
        if (known != null) viewId = known.id else { profileInvite = code; panel = "profile" }
        onInviteSeen()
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
    val enrichment = rememberCatalogEnrichment(store, life, profile.accountId, viewId, editorOpen,
        ownGames, ownIds, local) { writeSequence++ }
    val pool = enrichment.pool
    val owners = remember(pool, circle?.id, profile.accountId) { if (circle == null) emptyList() else roomOwners(pool, profile.accountId) }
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
        sound = sound,
        library = {
            Scaffold(snackbarHost = { SnackbarHost(toast) { PaperToast(it.visuals.message) } }, contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                Box(Modifier.fillMaxSize()) {
                    val marks = remember(pool, circle?.id, profile.accountId, ownIds) { shelfMarks(pool, circle != null, profile.accountId, ownIds) }
                    CompositionLocalProvider(LocalShelfMarks provides marks) { BoxColorProvider(pool) {
                        LivingRoom(
                            pool, matching, filters, local == null && !readError, readError, false,
                            selectedId, rollId, searchOpen, query, sound, shelf,
                            onQuery = { query = it }, onSearch = { if (searchOpen) closeSearch() else searchOpen = true },
                            onSelect = ::open, onClose = { selectedId = null }, onIndex = { showIndex = true },
                            onAdd = { panel = "add" }, onInfo = { infoOpen = true }, onEdit = ::edit,
                            onPlay = { playId = it.id; selectedId = null; panel = "tools" }, onPlayed = ::togglePlayed,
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
                            onReset = { filters = TableFilters() }, onRetry = { readRetry++ },
                            shelfName = circle?.name ?: "Мои игры", ownIds = ownIds, owners = owners,
                            onRefreshMedal = ::refresh, onShelves = { panel = "shelves" }, onProfile = { panel = "profile" }, onTools = { playId = null; panel = "tools" },
                            contentPadding = padding, profileName = profile.name.takeIf { profile.signedIn },
                        )
                    } }
                    if (panel == null && selectedId == null && rollId == null && !searchOpen && q.isBlank() && filters.isEmpty)
                        EnrichmentHint(enrichment.offers.size, padding) { enrichment.clearError(); panel = "suggestions" }
                    openFilter?.let { kind ->
                        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                            TableFilterTray(kind, filters, tags, pool, { filters = it }, { openFilter = null }, owners)
                        }
                    }
                }
            }
        },
        tools = { onCaseBounds ->
            PlayRoom(games = pool, startGame = pool.firstOrNull { it.id == playId },
                active = panel == "tools", onCaseBounds = onCaseBounds, circleId = circle?.id,
                room = store.journalRoom, onReturn = { panel = null })
        },
    )
    if (showIndex) RoomPaper("Картотека", { showIndex = false }) {
        CatalogIndex(matching, pool.size, matching.size != pool.size, index, ::open,
            { filters = TableFilters(); query = "" }, Modifier.fillMaxSize())
    }
    when (panel) {
        "add" -> CatalogAddPicker({ panel = null }) { target ->
            if (target == "manual") { panel = null; edit(null) } else panel = target
        }
        "import", "file" -> ImportPanel(panel == "file", ownGames, { panel = null }, store::importLibrary) {
            panel = null
            viewId = PERSONAL_LIBRARY
            writeSequence++
            enrichment.afterImport()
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
                                enrichment.afterImport()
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
        "suggestions" -> EnrichmentSheet(enrichment.offers, enrichment.busy, enrichment.error, { panel = null },
            enrichment.apply, enrichment.skip)
        "shelves" -> CatalogShelfPicker(viewId, ownGames.size, circles, profile.signedIn,
            close = { panel = null }, choose = { viewId = it; panel = null }, profile = { panel = "profile" })
        "profile" -> ProfilePanel(store.cloud, profile, circles, ownGames.size, sound, onSound = {
            sound = !sound
            roomPrefs.edit().putBoolean("sound", sound).apply()
        }, onExport = { export.launch("nastolki.json") }, close = { panel = null; profileInvite = null },
            onView = { viewId = it; panel = null; profileInvite = null }, invite = profileInvite)
        null -> Unit
        else -> Unit
    }

    if (editorOpen) MaterialTheme(colorScheme = catalogVellum) {
        CatalogForm(draft, { draft = it; message = null }, editorId != null, writeBusy, message,
            onCancel = { editorOpen = false }, onSave = ::save, onDelete = if (editorId != null) ({
                // The form's own two-tap «Убрать из библиотеки» already asked (PWA .del); no system dialog.
                pendingDeleteId = editorId
                editorOpen = false
            }) else null)
    }

    if (infoOpen && selected != null) CatalogNote(selected.fields().note) { infoOpen = false }
    WhatsNewOnce(local != null && panel == null && selectedId == null && rollId == null && !searchOpen && !showIndex &&
        !infoOpen && !editorOpen && openFilter == null && pendingDeleteId == null, ownGames.isNotEmpty() || profile.signedIn)
    LaunchedEffect(pendingDelete) {
        val gone = pendingDelete ?: return@LaunchedEffect
        if (writeBusy) return@LaunchedEffect
        writeBusy = true
        try {
            store.delete(gone.id)
            writeSequence++
            if (selectedId == gone.id) selectedId = null
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { toast.showSnackbar("Не удалось удалить игру.") }
        finally { pendingDeleteId = null; writeBusy = false }
    }
}

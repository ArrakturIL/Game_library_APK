package app.nastolki.prototype.feature.lookup

import app.nastolki.prototype.data.lookup.BarcodeResolution
import app.nastolki.prototype.data.lookup.DeferredBarcodeStore
import app.nastolki.prototype.data.lookup.LookupClient
import app.nastolki.prototype.data.lookup.LookupDraft
import app.nastolki.prototype.data.lookup.LookupFailure
import app.nastolki.prototype.data.lookup.LookupHit
import app.nastolki.prototype.data.lookup.LookupMode
import app.nastolki.prototype.data.lookup.LookupShelfIndex
import app.nastolki.prototype.data.lookup.ScanAdmission
import app.nastolki.prototype.data.lookup.canonicalLookupBarcode
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.view.HapticFeedbackConstants

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.GameFields
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class LookupView { BARCODE, SEARCH, COLLECTION }
private data class BatchEntry(val code: String, val status: String, val title: String? = null)

/** The caller supplies the parchment dialog and confirmation/storage actions. This content never writes collections. */
@Composable
internal fun LookupSheetContent(
    mode: LookupMode,
    existing: List<GameDocument>,
    onDraft: (LookupDraft) -> Unit,
    onCollection: (List<LookupDraft>) -> Unit,
    onExisting: (GameDocument, String?, String?) -> Unit,
    modifier: Modifier = Modifier,
    client: LookupClient = remember { LookupClient() },
    camera: (@Composable ((String) -> Unit) -> Unit)? = { onCode -> NativeLookupCamera(onCode) },
    onBatchAdd: (suspend (LookupDraft) -> Unit)? = null,
    onBatchExisting: (suspend (GameDocument, String, String?) -> Unit)? = null,
) {
    var view by rememberSaveable(mode) { mutableStateOf(LookupView.valueOf(mode.name)) }
    var typedCode by rememberSaveable(mode) { mutableStateOf("") }
    var carryCode by rememberSaveable(mode) { mutableStateOf<String?>(null) }
    var query by rememberSaveable(mode) { mutableStateOf("") }
    var nick by rememberSaveable(mode) { mutableStateOf("") }
    var hits by remember(mode) { mutableStateOf<List<LookupHit>?>(null) }
    var loadedCollection by remember(mode) { mutableStateOf<List<LookupDraft>?>(null) }
    var resolution by remember(mode) { mutableStateOf<BarcodeResolution?>(null) }
    var notice by remember(mode) { mutableStateOf<String?>(null) }
    var working by remember(mode) { mutableStateOf<String?>(null) }
    var searchFailure by remember(mode) { mutableStateOf<LookupFailure?>(null) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val androidView = LocalView.current
    val deferredStore = remember(context) { DeferredBarcodeStore(context) }
    var deferred by remember(deferredStore) { mutableStateOf(deferredStore.read()) }
    val admission = remember(mode) { ScanAdmission() }
    val batchChannel = remember(mode) { Channel<String>(capacity = 12) }
    val currentShelf by rememberUpdatedState(existing)
    val currentBatchAdd by rememberUpdatedState(onBatchAdd)
    val currentBatchExisting by rememberUpdatedState(onBatchExisting)
    var batchMode by rememberSaveable(mode) { mutableStateOf(false) }
    var outstanding by remember(mode) { mutableIntStateOf(0) }
    var scanned by remember(mode) { mutableIntStateOf(0) }
    var placed by remember(mode) { mutableIntStateOf(0) }
    var batchLog by remember(mode) { mutableStateOf<List<BatchEntry>>(emptyList()) }
    val batchAvailable = onBatchAdd != null && onBatchExisting != null
    val tone = remember(mode) { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 28) }.getOrNull() }
    DisposableEffect(tone, batchChannel) { onDispose { tone?.release(); batchChannel.close() } }
    val uri = LocalUriHandler.current
    val shelf = remember(existing) { LookupShelfIndex(existing) }

    suspend fun <T> request(work: suspend () -> T): T? = try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (e: LookupFailure) {
        notice = e.message
        null
    } finally {
        working = null
    }

    fun replaceLog(code: String, status: String, title: String? = null) {
        batchLog = batchLog.map { if (it.code == code) BatchEntry(code, status, title) else it }
    }

    LaunchedEffect(batchChannel, client, deferredStore) {
        for (code in batchChannel) {
            var name: String? = null
            try {
                val result = client.resolveBarcode(code, currentShelf)
                val add = currentBatchAdd
                val attach = currentBatchExisting
                when {
                    result is BarcodeResolution.Existing && attach != null -> {
                        name = result.game.title
                        attach(result.game, result.barcode, result.cover)
                        deferred = deferredStore.remove(code)
                        replaceLog(code, "уже на полке", name)
                    }
                    result is BarcodeResolution.Found && result.sure && add != null -> {
                        name = result.draft.fields.title
                        add(result.draft)
                        deferred = deferredStore.remove(code)
                        placed++
                        replaceLog(code, "на полке ✓", name)
                    }
                    else -> {
                        name = when (result) {
                            is BarcodeResolution.Found -> result.draft.fields.title
                            is BarcodeResolution.Similar -> result.draft.fields.title
                            is BarcodeResolution.Name -> result.title
                            is BarcodeResolution.Existing -> result.game.title
                            is BarcodeResolution.Missing -> null
                        }
                        deferred = deferredStore.defer(code, name, System.currentTimeMillis())
                        replaceLog(code, "разобрать потом", name)
                    }
                }
            } catch (e: CancellationException) {
                deferredStore.defer(code, name, System.currentTimeMillis())
                throw e
            } catch (_: Exception) {
                deferred = deferredStore.defer(code, name, System.currentTimeMillis())
                replaceLog(code, "разобрать потом", name)
            } finally {
                admission.completeBatch()
                outstanding--
            }
        }
    }

    fun submitBarcode(value: String, fromCamera: Boolean = false) {
        if (working != null) return
        val valid = canonicalLookupBarcode(value)
        if (valid == null) {
            if (!fromCamera) notice = "Введи от 8 до 14 цифр штрихкода."
            return
        }
        val batch = batchMode && batchAvailable
        val code = admission.admit(valid, SystemClock.elapsedRealtime(), batch, manual = !fromCamera) ?: return
        if (fromCamera) {
            tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 95)
            androidView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else focus.clearFocus()
        notice = null
        if (batch) {
            // Keep queued scans across closing the sheet before the HTTP lookup completes.
            deferredStore.defer(code, null, System.currentTimeMillis())
            if (!batchChannel.trySend(code).isSuccess) {
                admission.completeBatch()
                deferred = deferredStore.defer(code, null, System.currentTimeMillis())
                return
            }
            typedCode = ""
            outstanding++
            scanned++
            batchLog = (listOf(BatchEntry(code, "ищу…")) + batchLog).take(40)
            return
        }
        carryCode = code
        resolution = null
        working = "Ищу игру…"
        scope.launch {
            try { resolution = request { client.resolveBarcode(code, existing) } }
            finally { admission.completeSingle() }
        }
    }

    fun openSearch(name: String? = null) {
        notice = null
        query = name.orEmpty()
        hits = null
        view = LookupView.SEARCH
    }

    fun manual() = onDraft(LookupDraft(
        GameFields(title = query.trim(), barcodes = carryCode ?: canonicalLookupBarcode(typedCode).orEmpty()),
        source = if (carryCode != null || canonicalLookupBarcode(typedCode) != null) "barcode" else "manual",
    ))

    fun loadCollection() {
        if (working != null || nick.isBlank()) return
        focus.clearFocus()
        notice = null
        working = "Спрашиваю BGG…"
        scope.launch {
            loadedCollection = request { client.collection(nick, stage = { working = it }) }
            if (loadedCollection?.isEmpty() == true) {
                loadedCollection = null
                notice = "В коллекции нет игр с отметкой «Own». Проверь ник и доступ к коллекции."
            }
        }
    }

    LaunchedEffect(query, view, client) {
        hits = null
        searchFailure = null
        if (view != LookupView.SEARCH || query.trim().length < 2) return@LaunchedEffect
        delay(450)
        try { hits = client.search(query) }
        catch (e: CancellationException) { throw e }
        catch (e: LookupFailure) { searchFailure = e }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        when (view) {
            LookupView.BARCODE -> {
                if (batchAvailable) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!batchMode, { batchMode = false }, label = { Text("Одна игра") }, enabled = outstanding == 0)
                    FilterChip(batchMode, { batchMode = true; resolution = null; carryCode = null }, label = { Text("Подряд") }, enabled = working == null)
                }
                if (camera != null && (batchMode || resolution == null && working == null)) camera { submitBarcode(it, fromCamera = true) }
                else if (camera == null) Text("Можно ввести цифры с коробки.")
                if (camera != null && resolution != null && !batchMode) {
                    TextButton({ resolution = null; typedCode = ""; carryCode = null }) { Text("Сканировать ещё") }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        typedCode, { if (it.length <= 23 && it.all { c -> c.isWhitespace() || c in '0'..'9' }) typedCode = it },
                        Modifier.weight(1f), label = { Text("Цифры штрихкода") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitBarcode(typedCode) }),
                    )
                    Button({ submitBarcode(typedCode) }, enabled = working == null && canonicalLookupBarcode(typedCode) != null) { Text("Найти") }
                }
                when (val found = resolution) {
                    is BarcodeResolution.Existing -> {
                        Text("Уже на полке: «${found.game.title}».")
                        Button({ onExisting(found.game, found.barcode, found.cover) }) { Text("Открыть игру") }
                    }
                    is BarcodeResolution.Found -> {
                        Text(if (found.sure) "Нашёл: «${found.draft.fields.title}»." else "Возможно, это «${found.draft.fields.title}». Это она?")
                        Button({ onDraft(found.draft) }) { Text("Открыть форму игры") }
                        TextButton({ openSearch(found.draft.fields.title) }) { Text("Искать по названию") }
                    }
                    is BarcodeResolution.Similar -> {
                        Text("На полке есть похожая «${found.game.title}». Это она?")
                        Button({ onExisting(found.game, found.barcode, found.draft.fields.coverUrl.ifBlank { null }) }) { Text("Да, привязать код") }
                        TextButton({ onDraft(found.draft) }) { Text("Нет, открыть новую форму") }
                    }
                    is BarcodeResolution.Name -> {
                        Text("По коду нашлось только название: «${found.title}».")
                        Button({ openSearch(found.title) }) { Text("Искать по названию") }
                    }
                    is BarcodeResolution.Missing -> Text("По этому штрихкоду игра не нашлась.")
                    null -> Unit
                }
                TextButton(::manual, enabled = working == null && outstanding == 0) { Text("Ввести вручную") }
                if (batchLog.isNotEmpty()) {
                    Text("За этот заход: $scanned. На полки встало: $placed.")
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 110.dp)) {
                        items(batchLog, key = { it.code }) { row ->
                            LookupRow(row.title ?: row.code, row.status)
                        }
                    }
                }
                if (deferred.isNotEmpty()) {
                    Text("Разобрать потом: ${deferred.size}")
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 110.dp)) {
                        items(deferred, key = { it.code }) { row ->
                            LookupRow(row.title ?: "Неизвестная коробка", row.code, enabled = outstanding == 0) {
                                batchMode = false
                                carryCode = row.code
                                openSearch(row.title)
                            }
                        }
                    }
                }
            }

            LookupView.SEARCH -> {
                OutlinedTextField(
                    query, { query = it.take(240); notice = null }, Modifier.fillMaxWidth(), label = {
                        Text(carryCode?.let { "Название · код $it" } ?: "Название")
                    }, placeholder = { Text("Каркассон или Carcassonne") },
                    singleLine = true, enabled = working == null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                )
                val problem = searchFailure
                val found = hits
                when {
                    problem?.serviceOff == true -> {
                        Text("Поиск в BoardGameGeek пока не подключён.")
                        Button({
                            working = "Заполняю…"
                            scope.launch { request { client.fillByTitle(query, carryCode) }?.let(onDraft) }
                        }, enabled = working == null && query.trim().length >= 2) { Text("Заполнить по названию") }
                    }
                    problem != null -> Text(problem.message ?: "Не получилось найти игру.", color = MaterialTheme.colorScheme.error)
                    query.trim().length < 2 -> Text("Русские издания часто проще найти по английскому названию.")
                    found == null -> Text("Ищу…")
                    found.isEmpty() -> Text("Ничего не нашлось. Попробуй по-английски или введи вручную.")
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                        items(found, key = { it.id }) { hit ->
                            val have = shelf.find(hit.name, hit.id)
                            LookupRow(hit.name, listOfNotNull(hit.year?.toString(), if (hit.expansion) "дополнение" else null,
                                if (have == null) null else if (carryCode != null) "на полке: привязать код" else "уже на полке").joinToString(" · "),
                                enabled = working == null) {
                                if (have != null) onExisting(have, carryCode, null)
                                else {
                                    working = "Загружаю…"
                                    notice = null
                                    focus.clearFocus()
                                    scope.launch { request { client.searchDraft(hit, carryCode) }?.let(onDraft) }
                                }
                            }
                        }
                    }
                }
                TextButton(::manual, enabled = working == null) { Text("Нет в списке: ввести вручную") }
            }

            LookupView.COLLECTION -> {
                val found = loadedCollection
                if (found == null) {
                    Text("Заберу игры, отмеченные «есть у меня» на BoardGameGeek. Дополнения не беру.")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            nick, { nick = it.take(120); notice = null }, Modifier.weight(1f), label = { Text("Ник на BGG") },
                            singleLine = true, enabled = working == null,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { loadCollection() }),
                        )
                        Button(::loadCollection, enabled = nick.isNotBlank() && working == null) { Text("Забрать") }
                    }
                } else {
                    val duplicates = remember(found, shelf) { found.filter { shelf.find(it.fields.title, it.bggId, it.alternateTitles) != null }.toSet() }
                    val fresh = found.filterNot { it in duplicates }
                    Text("Игр у ${nick.trim()}: ${found.size}. Уже на полках: ${duplicates.size}.")
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                        items(found, key = { it.bggId ?: it.fields.title }) { game ->
                            LookupRow(game.fields.title, if (game in duplicates) "уже есть" else game.fields.year)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({ loadedCollection = null }) { Text("Другой ник") }
                        Button({ onCollection(fresh) }, enabled = fresh.isNotEmpty()) { Text("На полки (${fresh.size})") }
                    }
                }
            }
        }
        working?.let { Text(it) }
        notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Image(
            painterResource(R.drawable.bgg_lookup_credit), contentDescription = "Powered by BGG",
            modifier = Modifier.size(width = 152.dp, height = 48.dp).align(Alignment.CenterHorizontally).clickable {
                runCatching { uri.openUri("https://boardgamegeek.com") }
            },
        )
    }
}

@Composable
private fun LookupRow(title: String, description: String, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    val action = if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, onClick = onClick)
    Column(Modifier.fillMaxWidth().then(action).padding(vertical = 9.dp, horizontal = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (description.isNotBlank()) Text(description, style = MaterialTheme.typography.bodySmall)
    }
}

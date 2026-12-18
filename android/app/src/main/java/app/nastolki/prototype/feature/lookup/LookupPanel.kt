package app.nastolki.prototype.feature.lookup

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import app.nastolki.prototype.data.catalog.CatalogStore
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.LibraryImportPlan
import app.nastolki.prototype.data.lookup.LookupDraft
import app.nastolki.prototype.data.lookup.LookupMode
import app.nastolki.prototype.ui.RoomPaper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray

/** «Добавить» → штрихкод, поиск BGG по названию или коллекция BGG по нику: один лист бумаги на всё. */
@Composable
internal fun LookupPanel(
    panel: String, store: CatalogStore, ownGames: List<GameDocument>, close: () -> Unit,
    onDraft: (LookupDraft) -> Unit, onImported: (LibraryImportPlan) -> Unit, onOpen: (GameDocument) -> Unit,
    onWritten: () -> Unit, onError: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val mode = when (panel) { "scan" -> LookupMode.BARCODE; "collection" -> LookupMode.COLLECTION; else -> LookupMode.SEARCH }
    RoomPaper(when (mode) {
        LookupMode.BARCODE -> "Штрихкод"
        LookupMode.COLLECTION -> "Коллекция с BGG"
        LookupMode.SEARCH -> "Найти по названию"
    }, close) {
        LookupSheetContent(
            mode, ownGames,
            onDraft = onDraft,
            onCollection = { found ->
                scope.launch {
                    try { onImported(store.importLibrary(JSONArray(found.map { it.toImportObject() }).toString())) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { onError("Не удалось добавить коллекцию BGG") }
                }
            },
            onExisting = { game, newCode, cover ->
                scope.launch {
                    val f = game.fields()
                    val codes = (f.barcodes.split(',').map(String::trim).filter(String::isNotEmpty) + listOfNotNull(newCode)).distinct()
                    try {
                        if (newCode != null || (cover != null && f.coverUrl.isBlank())) {
                            store.save(game.id, f.copy(barcodes = codes.joinToString(", "), coverUrl = f.coverUrl.ifBlank { cover.orEmpty() }))
                            onWritten()
                        }
                        onOpen(game)
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { onError("Не удалось обновить игру") }
                }
            }, modifier = Modifier.fillMaxSize(),
            onBatchAdd = { found ->
                store.acceptScanned(found.toGameDocument(System.currentTimeMillis()))
                onWritten()
            },
            onBatchExisting = { game, code, cover ->
                val current = store.ownSnapshot().firstOrNull { it.id == game.id }
                    ?: throw IllegalArgumentException("Игра больше не в каталоге")
                val f = current.fields()
                val codes = (f.barcodes.split(',').map(String::trim).filter(String::isNotEmpty) + code).distinct()
                store.save(current.id, f.copy(barcodes = codes.joinToString(", "), coverUrl = f.coverUrl.ifBlank { cover.orEmpty() }))
                onWritten()
            },
        )
    }
}

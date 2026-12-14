package app.nastolki.prototype.feature.lookup

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.nastolki.prototype.data.catalog.CatalogStore
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.lookup.EnrichmentCache
import app.nastolki.prototype.data.lookup.EnrichmentOffer
import app.nastolki.prototype.data.lookup.LookupClient
import app.nastolki.prototype.data.lookup.LookupFailure
import app.nastolki.prototype.data.lookup.checkEnrichmentOffers
import app.nastolki.prototype.data.lookup.coverWork
import app.nastolki.prototype.data.lookup.coverUrlForRecheck
import app.nastolki.prototype.data.lookup.current
import app.nastolki.prototype.data.lookup.withCachedCover
import app.nastolki.prototype.data.covers.catalogCover
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class CatalogEnrichment(
    val pool: List<GameDocument>, val offers: List<EnrichmentOffer>, val busy: Boolean, val error: String?,
    val apply: (List<EnrichmentOffer>) -> Unit, val skip: (EnrichmentOffer) -> Unit,
    val afterImport: () -> Unit, val clearError: () -> Unit,
)

@Composable
internal fun rememberCatalogEnrichment(
    store: CatalogStore, life: Lifecycle, account: String?, viewId: String, editorOpen: Boolean,
    ownGames: List<GameDocument>, ownIds: Set<String>, visible: List<GameDocument>?, onWrite: () -> Unit,
): CatalogEnrichment {
    val context = LocalContext.current
    val enrichment = remember(context, account) { EnrichmentCache(context.applicationContext, account) }
    val lookup = remember { LookupClient() }
    var enrichRead by remember(enrichment) { mutableIntStateOf(0) }
    var enrichImport by remember { mutableIntStateOf(0) }
    var enrichError by remember(enrichment) { mutableStateOf<String?>(null) }
    var writeBusy by remember(enrichment) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val offerList = remember(enrichRead, enrichment, ownGames) {
        val byId = ownGames.associateBy(GameDocument::id)
        enrichment.offers().mapNotNull { offer -> byId[offer.id]?.let(offer::current) }
    }
    val pool = remember(visible, enrichment, ownIds, enrichRead) {
        visible.orEmpty().map { g -> if (g.id in ownIds) g else g.withCachedCover(enrichment.seen(g)) }
    }
    val currentPool by rememberUpdatedState(pool)
    val editorActive by rememberUpdatedState(editorOpen)
    val enrichmentReady = ownGames.isNotEmpty() || visible?.isNotEmpty() == true
    fun networkAvailable(): Boolean = context.getSystemService(ConnectivityManager::class.java)?.let { network ->
        network.getNetworkCapabilities(network.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    } == true
    suspend fun imageLoads(url: String): Boolean =
        withContext(Dispatchers.IO) { catalogCover(context.applicationContext, url) != null }

    LaunchedEffect(store, enrichment, viewId, enrichmentReady, enrichImport, life) {
        if (!enrichmentReady) return@LaunchedEffect
        life.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                delay(4_000)
                if (editorActive || !networkAvailable()) return@repeatOnLifecycle
                searchCovers(store, account, lookup, enrichment, { currentPool }, { editorActive }, ::imageLoads, onWrite) {
                    enrichRead++
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { /* The catalog is usable without automatic covers. */ }
        }
    }
    val hasOwnGames = ownGames.isNotEmpty()
    LaunchedEffect(store, enrichment, hasOwnGames, enrichImport, life) {
        if (!hasOwnGames) return@LaunchedEffect
        life.repeatOnLifecycle(Lifecycle.State.STARTED) {
            delay(5_000)
            if (!networkAvailable()) return@repeatOnLifecycle
            try {
                checkEnrichmentOffers(store.enrichmentSnapshot(account), lookup, enrichment, ::imageLoads, System.currentTimeMillis())
                enrichRead++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { /* Suggestions must not interrupt the catalog. */ }
        }
    }

    fun reset() {
        enrichment.afterImport()
        enrichImport++
    }

    fun applyOffers(offers: List<EnrichmentOffer>) {
        if (writeBusy) return
        writeBusy = true
        enrichError = null
        scope.launch {
            try {
                for (offer in offers) {
                    if (store.acceptEnrichment(account, offer)) onWrite()
                    enrichment.remove(offer, dismiss = false)
                    enrichRead++
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                enrichError = "Не удалось применить подсказку. Можно попробовать ещё раз."
            } finally {
                writeBusy = false
            }
        }
    }
    return CatalogEnrichment(pool, offerList, writeBusy, enrichError, ::applyOffers, { offer ->
        enrichment.remove(offer, dismiss = true)
        enrichRead++
    }, ::reset, { enrichError = null })
}


private suspend fun searchCovers(
    store: CatalogStore, account: String?, lookup: LookupClient, enrichment: EnrichmentCache,
    visible: () -> List<GameDocument>, editorActive: () -> Boolean, imageLoads: suspend (String) -> Boolean,
    onWrite: () -> Unit, onSeen: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val mine = store.enrichmentSnapshot(account)
    val own = mine.mapTo(hashSetOf(), GameDocument::id)
    val others = visible().filter { it.id !in own && it.fields().coverUrl.isBlank() && enrichment.seen(it) == null }
    val batch = coverWork(mine + others, enrichment.tried(), now)
    if (batch.isEmpty() || !enrichment.due("coverBatch", 30 * 60_000L, now)) return
    enrichment.markBatch("coverBatch", now)
    for (g in batch) {
        if (editorActive()) break
        val candidate = try { lookup.coverFor(g) } catch (_: LookupFailure) { break }
        val replacement = g.coverUrlForRecheck()
        if (candidate != null && (replacement == null ||
                (replacement != candidate.url && candidate.presentation == "flat")) && imageLoads(candidate.url)
        ) {
            currentCoroutineContext().ensureActive()
            if (g.id in own) {
                if (store.acceptAutomaticCover(account, g, candidate)) onWrite()
            } else if (visible().any { it.id == g.id && it.title == g.title && it.fields().coverUrl.isBlank() }) {
                enrichment.rememberSeen(g, candidate.url)
                onSeen()
            }
        }
        currentCoroutineContext().ensureActive()
        enrichment.markCover(g, System.currentTimeMillis())
    }
}

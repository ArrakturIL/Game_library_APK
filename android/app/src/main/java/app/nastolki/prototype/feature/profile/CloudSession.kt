package app.nastolki.prototype.feature.profile

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.nastolki.prototype.data.catalog.CatalogCircleState
import app.nastolki.prototype.data.catalog.CatalogProfileState
import app.nastolki.prototype.data.catalog.CatalogStore
import app.nastolki.prototype.data.catalog.PERSONAL_LIBRARY
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The background pulse of useSync.ts: on opening (if the last sync is older than a minute), every five minutes,
 * and once when the internet comes back. A flicker of the network does not make a burst: the return waits a
 * couple of seconds and a new loss cancels it; syncAll itself queues behind the engine's single lock.
 */
@Composable
internal fun CloudHeartbeat(store: CatalogStore, profile: CatalogProfileState) {
    val life = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current.applicationContext
    val syncedAt by rememberUpdatedState(profile.syncedAt)
    LaunchedEffect(profile.signedIn, life) {
        if (!profile.signedIn) return@LaunchedEffect
        suspend fun pulse() {
            try { store.cloud.syncAll() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
        life.repeatOnLifecycle(Lifecycle.State.STARTED) {
            coroutineScope {
                launch { networkReturns(context).collectLatest { delay(NETWORK_SETTLE_MS); pulse() } }
                if (System.currentTimeMillis() - (syncedAt ?: 0L) >= 60_000L) pulse()
                while (true) {
                    delay(300_000)
                    pulse()
                }
            }
        }
    }
}

internal const val NETWORK_SETTLE_MS = 2_000L

/** One event each time the default network comes back after it was lost; nothing on registration. */
internal fun networkReturns(context: Context): Flow<Unit> = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: run { close(); return@callbackFlow }
    val callback = object : ConnectivityManager.NetworkCallback() {
        private var lost = manager.activeNetwork == null
        override fun onLost(network: Network) { lost = true }
        override fun onAvailable(network: Network) {
            if (lost) { lost = false; trySend(Unit) }
        }
    }
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}

/**
 * The last shelf, like localStorage `nastolki:view` in the PWA: remembered per profile, restored after a full
 * restart only if that library is still joined; otherwise «Мои игры». [current] is written once restored.
 */
@Composable
internal fun LastShelf(store: CatalogStore, current: String, restored: Boolean, onRestore: (String?) -> Unit) {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(store) {
        if (restored) return@LaunchedEffect
        val prefs = context.getSharedPreferences(SHELF_PREFS, Context.MODE_PRIVATE)
        val account = store.profileFlow().first().accountId
        val circles = store.circlesFlow().first()
        onRestore(restoreShelf(prefs.getString(SHELF_KEY, null), account, circles))
    }
    LaunchedEffect(current, restored) {
        if (!restored) return@LaunchedEffect
        val account = store.profileFlow().first().accountId
        context.getSharedPreferences(SHELF_PREFS, Context.MODE_PRIVATE).edit()
            .putString(SHELF_KEY, rememberShelf(account, current)).apply()
    }
}

private const val SHELF_PREFS = "room_shelf"
private const val SHELF_KEY = "last"

internal fun rememberShelf(account: String?, viewId: String): String = "${account.orEmpty()}|$viewId"

/** The saved shelf if it belongs to this profile and is still a joined library; null means «Мои игры». */
internal fun restoreShelf(saved: String?, account: String?, circles: List<CatalogCircleState>): String? {
    val who = saved?.substringBefore('|', "") ?: return null
    val id = saved.substringAfter('|', "")
    if (id.isEmpty() || id == PERSONAL_LIBRARY || who != account.orEmpty()) return null
    return id.takeIf { circles.any { it.id == id && it.joined && !it.gone } }
}

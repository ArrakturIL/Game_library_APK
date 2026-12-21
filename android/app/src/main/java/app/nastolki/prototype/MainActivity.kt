package app.nastolki.prototype

import app.nastolki.prototype.feature.room.home3d.HomeFilm
import androidx.compose.runtime.CompositionLocalProvider
import app.nastolki.prototype.ui.LocalRoomSfx
import app.nastolki.prototype.ui.rememberRoomSfx

import android.content.pm.ApplicationInfo
import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import app.nastolki.prototype.data.catalog.CatalogStore
import app.nastolki.prototype.feature.room.case3d.CaseFilm

import app.nastolki.prototype.ui.roomTypography

class MainActivity : ComponentActivity() {
    /** Code from an invitation link (https://…/#join=CODE), cold start or a tap while the app is open. */
    private var invite by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val debug = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        CaseFilm.on = debug && intent.getBooleanExtra("case_film", false)
        HomeFilm.on = debug && intent.getBooleanExtra("home_film", false)
        HomeFilm.still = if (HomeFilm.on) intent.getIntExtra("home_pose", -1) else -1
        val emulator = Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish"
        HomeFilm.cardsContactProbe = if (HomeFilm.on && emulator && HomeFilm.still in 0..3 &&
            intent.hasExtra("home_cards_contact")) intent.getBooleanExtra("home_cards_contact", true) else null
        if (savedInstanceState == null) invite = inviteOf(intent)
        val catalog = CatalogStore.open(applicationContext)
        setContent {
            MaterialTheme(
                typography = roomTypography,
                colorScheme = darkColorScheme(
                    primary = Color(0xFFE8C380),
                    onPrimary = Color(0xFF321D0B),
                    background = Color(0xFF1B241E),
                    surface = Color(0xFF222F27),
                    onSurface = Color(0xFFF1E8D8),
                ),
            ) {
                // One sound pool for the whole room instead of one per screen.
                val sounds = rememberRoomSfx()
                CompositionLocalProvider(LocalRoomSfx provides sounds) { LocalCatalog(catalog, invite) { invite = null } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        inviteOf(intent)?.let { invite = it }
    }
}

internal fun inviteOf(intent: Intent?): String? = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString?.let(::inviteCode)

/** The code of «…/#join=ABCDE-FGHJK» (the link from «Поделиться»), or null for any other link to the site. */
internal fun inviteCode(link: String): String? =
    Regex("[#&?]join=([A-Za-z0-9-]+)").find(link)?.groupValues?.get(1)?.filter(Char::isLetterOrDigit)?.uppercase()
        ?.takeIf { it.length == 10 }

package app.nastolki.prototype

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import app.nastolki.prototype.catalog.CatalogStore
import app.nastolki.prototype.catalog.LocalCatalog
import app.nastolki.prototype.room.roomTypography

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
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
                LocalCatalog(catalog)
            }
        }
    }

}

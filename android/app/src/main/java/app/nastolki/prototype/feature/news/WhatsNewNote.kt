package app.nastolki.prototype.feature.news

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.relief.ReliefLight
import app.nastolki.prototype.R
import app.nastolki.prototype.data.news.NewsEntry
import app.nastolki.prototype.data.news.NewsMarks
import app.nastolki.prototype.data.news.markNewsSeen
import app.nastolki.prototype.data.news.unseenNews
import app.nastolki.prototype.ui.PaperBrownButton
import app.nastolki.prototype.ui.RoomArt
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomHandTitle

/** The «seen» mark on this phone (PWA: localStorage nastolki:news-seen). */
internal class NewsPrefs(context: Context) : NewsMarks {
    private val data = context.getSharedPreferences("nastolki-news", Context.MODE_PRIVATE)
    override fun seen(): String? = data.getString("seen", null)
    override fun markSeen(id: String) { data.edit().putString("seen", id).apply() }
}

/** True when this build replaced an earlier install (Obtainium update), false on a fresh install. */
internal fun appWasUpdated(context: Context): Boolean = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    info.lastUpdateTime > info.firstInstallTime
}.getOrDefault(false)

/**
 * «Что нового» (PWA App.tsx): once per phone after a big update, when nothing is open ([idle]) and the shelves are read.
 * A newcomer (no own games and no login, or a fresh install) gets only the mark: everything is new to them anyway.
 */
@Composable
internal fun WhatsNewOnce(idle: Boolean, usedApp: Boolean) {
    val context = LocalContext.current
    var news by remember { mutableStateOf<List<NewsEntry>>(emptyList()) }
    var done by rememberSaveable { mutableStateOf(false) }
    // Native twist: only after a real update (installed earlier than this build), never on a fresh install.
    val updated = remember(context) { appWasUpdated(context) }
    val hadApp by rememberUpdatedState(updated && usedApp)
    LaunchedEffect(idle, done) {
        if (done || !idle) return@LaunchedEffect
        delay(700)
        done = true
        val marks = NewsPrefs(context)
        val fresh = unseenNews(marks, hadApp)
        if (fresh.isEmpty()) markNewsSeen(marks) else news = fresh
    }
    if (news.isNotEmpty()) WhatsNewNote(news) { news = emptyList() }
}

private val noteInk = Color(0xFF3B2410)
private val noteTitle = Color(0xFF26140A)
private val noteMarker = Color(0xFF8A3416)

/**
 * «Что нового» (PWA: src/scene/WhatsNew.tsx, #news in index.css): a parchment note pinned over the cabinet,
 * tilted a degree, with the deep drop shadow; older entries under a thin rule; «Понятно» in dark leather.
 * The veil and «back» close it too, and it marks itself seen as soon as it is shown.
 */
@Composable
internal fun WhatsNewNote(news: List<NewsEntry>, onClose: () -> Unit) = ReliefLight {
    val context = LocalContext.current
    LaunchedEffect(Unit) { markNewsSeen(NewsPrefs(context)) }
    BackHandler(onBack = onClose)
    // sheetIn: from opacity 0, 40px lower and .95, on cubic-bezier(.2,1.2,.4,1) for .3s.
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(300, easing = CubicBezierEasing(.2f, 1.2f, .4f, 1f))) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color(0x99050302))
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Закрыть") { onClose() })
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 24.dp, end = 24.dp, top = 64.dp, bottom = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer {
                    val p = enter.value
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * 40.dp.toPx()
                    scaleX = .95f + .05f * p; scaleY = scaleX
                    rotationZ = -1f
                }.semantics { contentDescription = "Что нового" },
            ) {
                // drop-shadow(0 20px 24px rgba(0,0,0,.7)) taken from the paper's own silhouette.
                Image(painterResource(R.drawable.room_note), null,
                    Modifier.matchParentSize().offset(y = 20.dp).blur(24.dp),
                    contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.tint(Color.Black.copy(alpha = .7f)))
                ReliefArt(Relief.NOTE, Modifier.matchParentSize())
                Column(
                    Modifier.padding(start = 26.dp, end = 26.dp, top = 36.dp, bottom = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(news.first().title, Modifier.fillMaxWidth().padding(bottom = 10.dp), style = paperInk.copy(
                        fontFamily = roomHandTitle, fontSize = 32.sp, lineHeight = 32.sp, color = noteTitle,
                        textAlign = TextAlign.Center, shadow = Shadow(noteTitle.copy(alpha = .8f), blurRadius = .5f),
                    ))
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        news.forEachIndexed { i, entry ->
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp), 1.dp, Color(0x4D7A4A22))
                            entry.items.forEach { NewsItem(it) }
                        }
                    }
                    PaperBrownButton("Понятно", onClose, Modifier.padding(top = 12.dp).widthIn(min = 150.dp))
                }
                // The brass pin pokes 8px above the paper's top edge.
                RoomArt(R.drawable.room_pin, Modifier.align(Alignment.TopCenter).offset(y = (-8).dp).size(30.dp, 34.dp))
            }
        }
    }
}

@Composable
private fun NewsItem(text: String) = Row(Modifier.padding(bottom = 6.dp)) {
    val style = paperInk.copy(color = noteInk, fontSize = 14.5.sp, lineHeight = (14.5 * 1.32).sp)
    Text("•", Modifier.width(18.dp), style = style.copy(color = noteMarker))
    Text(text, Modifier.weight(1f), style = style)
}

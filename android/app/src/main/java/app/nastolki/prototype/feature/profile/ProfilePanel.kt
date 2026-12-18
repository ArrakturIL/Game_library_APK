package app.nastolki.prototype.feature.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nastolki.prototype.R
import app.nastolki.prototype.data.catalog.CatalogCircleState
import app.nastolki.prototype.data.catalog.CatalogProfileState
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import app.nastolki.prototype.ui.Feel
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.RoomCloseButton
import app.nastolki.prototype.ui.Sfx
import app.nastolki.prototype.ui.feel
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.rememberRoomSfx
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomHandTitle
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The leather folder of ProfileSheet.tsx: my page on the left, library cards on the right, tabs and the note below. */
@Composable
internal fun ProfilePanel(
    cloud: CloudSyncEngine, profile: CatalogProfileState, circles: List<CatalogCircleState>, games: Int,
    sound: Boolean, onSound: () -> Unit, onExport: () -> Unit, close: () -> Unit, onView: (String) -> Unit,
    invite: String? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val acts = remember { ProfileActs(scope, ctx) }
    val pager = rememberPagerState(pageCount = { 2 })
    // ProfileSheet.tsx invite: signed in — the right page with «Войти по коду» filled in; not yet — sign-in first.
    LaunchedEffect(invite) {
        if (invite == null) return@LaunchedEffect
        acts.invite = invite
        acts.open(if (profile.signedIn) "join" else "login")
        if (profile.signedIn) pager.scrollToPage(1)
    }
    // A page of the folder turns: paper sound and a light tick, whether swiped or tapped.
    val sounds = rememberRoomSfx()
    val view = LocalView.current
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { sounds.play(Sfx.PAGE, .3f); view.feel(Feel.TICK) }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
            val w = (maxWidth - 8.dp).coerceAtLeast(1.dp)
            val paperHeight = w * (1880f / 1457f)
            val ht = minOf(paperHeight, (maxHeight - 96.dp).coerceAtLeast(1.dp))
            Column(Modifier.width(w), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(ht + 22.dp)) {
                    HorizontalPager(state = pager, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(ht)) { page ->
                        Box(Modifier.fillMaxSize().folderTurn(pager, page).clipToBounds()) {
                            ProfileFolderPage(page, paperHeight, Modifier.matchParentSize())
                            if (page == 0) {
                                FolderPlate(if (profile.signedIn) profile.name.orEmpty() else "Профиль", profile.signedIn,
                                    Modifier.offset(x = w * .304f, y = minOf(paperHeight * .085f, ht * .16f))
                                        .width(w * .404f).height((paperHeight * .067f).coerceAtMost(ht * .16f))) { acts.open("rename") }
                                Column(Modifier.fillMaxSize().padding(start = w * .11f, end = w * .09f,
                                    top = minOf(paperHeight * .185f, ht * .36f), bottom = minOf(paperHeight * .07f, ht * .13f))
                                    .verticalScroll(rememberScrollState())) {
                                    ProfileMePage(acts, cloud, profile, games, sound, onSound, onExport, onView)
                                }
                            } else ProfileCirclesPage(acts, cloud, circles, profile.signedIn, paperHeight, onView)
                        }
                    }
                    RoomCloseButton(close, Modifier.align(Alignment.TopEnd).size(44.dp), label = "Закрыть профиль")
                }
                FolderTabs(pager, circles.size) { scope.launch { pager.animateScrollToPage(it) } }
                FolderNote(acts, circles, profile.signedIn, cloud, onView)
            }
        }
    }
}

/** .fplate: the brass plate with my name, engraved Marck Script; tap = rename (with the pencil mark). */
@Composable
private fun FolderPlate(name: String, signed: Boolean, modifier: Modifier, onRename: () -> Unit) {
    Row(modifier.then(if (signed) Modifier.selectable(false, role = Role.Button, onClick = onRename) else Modifier)
        .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        val size = when { name.length > 16 -> 15.sp; name.length > 11 -> 18.sp; else -> 20.5.sp }
        Text(name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = paperInk.copy(fontFamily = roomHandTitle, fontSize = size, color = Color(0xFF341804), textAlign = TextAlign.Center,
                shadow = Shadow(Color(0xF2FFF4CD), Offset(0f, 2.2f), 0f)))
        if (signed) Text(" ✎", style = paperInk.copy(fontSize = 13.sp, color = Color(0xCC5A2C0A)))
    }
}

@Composable
private fun FolderTabs(pager: PagerState, count: Int, go: (Int) -> Unit) {
    Row(Modifier.padding(top = 10.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        listOf("Я", "Общие библиотеки" + if (count > 0) " · $count" else "").forEachIndexed { index, label ->
            val selected = pager.currentPage == index
            val shape = RoundedCornerShape(18.dp)
            val background = if (selected) listOf(Color(0xFFF2D08A), Color(0xFFC9973F)) else listOf(Color(0xFF3A1C0A), Color(0x33241004))
            Box(Modifier.background(Brush.verticalGradient(background), shape)
                .border(1.dp, if (selected) Color(0xFF8A5A1E) else Color(0x8CC9973F), shape)
                .selectable(selected, role = Role.Tab) { go(index) }
                .heightIn(min = 40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(label, style = paperInk.copy(fontFamily = roomHand, fontSize = 16.sp,
                    color = if (selected) Color(0xFF3B1E06) else Color(0xFFE8C27A),
                    shadow = if (selected) Shadow(Color(0xE6FFF3CD), Offset(0f, 1.5f), 0f) else null))
            }
        }
    }
}

/** .fmsg under the tabs (error, result or the danger hint) and .fmore for libraries beyond three pockets. */
@Composable
private fun FolderNote(acts: ProfileActs, circles: List<CatalogCircleState>, signed: Boolean, cloud: CloudSyncEngine, onView: (String) -> Unit) {
    val text = acts.note ?: acts.hint().ifEmpty { null }
    if (text != null) Text(text, Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
        style = paperInk.copy(fontSize = 13.sp, textAlign = TextAlign.Center,
            color = if (acts.error && acts.note != null) Color(0xFFFF9C80) else Color(0xFFF3D9A4)))
    if (circles.size < FOLDER_SLOTS) return
    FlowRow(Modifier.padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        circles.drop(FOLDER_SLOTS).forEach { c -> PaperButton(c.name, { onView(c.id) }, link = true) }
        if (signed && acts.form != "create" && acts.form != "join") {
            PaperButton("Создать ещё", { acts.open("create") }, link = true)
            PaperButton("Войти по коду", { acts.open("join") }, link = true)
        }
    }
    if (acts.form == "create" || acts.form == "join") Box(Modifier.padding(horizontal = 22.dp, vertical = 6.dp).fillMaxWidth()
        .background(Color(0xEBFFF0CD), RoundedCornerShape(10.dp)).padding(10.dp).heightIn(max = 140.dp)) {
        NewCircleCard(acts, cloud, true, signed, onView)
    }
}

@Composable
private fun ProfileFolderPage(page: Int, paperHeight: Dp, modifier: Modifier) {
    val art = ImageBitmap.imageResource(R.drawable.room_folder)
    val fullHeight = with(LocalDensity.current) { paperHeight.roundToPx().coerceAtLeast(1) }
    Canvas(modifier) {
        val half = art.width / 2
        val start = if (page == 0) 0 else half
        val cropWidth = if (page == 0) half else art.width - half
        drawImage(art, srcOffset = IntOffset(start, 0), srcSize = IntSize(cropWidth, art.height),
            dstSize = IntSize(size.width.toInt().coerceAtLeast(1), fullHeight))
    }
}

/** A folder page swings on its spine while it is dragged instead of sliding flat, and dims as it turns away. */
private fun Modifier.folderTurn(pager: PagerState, page: Int): Modifier = graphicsLayer {
    val off = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
    // The leaving page hinges on its inner edge, as a sheet in a ring folder does.
    transformOrigin = TransformOrigin(if (off > 0f) 0f else 1f, .5f)
    rotationY = off * 32f
    cameraDistance = 14f * density
    alpha = 1f - kotlin.math.abs(off) * .35f
}

package app.nastolki.prototype.feature.profile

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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import app.nastolki.prototype.ui.laid
import app.nastolki.prototype.ui.rememberSheetPassage
import app.nastolki.prototype.ui.relief.Token
import app.nastolki.prototype.ui.relief.token
import app.nastolki.prototype.data.catalog.CatalogCircleState
import app.nastolki.prototype.data.catalog.CatalogProfileState
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import app.nastolki.prototype.ui.Feel
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.RoomCloseButton
import app.nastolki.prototype.ui.Sfx
import app.nastolki.prototype.ui.feel
import app.nastolki.prototype.ui.pageTurn
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.relief.Relief
import app.nastolki.prototype.ui.relief.ReliefArt
import app.nastolki.prototype.ui.relief.ReliefLight
import app.nastolki.prototype.ui.rememberRoomSfx
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomHandTitle
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The leather folder of ProfileSheet.tsx: my page on top, the library cards on the page under it, tabs and the note below. */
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
        snapshotFlow { pager.targetPage }.drop(1).collect { sounds.play(Sfx.PAGE, .3f); view.feel(Feel.TICK) }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { ReliefLight {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
            val screen = maxWidth
            val w = (screen - 8.dp).coerceAtLeast(1.dp)
            val paperHeight = w * (940f / 754f)
            val ht = minOf(paperHeight, (maxHeight - 96.dp).coerceAtLeast(1.dp))
            Column(Modifier.width(w).laid(rememberSheetPassage()), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(ht + 22.dp)) {
                    // One folder that lies still; «Я» is a sheet in it that turns over the spine, the libraries lie under.
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(ht)
                        .then(if (ht < paperHeight) Modifier.clipToBounds() else Modifier)) {
                        ReliefArt(Relief.FOLDER, Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).requiredSize(w, paperHeight))
                    }
                    HorizontalPager(state = pager, beyondViewportPageCount = 1, modifier = Modifier.align(Alignment.BottomCenter)
                        .requiredWidth(screen).height(ht)) { page ->
                        Box(Modifier.zIndex(1f - page).fillMaxSize().staysInFolder(pager, page), contentAlignment = Alignment.TopCenter) {
                            if (page == 0) Box(Modifier.fillMaxSize().pageTurn(.5f + (SHEET_X - .5f) * (w / screen),
                                .5f + (SHEET_X + SHEET_W - .5f) * (w / screen)) { pager.turned() }, contentAlignment = Alignment.TopCenter) {
                                Box(Modifier.width(w).fillMaxHeight()) {
                                    FolderSheet(w, paperHeight, ht, profile, { acts.open("rename") }) {
                                        ProfileMePage(acts, cloud, profile, games, sound, onSound, onExport, onView)
                                    }
                                }
                            } else Box(Modifier.width(w).fillMaxHeight()) {
                                ProfileCirclesPage(acts, cloud, circles, profile.signedIn, paperHeight, onView)
                            }
                        }
                    }
                    RoomCloseButton(close, Modifier.align(Alignment.TopEnd).size(44.dp), label = "Закрыть профиль")
                }
                FolderTabs(pager, circles.size) { scope.launch { pager.animateScrollToPage(it) } }
                FolderNote(acts, circles, profile.signedIn, cloud, onView)
            }
        }
    } }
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
            Box(Modifier.token(if (selected) Token.KEY_ON else Token.CHOICE, painted = Modifier.background(Brush.verticalGradient(background), shape)
                .border(1.dp, if (selected) Color(0xFF8A5A1E) else Color(0x8CC9973F), shape))
                .selectable(selected, role = Role.Tab) { go(index) }
                .heightIn(min = 40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(label, style = paperInk.copy(fontFamily = roomHand, fontSize = 16.sp,
                    color = if (selected) Color(0xFF26140A) else Color(0xFFE8C27A),
                    shadow = if (selected) Shadow(Color(0xFF26140A), blurRadius = 1f) else null))
            }
        }
    }
}

/** .fmsg under the tabs (error, result or the danger hint) and .fmore for libraries beyond three pockets. */
@Composable
private fun FolderNote(acts: ProfileActs, circles: List<CatalogCircleState>, signed: Boolean, cloud: CloudSyncEngine, onView: (String) -> Unit) {
    val text = acts.note ?: acts.hint().ifEmpty { null }
    if (text != null) Text(text, Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
        style = paperInk.copy(fontSize = 15.5.sp, textAlign = TextAlign.Center,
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

/** Where the sheets lie on the folder board, shares of its width and height. */
private const val SHEET_X = 67f / 754f
private const val SHEET_W = 641f / 754f
private const val SHEET_Y = 46f / 940f

/** The «Я» sheet: paper with the brass name plate, as large as the page under it. */
@Composable
private fun FolderSheet(w: Dp, paperHeight: Dp, ht: Dp, profile: CatalogProfileState, onRename: () -> Unit, content: @Composable () -> Unit) {
    val top = paperHeight * SHEET_Y
    Box(Modifier.offset(x = w * SHEET_X, y = top).width(w * SHEET_W).height(ht - top)) {
        val sw = w * SHEET_W
        val sh = paperHeight * (840f / 940f)
        ReliefArt(Relief.FOLDER_PAGE, Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(sw, sh))
        FolderPlate(if (profile.signedIn) profile.name.orEmpty() else "Профиль", profile.signedIn,
            Modifier.offset(x = sw * .2715f, y = sh * .040f).width(sw * .459f).height(sh * .075f), onRename)
        Column(Modifier.fillMaxSize().padding(start = sw * .065f, end = sw * .06f, top = sh * .152f, bottom = paperHeight * .062f)
            .verticalScroll(rememberScrollState())) { content() }
    }
}

/** How far «Я» is turned over: follows the finger. */
private fun PagerState.turned() = (currentPage + currentPageOffsetFraction).coerceIn(0f, 1f)

/** The pager slides its pages past the window; here they stay where they lie in the folder until the sheet is over. */
private fun Modifier.staysInFolder(pager: PagerState, page: Int): Modifier = graphicsLayer {
    val off = pager.currentPage - page + pager.currentPageOffsetFraction
    translationX = if (off > -1f && off < 1f) off * size.width else 0f
}

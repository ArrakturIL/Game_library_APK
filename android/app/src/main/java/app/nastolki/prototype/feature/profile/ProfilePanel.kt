package app.nastolki.prototype.feature.profile

import app.nastolki.prototype.ui.ArtChoice
import app.nastolki.prototype.data.catalog.CatalogCircleState
import app.nastolki.prototype.data.catalog.CatalogProfileState
import app.nastolki.prototype.data.catalog.NASTOLKI_CLOUD_ORIGIN
import app.nastolki.prototype.ui.RoomCloseButton
import app.nastolki.prototype.ui.RoomTool
import app.nastolki.prototype.ui.goldText
import app.nastolki.prototype.ui.paperBrown
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomKurale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nastolki.prototype.R
import app.nastolki.prototype.data.cloud.CloudError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ProfilePanel(
    cloud: app.nastolki.prototype.data.cloud.CloudSyncEngine,
    profile: CatalogProfileState, circles: List<CatalogCircleState>,
    sound: Boolean, onSound: () -> Unit, onExport: () -> Unit, close: () -> Unit,
    onView: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { 2 })
    var authForm by rememberSaveable { mutableStateOf<String?>(null) }
    val doRegister = authForm == "register"
    var login by rememberSaveable { mutableStateOf(profile.login.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(profile.name.orEmpty()) }
    var code by rememberSaveable { mutableStateOf("") }
    var circleName by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmation by remember { mutableStateOf<Pair<String, suspend () -> Unit>?>(null) }
    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: CloudError) { message = e.message ?: "Не удалось связаться с облаком." }
            catch (_: Exception) { message = "Действие не завершилось. Проверь интернет и повтори." }
            finally { busy = false }
        }
    }
    fun copyCode(raw: String, asLink: Boolean = false) {
        val text = if (asLink) NASTOLKI_CLOUD_ORIGIN + "/#join=" + raw else raw.take(5) + "-" + raw.drop(5)
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText(if (asLink) "Ссылка в библиотеку" else "Код библиотеки", text))
        message = if (asLink) "Ссылка скопирована" else "Код скопирован"
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
            val w = (maxWidth - 8.dp).coerceAtLeast(1.dp)
            val paperHeight = w * (1880f / 1457f)
            val ht = minOf(paperHeight, (maxHeight - 72.dp).coerceAtLeast(1.dp))
            Column(Modifier.width(w), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(ht + 22.dp)) {
                    HorizontalPager(state = pager, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(ht)) { page ->
                        Box(Modifier.fillMaxSize().clipToBounds()) {
                            ProfileFolderPage(page, paperHeight, Modifier.matchParentSize())
                            if (page == 0) {
                                Box(Modifier.offset(x = w * .304f, y = minOf(paperHeight * .085f, ht * .16f))
                                    .width(w * .404f).height((paperHeight * .067f).coerceAtMost(ht * .16f))
                                    .padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                                    Text(profile.name?.takeIf(String::isNotBlank) ?: "Профиль",
                                        style = paperInk.copy(fontFamily = roomKurale, fontSize = 17.sp),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            val top = if (page == 0) minOf(paperHeight * .185f, ht * .36f) else minOf(paperHeight * .083f, ht * .20f)
                            val bottom = minOf(paperHeight * .07f, ht * .13f)
                            Column(Modifier.fillMaxSize().padding(start = w * .114f, end = w * .094f, top = top, bottom = bottom)
                                .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (page == 0) {
                                    if (!profile.signedIn && authForm == null) {
                                        Text("Профиль хранит твои игры в облаке: войдёшь с любого телефона — они на месте.", style = paperInk)
                                        Text("Общая библиотека открывается отдельно, по коду. Твои игры остаются твоими.", style = paperInk)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            RoomTool("Войти", { authForm = "login" }, Modifier.weight(1f))
                                            RoomTool("Создать профиль", { authForm = "register" }, Modifier.weight(1f))
                                        }
                                    } else if (!profile.signedIn) {
                                        if (doRegister) ProfileField("Имя", name, { name = it }, busy)
                                        ProfileField("Логин", login, { login = it }, busy)
                                        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), enabled = !busy,
                                            visualTransformation = PasswordVisualTransformation(), singleLine = true,
                                            label = { Text("Пароль", style = paperInk) }, textStyle = paperInk)
                                        RoomTool(if (doRegister) "Создать профиль" else "Войти", {
                                            val secret = password
                                            password = ""
                                            run {
                                                if (doRegister) cloud.register(login, secret, name) else cloud.login(login, secret)
                                                authForm = null
                                                message = "Профиль подключён"
                                            }
                                        }, Modifier.fillMaxWidth(), red = true, enabled = !busy && login.isNotBlank() && password.isNotBlank())
                                        TextButton(onClick = { password = ""; authForm = null }, enabled = !busy) {
                                            Text("Назад", style = paperInk)
                                        }
                                    } else {
                                        Text("Вошёл как ${profile.login.orEmpty()}", style = paperInk)
                                        ProfileField("Имя", name, { name = it }, busy)
                                        TextButton(onClick = { run { cloud.rename(name); message = "Имя сохранено" } }, enabled = !busy && name.isNotBlank()) {
                                            Text("Сохранить имя", style = paperInk)
                                        }
                                        TextButton(enabled = !busy, onClick = { run { cloud.syncAll(); message = "Полки обновлены" } }) { Text("Обновить полки", style = paperInk) }
                                        TextButton(enabled = !busy, onClick = { confirmation = "Выйти из профиля?" to { cloud.logout(); message = "Ты вышел из профиля" } }) {
                                            Text("Выйти", style = paperInk)
                                        }
                                    }
                                    ArtChoice("Сохранить копию библиотеки", "JSON со своими играми", onClick = onExport)
                                    ArtChoice("Звук", if (sound) "Включён" else "Выключен", onClick = onSound)
                                } else if (!profile.signedIn) {
                                    Text("Сначала войди в профиль, чтобы открывать общие библиотеки.", style = paperInk)
                                } else {
                                    circles.filterNot { it.gone }.forEach { circle ->
                                        ArtChoice(circle.name, circle.members.joinToString(", ") { it.name }, onClick = { onView(circle.id) })
                                        Row {
                                            TextButton(onClick = { copyCode(circle.code) }) { Text("Скопировать код", style = paperInk) }
                                            TextButton(enabled = !busy, onClick = { confirmation = "Выйти из общей библиотеки?" to { cloud.leaveCircle(circle.id) } }) {
                                                Text("Выйти", style = paperInk)
                                            }
                                        }
                                        TextButton(onClick = { copyCode(circle.code, asLink = true) }) { Text("Скопировать ссылку", style = paperInk) }
                                        if (circle.canAdminister) {
                                            TextButton(enabled = !busy, onClick = {
                                                confirmation = "Сменить код? Старая ссылка перестанет работать." to { copyCode(cloud.rekeyCircle(circle.id)) }
                                            }) { Text("Сменить код", style = paperInk) }
                                            TextButton(enabled = !busy, onClick = {
                                                confirmation = "Удалить общую библиотеку для всех?" to { cloud.deleteCircle(circle.id, confirmed = true) }
                                            }) { Text("Удалить общую библиотеку", style = paperInk) }
                                        }
                                    }
                                    ProfileField("Название общей библиотеки", circleName, { circleName = it }, busy)
                                    TextButton(onClick = { run { cloud.createCircle(circleName); circleName = ""; message = "Библиотека создана" } }, enabled = !busy) {
                                        Text("Новая библиотека", style = paperInk)
                                    }
                                    ProfileField("Код библиотеки", code, { code = it }, busy)
                                    TextButton(onClick = { run { cloud.joinCircle(code); code = ""; message = "Библиотека добавлена" } }, enabled = !busy && code.isNotBlank()) {
                                        Text("Войти по коду", style = paperInk)
                                    }
                                }
                                if (busy) Text("Подожди…", style = paperInk)
                                message?.let { Text(it, style = paperInk) }
                            }
                        }
                    }
                    RoomCloseButton(close, Modifier.align(Alignment.TopEnd).size(44.dp), label = "Закрыть профиль")
                }
                Row(Modifier.height(50.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    listOf("Я", "Общие библиотеки").forEachIndexed { index, label ->
                        val selected = pager.currentPage == index
                        val shape = RoundedCornerShape(18.dp)
                        val background = if (selected) listOf(Color(0xFFF2D08A), Color(0xFFC9973F))
                            else listOf(Color(0xFF3A1C0A), Color(0x33241004))
                        Box(Modifier.background(Brush.verticalGradient(background), shape)
                            .border(1.dp, Color(0x889C6A23), shape)
                            .selectable(selected, role = Role.Tab) { scope.launch { pager.animateScrollToPage(index) } }
                            .heightIn(min = 44.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = if (selected) paperBrown else goldText, fontFamily = roomKurale, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
    confirmation?.let { (question, action) ->
        AlertDialog(onDismissRequest = { confirmation = null }, title = { Text(question) },
            confirmButton = { TextButton(onClick = { confirmation = null; run(action) }) { Text("Да") } },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Отмена") } })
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

@Composable
private fun ProfileField(label: String, value: String, change: (String) -> Unit, busy: Boolean) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
        label = { Text(label, style = paperInk) }, textStyle = paperInk)
}

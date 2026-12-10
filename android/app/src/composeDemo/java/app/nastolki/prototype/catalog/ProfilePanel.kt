package app.nastolki.prototype.catalog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nastolki.prototype.R
import app.nastolki.prototype.cloud.CloudError
import app.nastolki.prototype.room.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ProfilePanel(
    cloud: app.nastolki.prototype.cloud.CloudSyncEngine,
    profile: CatalogProfileState, circles: List<CatalogCircleState>,
    sound: Boolean, onSound: () -> Unit, onExport: () -> Unit, close: () -> Unit,
    onView: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { 2 })
    var doRegister by rememberSaveable { mutableStateOf(false) }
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
            val w = maxWidth - 8.dp
            val ht = minOf(w * (1880f / 1457f), maxHeight - 58.dp).coerceAtLeast(138.dp)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = close, modifier = Modifier.align(Alignment.End)) { Text("×", color = goldText, fontSize = 28.sp) }
                HorizontalPager(state = pager, modifier = Modifier.width(w).height(ht)) { page ->
                    Box(Modifier.fillMaxSize()) {
                        RoomArt(R.drawable.room_folder, Modifier.requiredWidth(w * 2).fillMaxHeight().wrapContentWidth(
                            if (page == 0) Alignment.Start else Alignment.End, unbounded = true).offset(x = if (page == 0) w / 2 else -w / 2),
                            ContentScale.FillBounds)
                        Column(Modifier.fillMaxSize().padding(start = w * .13f, end = w * .11f, top = ht * .085f, bottom = ht * .075f)) {
                            Box(Modifier.fillMaxWidth().height((ht * .065f).coerceAtLeast(25.dp)), contentAlignment = Alignment.Center) {
                                Text(if (page == 0) profile.name ?: "Профиль" else "Общие библиотеки",
                                    style = paperInk.copy(fontFamily = roomHandTitle, fontSize = 22.sp))
                            }
                            Column(Modifier.fillMaxSize().padding(top = 9.dp).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (page == 0) {
                                    if (!profile.signedIn) {
                                        Text("Войди, чтобы открыть свои игры на других телефонах.", style = paperInk)
                                        ProfileField("Логин", login, { login = it }, busy)
                                        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), enabled = !busy,
                                            visualTransformation = PasswordVisualTransformation(), singleLine = true,
                                            label = { Text("Пароль", style = paperInk) }, textStyle = paperInk)
                                        if (doRegister) ProfileField("Имя", name, { name = it }, busy)
                                        RoomTool(if (doRegister) "Создать профиль" else "Войти", {
                                            val secret = password
                                            password = ""
                                            run {
                                                if (doRegister) cloud.register(login, secret, name) else cloud.login(login, secret)
                                                message = "Профиль подключён"
                                            }
                                        }, Modifier.fillMaxWidth(), red = true, enabled = !busy && login.isNotBlank() && password.isNotBlank())
                                        TextButton(onClick = { doRegister = !doRegister }, enabled = !busy) {
                                            Text(if (doRegister) "У меня уже есть профиль" else "Создать профиль", style = paperInk)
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
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("Профиль", "Библиотеки").forEachIndexed { index, label ->
                        TextButton(onClick = { scope.launch { pager.animateScrollToPage(index) } }) {
                            Text(label, color = if (pager.currentPage == index) calmIvory else goldText)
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
private fun ProfileField(label: String, value: String, change: (String) -> Unit, busy: Boolean) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
        label = { Text(label, style = paperInk) }, textStyle = paperInk)
}

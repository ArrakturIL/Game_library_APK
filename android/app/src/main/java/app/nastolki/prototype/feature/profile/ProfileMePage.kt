package app.nastolki.prototype.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.catalog.CatalogProfileState
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import app.nastolki.prototype.feature.room.gameWord
import app.nastolki.prototype.ui.LocalTightStamps
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.PaperCheck
import app.nastolki.prototype.ui.PaperField
import app.nastolki.prototype.ui.paperInk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Left page of the folder (ProfileSheet.tsx, section .fpage.l): who I am, sign-in forms, my actions. */
@Composable
internal fun ProfileMePage(
    acts: ProfileActs, cloud: CloudSyncEngine, profile: CatalogProfileState, games: Int,
    sound: Boolean, onSound: () -> Unit, onExport: () -> Unit, onView: (String) -> Unit,
) {
    var name by rememberSaveable(profile.name) { mutableStateOf(profile.name.orEmpty()) }
    var login by rememberSaveable { mutableStateOf(profile.login.orEmpty()) }
    var password by remember { mutableStateOf("") }
    LoadAccess(acts, cloud, profile.accountId.takeIf { profile.signedIn })
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        when {
            profile.signedIn && acts.form == "rename" -> {
                PaperField("Имя на твоих играх", name, { name = it.take(30) }, enabled = !acts.busy)
                FormRow(acts, "Сохранить", !acts.busy && name.isNotBlank()) {
                    acts.run { cloud.rename(name); acts.form = null; "Подпись сохранена" }
                }
            }
            profile.signedIn && acts.form in ACCESS_FORMS -> AccessForm(acts, cloud)
            acts.form == "recover" && !profile.signedIn -> RecoverForm(acts, cloud, login, { login = it }, onView)
            profile.signedIn -> SignedIn(acts, cloud, profile, games, onExport)
            acts.form == "login" || acts.form == "register" -> {
                val register = acts.form == "register"
                if (register) PaperField("Имя на твоих играх", name, { name = it.take(30) }, enabled = !acts.busy,
                    placeholder = "Например: Аня, Родители")
                PaperField("Логин", login, { login = it.take(30) }, enabled = !acts.busy)
                PaperField("Пароль", password, { password = it }, enabled = !acts.busy, password = true)
                if (register) Hint("Почта не нужна. Забудешь пароль, поможет человек, которого выберешь в профиле.")
                val ready = login.trim().length >= 3 && password.length >= (if (register) 6 else 1)
                FormRow(acts, if (acts.busy) "…" else if (register) "Создать" else "Войти", !acts.busy && ready) {
                    val secret = password
                    password = ""
                    acts.run {
                        if (register) cloud.register(login, secret, name.ifBlank { login }) else cloud.login(login, secret)
                        acts.entered(cloud, if (register) "Профиль создан." else "С возвращением!", onView)
                    }
                }
                if (!register) PaperButton("Не могу войти", { acts.open("recover") }, Modifier.fillMaxWidth(), link = true)
            }
            else -> {
                About("Профиль хранит твои игры в облаке: войдёшь с любого телефона — они на месте.")
                About("Общая библиотека (семья, друзья) — отдельно, по коду. На её полках игры всех, кто в ней, а твои остаются твоими.")
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaperButton("Войти", { acts.open("login") }, Modifier.weight(1f), compact = true)
                    PaperButton("Создать профиль", { acts.open("register") }, Modifier.weight(1f), link = true, compact = true)
                }
                PaperButton("Сохранить копию в файл", onExport, Modifier.fillMaxWidth(), enabled = games > 0, link = true)
            }
        }
        // «Звук» lives at the bottom of my page (owner, 12.12): the APK has sound, the PWA does not.
        // Not under a form, as on the site.
        if (acts.form == null || acts.form in CIRCLE_FORMS) PaperCheck("Звук", sound, onSound)
    }
}

@Composable
private fun SignedIn(acts: ProfileActs, cloud: CloudSyncEngine, profile: CatalogProfileState, games: Int, onExport: () -> Unit) {
    AccessRow("Сменить пароль", { acts.open("password") }) { append("Логин: "); value(profile.login.orEmpty()) }
    if (acts.access?.reset == null) FolderLine("", games.toString(), " ${gameWord(games)} в профиле")
    AccessRows(acts, cloud)
    val status = when {
        acts.busy -> "Синхронизирую…"
        profile.syncedAt != null -> "Всё в облаке · " + SimpleDateFormat("HH:mm", Locale("ru")).format(Date(profile.syncedAt))
        else -> "Ещё не синхронизировано"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(status, Modifier.weight(1f))
        CompositionLocalProvider(LocalTightStamps provides true) {
            PaperButton("Обновить", { acts.run { cloud.syncAll(); "Полки обновлены" } }, enabled = !acts.busy, link = true, small = true)
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        PaperButton("Изменить подпись", { acts.open("rename") }, Modifier.fillMaxWidth(), link = true)
        PaperButton("Сохранить копию в файл", onExport, Modifier.fillMaxWidth(), enabled = games > 0, link = true)
        acts.Danger("logout", "Выйти из профиля", "Точно выйти? Нажми ещё раз", red = true, modifier = Modifier.fillMaxWidth()) {
            cloud.logout()
            "Профиль на этом телефоне закрыт. Игры ждут в облаке"
        }
    }
}

/** PWA .row2 inside a form: [Назад (ghost) | submit]. */
@Composable
internal fun FormRow(acts: ProfileActs, submit: String, enabled: Boolean, onSubmit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PaperButton("Назад", { acts.open(null) }, Modifier.weight(1f), ghost = true, compact = true)
        PaperButton(submit, onSubmit, Modifier.weight(1f), enabled = enabled, compact = true)
    }
}

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier, error: Boolean = false) =
    Text(text, modifier, style = paperInk.copy(fontSize = 14.sp, lineHeight = 17.sp,
        color = if (error) Color(0xFF9A2A10) else Color(0xFF6A4020)))

@Composable
private fun About(text: String) =
    Text(text, Modifier.padding(bottom = 8.dp), style = paperInk.copy(fontSize = 15.5.sp, lineHeight = 19.5.sp, color = Color(0xFF4A2A10)))

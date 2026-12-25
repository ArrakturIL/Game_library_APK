package app.nastolki.prototype.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.cloud.CloudAccess
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import app.nastolki.prototype.data.cloud.HelpCode
import app.nastolki.prototype.data.cloud.MAX_TRUSTED
import app.nastolki.prototype.data.cloud.access
import app.nastolki.prototype.data.cloud.changePassword
import app.nastolki.prototype.data.cloud.denyReset
import app.nastolki.prototype.data.cloud.helpCode
import app.nastolki.prototype.data.cloud.helpCodeByLogin
import app.nastolki.prototype.data.cloud.recover
import app.nastolki.prototype.data.cloud.trust
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.PaperCheck
import app.nastolki.prototype.ui.PaperField
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomHandTitle

/* Sheets about signing in that take the place of «Я»; texts are the same as in ProfileAccess.tsx on the site. */

/** Forms of the other page: «Я» stays as it is under them. */
internal val CIRCLE_FORMS = setOf("create", "join")
internal val ACCESS_FORMS = setOf("trust", "code", "password", "deny")
private const val MIN_PASSWORD = 6

@Composable
internal fun AccessForm(acts: ProfileActs, cloud: CloudSyncEngine) {
    val access = acts.access
    when (acts.form) {
        "password", "deny" -> PasswordForm(acts, cloud, deny = acts.form == "deny")
        "trust" -> if (access != null) TrustForm(acts, cloud, access)
        "code" -> acts.given?.let { GivenCode(acts, it) } ?: access?.let { CodeForm(acts, cloud, it) }
    }
}

@Composable
private fun TrustForm(acts: ProfileActs, cloud: CloudSyncEngine, access: CloudAccess) {
    var picked by remember { mutableStateOf(access.trusted.map { it.id }) }
    Title("Кто поможет войти")
    if (access.people.isEmpty()) {
        Body("Выбрать можно людей из твоих общих библиотек. Пока там никого нет: создай библиотеку или войди по коду на соседней странице.")
        PaperButton("Назад", { acts.open(null) }, Modifier.fillMaxWidth(), ghost = true, compact = true)
        return
    }
    Body("Если забудешь пароль, этот человек даст тебе код. С кодом можно открыть твой профиль, поэтому выбирай, кому доверяешь.")
    access.people.forEach { person ->
        Column(verticalArrangement = Arrangement.spacedBy((-9).dp)) {
            PaperCheck(person.name, person.id in picked, {
                if (person.id in picked) picked = picked - person.id else if (picked.size < MAX_TRUSTED) picked = picked + person.id
            })
            Hint(person.libraries.joinToString(", ").ifEmpty { "уже не в твоих библиотеках" }, Modifier.padding(start = 38.dp, bottom = 3.dp))
        }
    }
    Hint("Одного или двух. Передумать можно в любой день.")
    FormRow(acts, "Сохранить", !acts.busy) {
        acts.run { acts.access = cloud.trust(picked); acts.remindTrust = false; acts.form = null; "" }
    }
}

/** «Дать код»: those who trust me; the owner of the app also by login. */
@Composable
private fun CodeForm(acts: ProfileActs, cloud: CloudSyncEngine, access: CloudAccess) {
    var login by remember { mutableStateOf("") }
    Title("Дать код")
    access.trustedBy.forEach { person ->
        AccessRow("Дать код", { acts.run { acts.given = cloud.helpCode(person.id); "" } }, !acts.busy) {
            value(person.name)
            append(" доверяет тебе вход")
        }
    }
    if (!access.owner) {
        PaperButton("Назад", { acts.open(null) }, Modifier.fillMaxWidth().padding(top = 6.dp), ghost = true, compact = true)
        return
    }
    if (access.trustedBy.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Color(0x597A4A22))
    Body("Человек никого не выбрал? Дай код по его логину. Если доверенный у него есть, приложение отправит к нему.")
    PaperField("Логин", login, { login = it.take(30) }, enabled = !acts.busy)
    FormRow(acts, "Дать код", !acts.busy && login.trim().length >= 3) { acts.run { acts.given = cloud.helpCodeByLogin(login); "" } }
}

@Composable
private fun GivenCode(acts: ProfileActs, given: HelpCode) {
    val until = clock(given.expiresAt)
    Column(Modifier.fillMaxWidth()) {
        Title("Код для входа")
        FolderLine("Кому: ", given.name)
        CodeStrip(given.code, Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp, bottom = 12.dp))
        Body("Лучше продиктовать голосом: так точно знаешь, что просит ${given.name}.")
        Hint("Действует до $until и только один раз. Новый код отменит этот.")
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaperButton("Поделиться", {
                acts.share("Код для входа в «Настолки»: ${formatCode(given.code)}\nДействует до $until, один раз. На экране входа нажми «Не могу войти».")
            }, Modifier.weight(1f), ghost = true, compact = true)
            PaperButton("Готово", { acts.open(null) }, Modifier.weight(1f), compact = true)
        }
    }
}

@Composable
private fun PasswordForm(acts: ProfileActs, cloud: CloudSyncEngine, deny: Boolean) {
    var old by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    Title(if (deny) "Это не я" else "Сменить пароль")
    if (deny) Body("Задай новый пароль. Профиль закроется на всех остальных телефонах, а тот, кто дал код, больше не сможет его дать.")
    else PaperField("Старый пароль", old, { old = it }, enabled = !acts.busy, password = true)
    PaperField("Новый пароль", next, { next = it }, enabled = !acts.busy, password = true)
    if (!deny) Hint("Другие телефоны выйдут из профиля.")
    FormRow(acts, "Сохранить", !acts.busy && next.length >= MIN_PASSWORD && (deny || old.isNotEmpty())) {
        acts.run {
            if (deny) cloud.denyReset(next) else cloud.changePassword(old, next)
            acts.form = null
            // The password is already saved: a failed refresh must not look like a failed save.
            if (deny) acts.access = runCatching { cloud.access() }.getOrNull()
            "Новый пароль сохранён"
        }
    }
}

@Composable
internal fun RecoverForm(acts: ProfileActs, cloud: CloudSyncEngine, login: String, onLogin: (String) -> Unit, onView: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    Title("Не могу войти")
    Body("Код даст человек, которому ты доверяешь вход. Если такого нет, спроси того, кто дал тебе «Настолки».")
    PaperField("Логин", login, { onLogin(it.take(30)) }, enabled = !acts.busy)
    PaperField("Код", code, { code = it.uppercase() }, enabled = !acts.busy, code = true, placeholder = "ABCDE-FGHJK")
    PaperField("Новый пароль", next, { next = it }, enabled = !acts.busy, password = true)
    val ready = login.trim().length >= 3 && code.count(Char::isLetterOrDigit) == 10 && next.length >= MIN_PASSWORD
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PaperButton("Назад", { acts.open("login") }, Modifier.weight(1f), ghost = true, compact = true)
        PaperButton(if (acts.busy) "…" else "Войти", {
            acts.run { cloud.recover(login, code, next); acts.entered(cloud, "Новый пароль сохранён.", onView) }
        }, Modifier.weight(1f), !acts.busy && ready, compact = true)
    }
}

@Composable
private fun Title(text: String) =
    Text(text, Modifier.padding(bottom = 5.dp), style = paperInk.copy(fontFamily = roomHandTitle, fontSize = 24.sp, lineHeight = 27.sp, color = Color(0xFF26140A)))

@Composable
private fun Body(text: String) =
    Text(text, Modifier.padding(bottom = 6.dp), style = paperInk.copy(fontSize = 15.5.sp, lineHeight = 19.5.sp, color = Color(0xFF4A2A10)))

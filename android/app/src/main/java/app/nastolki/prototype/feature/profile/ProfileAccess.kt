package app.nastolki.prototype.feature.profile

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.cloud.AccessPerson
import app.nastolki.prototype.data.cloud.AccessReset
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import app.nastolki.prototype.data.cloud.access
import app.nastolki.prototype.data.cloud.helpCode
import app.nastolki.prototype.data.cloud.resetSeen
import app.nastolki.prototype.ui.LocalTightStamps
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomHand
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException

/* Lines of «Я» about signing in (ProfileAccess.tsx on the site): the reset note, who helps me, whom I help. */

/** Asks the cloud when the folder opens; offline the lines are simply absent. Reminds once, and only if there is someone to pick. */
@Composable
internal fun LoadAccess(acts: ProfileActs, cloud: CloudSyncEngine, account: String?) {
    val ctx = LocalContext.current.applicationContext
    LaunchedEffect(account) {
        acts.access = null
        acts.remindTrust = false
        if (account == null) return@LaunchedEffect
        val access = try { cloud.access() } catch (e: CancellationException) { throw e } catch (_: Exception) { return@LaunchedEffect }
        acts.access = access
        val prefs = ctx.getSharedPreferences("profile_hints", Context.MODE_PRIVATE)
        if (access.trusted.isEmpty() && access.people.isNotEmpty() && !prefs.getBoolean("trust", false)) {
            prefs.edit().putBoolean("trust", true).apply()
            acts.remindTrust = true
        }
    }
}

/** After signing in any way; came by an invitation — straight into that library (afterAuth in ProfileSheet.tsx). */
internal suspend fun ProfileActs.entered(cloud: CloudSyncEngine, hello: String, onView: (String) -> Unit): String {
    form = null
    val code = invite ?: return hello
    val circle = cloud.joinCircle(code)
    invite = null
    onView(circle.id)
    return "$hello Ты в библиотеке «${circle.name}»"
}

@Composable
internal fun AccessRows(acts: ProfileActs, cloud: CloudSyncEngine) {
    val access = acts.access ?: return
    access.reset?.let { ResetNote(acts, cloud, it) }
    AccessRow(if (access.trusted.isEmpty()) "Выбрать" else "Изменить", { acts.open("trust") }) {
        append("Кто поможет войти: ")
        value(names(access.trusted).ifEmpty { "никто" })
    }
    if (access.trustedBy.isEmpty() && !access.owner) return
    AccessRow("Дать код", { acts.giveCode(cloud) }) {
        when (access.trustedBy.size) {
            0 -> append("Помочь войти по логину")
            1 -> { value(access.trustedBy[0].name); append(" доверяет тебе вход") }
            else -> { append("Тебе доверяют вход: "); value(names(access.trustedBy)) }
        }
    }
}

/** The only one who trusts me gets the code at once, without a list. */
private fun ProfileActs.giveCode(cloud: CloudSyncEngine) {
    val only = access?.takeIf { !it.owner }?.trustedBy?.singleOrNull() ?: return open("code")
    run { given = cloud.helpCode(only.id); form = "code"; "" }
}

@Composable
private fun ResetNote(acts: ProfileActs, cloud: CloudSyncEngine, reset: AccessReset) {
    val shape = RoundedCornerShape(6.dp)
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).background(Color(0x73FFF8E6), shape).border(1.dp, Color(0x997A0E0A), shape)
        .padding(horizontal = 9.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Пароль сброшен") }
            append(" ${day(reset.at)} в ${clock(reset.at)}.")
            if (reset.by.isNotEmpty()) append("\nЧей код: ${reset.by}.")
        }, style = paperInk.copy(fontSize = 15.5.sp, lineHeight = 19.5.sp, color = Color(0xFF4A1E08)))
        CompositionLocalProvider(LocalTightStamps provides true) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (reset.canDeny) PaperButton("Это не я", { acts.open("deny") }, Modifier.weight(1f), !acts.busy, red = true, small = true)
                PaperButton("Понятно", { acts.run { cloud.resetSeen(); acts.access = acts.access?.copy(reset = null); "" } },
                    Modifier.weight(1f), !acts.busy, link = true, small = true)
            }
        }
    }
}

/** A hand-written line with a small stamp at its end. */
@Composable
internal fun AccessRow(button: String, onClick: () -> Unit, enabled: Boolean = true, text: AnnotatedString.Builder.() -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(buildAnnotatedString(text), Modifier.weight(1f),
            style = paperInk.copy(fontFamily = roomHand, fontSize = 16.5.sp, lineHeight = 19.sp, color = Color(0xFF26140A)))
        CompositionLocalProvider(LocalTightStamps provides true) { PaperButton(button, onClick, enabled = enabled, link = true, small = true) }
    }
}

internal fun AnnotatedString.Builder.value(text: String) {
    withStyle(SpanStyle(fontFamily = paperInk.fontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF4A1E08))) { append(text) }
}

/** The code on a dark leather strip, large enough to read out. */
@Composable
internal fun CodeStrip(code: String, modifier: Modifier = Modifier) {
    Box(modifier.background(codeLeather, RoundedCornerShape(7.dp)).padding(horizontal = 18.dp, vertical = 7.dp)) {
        Text(formatCode(code), style = codeInk.copy(fontSize = 26.sp, letterSpacing = 2.sp))
    }
}

internal fun names(people: List<AccessPerson>) = people.joinToString(", ") { it.name }
internal fun clock(at: Long): String = SimpleDateFormat("HH:mm", Locale("ru")).format(Date(at))
private fun day(at: Long): String {
    val format = SimpleDateFormat("d MMMM", Locale("ru"))
    return format.format(Date(at)).let { if (it == format.format(Date())) "сегодня" else it }
}

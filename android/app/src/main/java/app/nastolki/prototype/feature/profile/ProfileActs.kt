package app.nastolki.prototype.feature.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.catalog.NASTOLKI_CLOUD_ORIGIN
import app.nastolki.prototype.data.cloud.CloudAccess
import app.nastolki.prototype.data.cloud.CloudError
import app.nastolki.prototype.data.cloud.HelpCode
import app.nastolki.prototype.ui.PaperDanger
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomKurale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*
 * State shared by both pages of the profile folder, as in ProfileSheet.tsx: one action at a time (busy), the
 * result or error under the tabs (.fmsg), and the armed two-tap danger button (confirm). No system dialogs.
 */
internal class ProfileActs(private val scope: CoroutineScope, private val ctx: Context) {
    var busy by mutableStateOf(false)
    var note by mutableStateOf<String?>(null)
    var error by mutableStateOf(false)
    var armed by mutableStateOf("")
    var form by mutableStateOf<String?>(null)
    var copied by mutableStateOf<String?>(null)
    /** Code from an invitation link: the join form opens filled in; after signing in it is used right away. */
    var invite by mutableStateOf<String?>(null)
    /** Who helps me sign in and whom I help; null until the cloud answers (then those lines are absent). */
    var access by mutableStateOf<CloudAccess?>(null)
    var given by mutableStateOf<HelpCode?>(null)
    var remindTrust by mutableStateOf(false)

    /** PWA act(): runs one cloud action; its returned sentence becomes the note, an empty one leaves none. */
    fun run(action: suspend () -> String) {
        if (busy) return
        busy = true
        armed = ""
        note = null
        scope.launch {
            try { note = action().ifEmpty { null }; error = false }
            catch (e: CancellationException) { throw e }
            catch (e: CloudError) { note = e.message ?: "Не удалось связаться с облаком."; error = true }
            catch (_: Exception) { note = "Действие не завершилось. Проверь интернет и повтори."; error = true }
            finally { busy = false }
        }
    }

    fun open(next: String?) { form = next; note = null; armed = ""; if (next != "code") given = null }

    fun copy(raw: String) {
        clipboard().setPrimaryClip(ClipData.newPlainText("Код библиотеки", formatCode(raw)))
        copied = raw
        note = null
    }

    fun share(name: String, raw: String) {
        val text = "Наша библиотека настолок «$name». Код: ${formatCode(raw)}\n$NASTOLKI_CLOUD_ORIGIN/#join=$raw"
        share(text)
    }

    fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(send, "Поделиться кодом").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** «вставить»: the code from the clipboard, even inside a pasted link or message. */
    fun pasted(): String? = clipboard().primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)
        ?.toString()?.let(::findCode)

    private fun clipboard() = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    /** Hint under the tabs while a danger button waits for its second tap (confirmHint in the PWA). */
    fun hint(): String = when {
        armed.startsWith("leave") -> "Твои игры пропадут с её полок у остальных, их игры — с этого телефона."
        armed.startsWith("rekey") -> "Остальным нужно будет ввести новый код."
        armed.startsWith("delete") -> "Библиотека и код исчезнут. Свои игры у каждого останутся."
        armed == "logout" -> "Игры профиля и общие библиотеки уберутся с этого телефона. В облаке всё останется."
        remindTrust && form == null -> "Забудешь пароль, поможет тот, кого ты выберешь"
        else -> ""
    }
}

internal fun formatCode(raw: String) = raw.take(5) + "-" + raw.drop(5)

internal fun sameCode(a: String, b: String) =
    a.filter(Char::isLetterOrDigit).equals(b.filter(Char::isLetterOrDigit), ignoreCase = true)

internal fun findCode(text: String): String? {
    Regex("join=([A-Za-z0-9]{10})").find(text)?.let { return it.groupValues[1].uppercase() }
    val plain = text.filter(Char::isLetterOrDigit)
    return plain.takeIf { it.length == 10 }?.uppercase()
}

/** The PWA danger(): first tap arms (and shows the hint), the second runs. */
@Composable
internal fun ProfileActs.Danger(kind: String, label: String, ask: String, red: Boolean = false, small: Boolean = false,
    modifier: Modifier = Modifier, action: suspend () -> String) =
    PaperDanger(label, ask, armed == kind, onArm = { armed = kind; note = null }, onRun = { run(action) },
        modifier, enabled = !busy, red = red, small = small)

/** PWA .fline: hand-written ink line with the value in Kurale («Логин: <b>x</b>»). */
@Composable
internal fun FolderLine(before: String, value: String, after: String = "") {
    Text(buildAnnotatedString {
        append(before)
        withStyle(SpanStyle(fontFamily = roomKurale, fontSize = 17.sp, color = Color(0xFF4A1E08))) { append(value) }
        append(after)
    }, style = paperInk.copy(fontFamily = roomHand, fontSize = 16.sp, color = Color(0xFF26140A),
        shadow = Shadow(Color(0xCC26140A), blurRadius = .5f)))
}

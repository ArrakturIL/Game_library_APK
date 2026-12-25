package app.nastolki.prototype.feature.profile

import androidx.compose.runtime.CompositionLocalProvider
import app.nastolki.prototype.ui.LocalTightStamps
import app.nastolki.prototype.ui.paperPress
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.catalog.CatalogCircleState
import app.nastolki.prototype.data.cloud.CloudSyncEngine
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.PaperField
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomHandTitle
import app.nastolki.prototype.ui.roomKurale

internal const val FOLDER_SLOTS = 3

/** The painted scroll in the corner of a pocket, past the pocket's own padding. */
private val SCROLL = 27.dp

/** Pockets of the right folder page, as in index.css (.fslot:nth-child): top and height in page fractions. */
private val slotTop = floatArrayOf(.083f, .359f, .631f)
private val slotHeight = floatArrayOf(.247f, .245f, .25f)

/** The second page (.fpage.r): three card pockets; the first empty pocket holds the «new library» card. */
@Composable
internal fun ProfileCirclesPage(acts: ProfileActs, cloud: CloudSyncEngine, circles: List<CatalogCircleState>,
    signed: Boolean, paperHeight: Dp, onView: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val shown = circles.take(FOLDER_SLOTS)
        for (i in 0 until FOLDER_SLOTS) {
            val circle = shown.getOrNull(i)
            if (circle == null && i != shown.size) continue
            Box(Modifier.offset(x = maxWidth * .143f, y = paperHeight * slotTop[i])
                .width(maxWidth * .765f).height(paperHeight * slotHeight[i])
                .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)) {
                if (circle != null) CompositionLocalProvider(LocalTightStamps provides true) { CircleCard(acts, cloud, circle, onView) } else NewCircleCard(acts, cloud, circles.isNotEmpty(), signed, onView)
            }
        }
    }
}

@Composable
private fun CircleCard(acts: ProfileActs, cloud: CloudSyncEngine, c: CatalogCircleState, onView: (String) -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // The stamps keep off the scrolls painted in the corners of the pocket.
        Row(Modifier.padding(end = SCROLL), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).paperPress { onView(c.id) }) {
                CardTitle(c.name)
                CardSub(c.members.joinToString(", ") { it.name }.ifEmpty { "участники появятся после обмена" })
            }
            PaperButton("Полки ›", { onView(c.id) }, link = true, small = true)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (c.gone) Hint("Код больше не действует", error = true)
            else {
                CodePlate(if (acts.copied == c.code) "Скопировано ✓" else formatCode(c.code)) { acts.copy(c.code) }
                PaperButton("Поделиться", { acts.share(c.name, c.code) }, link = true, small = true)
            }
        }
        // The question «Точно выйти?» is longer than the word it replaces: while it stands, the last stamp steps aside whole, not cut to «УД».
        FlowRow(Modifier.padding(start = SCROLL), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            acts.Danger("leave:${c.id}", "Выйти", "Точно выйти?", small = true) {
                cloud.leaveCircle(c.id); "Ты больше не в «${c.name}». Твои игры на месте"
            }
            if (c.canAdminister && !c.gone) acts.Danger("rekey:${c.id}", "Новый код", "Точно?", small = true) {
                "Новый код: ${formatCode(cloud.rekeyCircle(c.id))}"
            }
            if (c.canAdminister) acts.Danger("delete:${c.id}", "Удалить", "Удалить для всех?", red = true, small = true) {
                cloud.deleteCircle(c.id, confirmed = true); "«${c.name}» удалена. Свои игры у всех на месте"
            }
        }
    }
}

/** .fcard.new: create a library or join one by code; forms replace the card's text. */
@Composable
internal fun NewCircleCard(acts: ProfileActs, cloud: CloudSyncEngine, more: Boolean, signed: Boolean, onView: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable(acts.invite) { mutableStateOf(acts.invite?.let(::formatCode).orEmpty()) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (acts.form) {
            "create" -> {
                PaperField("", name, { name = it.take(40) }, enabled = !acts.busy, placeholder = "Семья, Друзья, Клуб…")
                FormRow(acts, if (acts.busy) "Создаю…" else "Создать", !acts.busy && name.isNotBlank()) {
                    acts.run { val c = cloud.createCircle(name); name = ""; acts.form = null; "«${c.name}» готова. Код: ${formatCode(c.code)}" }
                }
            }
            "join" -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaperField("", code, { code = findCode(it)?.let(::formatCode) ?: it.uppercase() }, Modifier.weight(1f),
                        enabled = !acts.busy, code = true, placeholder = "ABCDE-FGHJK")
                    PaperButton("вставить", { acts.pasted()?.let { code = formatCode(it) } }, link = true, small = true)
                }
                FormRow(acts, if (acts.busy) "Вхожу…" else "Войти", !acts.busy && code.count(Char::isLetterOrDigit) >= 10) {
                    acts.run { val c = cloud.joinCircle(code); code = ""; acts.form = null; acts.invite = null; onView(c.id); "Ты в библиотеке «${c.name}»" }
                }
            }
            else -> {
                CardTitle(if (more) "Ещё библиотека" else "Общая библиотека")
                CardSub(if (signed) "Семья, друзья, клуб: у каждой свой код" else "Сначала войди в профиль")
                if (signed) Row(Modifier.fillMaxWidth().weight(1f).padding(start = SCROLL), verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaperButton("Создать", { acts.open("create") }, Modifier.weight(1f), compact = true)
                    PaperButton("По коду", { acts.open("join") }, Modifier.weight(1f), compact = true)
                }
            }
        }
    }
}

/** .fname b: Marck Script 21, dark ink. */
@Composable
private fun CardTitle(text: String) = Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = paperInk.copy(fontFamily = roomHandTitle,
        fontSize = when { text.length > 19 -> 15.sp; text.length > 14 -> 17.5.sp; else -> 21.sp }, lineHeight = 24.sp, color = Color(0xFF26140A),
        shadow = Shadow(Color(0xCC26140A), blurRadius = .5f)))

@Composable
private fun CardSub(text: String) = Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = paperInk.copy(fontSize = 14.sp, color = Color(0xFF54300F)))

internal val codeLeather = Brush.verticalGradient(listOf(Color(0xFF5A2C10), Color(0xFF3A1A08)))
internal val codeInk = paperInk.copy(fontFamily = roomKurale, color = Color(0xFFFFE3A3))

/** .fcode: the code on a dark inset leather strip, Kurale gold; tap copies. */
@Composable
private fun CodePlate(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(5.dp)
    Box(Modifier.background(codeLeather, shape)
        .paperPress(onClick = onClick).padding(horizontal = 10.dp, vertical = 2.dp)) {
        Text(text, style = codeInk.copy(fontSize = 16.sp, letterSpacing = 1.3.sp))
    }
}

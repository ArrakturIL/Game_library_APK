package app.nastolki.prototype.feature.lookup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.data.catalog.GameFields
import app.nastolki.prototype.data.lookup.EnrichmentOffer
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.PaperSave
import app.nastolki.prototype.ui.RoomLeather
import app.nastolki.prototype.ui.RoomPaper
import app.nastolki.prototype.ui.RoomLayout
import app.nastolki.prototype.ui.roomPlace
import app.nastolki.prototype.ui.paperInk

private fun fillLabel(f: GameFields): String {
    fun range(a: String, b: String, suffix: String) = when {
        a.isNotBlank() && b.isNotBlank() && a != b -> "$a–$b $suffix"
        a.isNotBlank() -> "$a $suffix"
        b.isNotBlank() -> "до $b $suffix"
        else -> ""
    }
    return listOfNotNull(
        range(f.minPlayers, f.maxPlayers, "игр."),
        range(f.minMinutes, f.maxMinutes, "мин"),
        f.minAge.takeIf(String::isNotBlank)?.let { "$it+" },
        f.complexity.takeIf(String::isNotBlank)?.let { "сложность $it" },
        f.categories,
        f.year.takeIf(String::isNotBlank)?.let { "$it г." },
        "обложка".takeIf { f.coverUrl.isNotBlank() },
    ).filter(String::isNotBlank).joinToString(" · ")
}

@Composable
internal fun EnrichmentSheet(
    offers: List<EnrichmentOffer>, busy: Boolean, error: String?, close: () -> Unit,
    apply: (List<EnrichmentOffer>) -> Unit, skip: (EnrichmentOffer) -> Unit,
) = RoomPaper("Подсказки", close) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("ИИ проверил игры: где-то похоже на опечатку, где-то можно заполнить пустые поля. То, что вписано вручную, не трогаю. Ничего не меняю без «применить».", style = paperInk)
        error?.let { Text(it, style = paperInk) }
        if (offers.isEmpty()) Text("Всё разобрано.", style = paperInk)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(offers, key = EnrichmentOffer::id) { offer ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(offer.from, style = if (offer.to == null) paperInk.copy(fontWeight = FontWeight.Bold)
                        else paperInk.copy(textDecoration = TextDecoration.LineThrough))
                    offer.to?.let { Text(it, style = paperInk.copy(fontWeight = FontWeight.Bold)) }
                    offer.fill?.let { Text("+ ${fillLabel(it)}", style = paperInk) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaperButton("Применить", { apply(listOf(offer)) }, Modifier.weight(2f), enabled = !busy, compact = true)
                        PaperButton("Нет", { skip(offer) }, Modifier.weight(1f), enabled = !busy, ghost = true, compact = true)
                    }
                }
            }
        }
        if (offers.size > 1) PaperSave("Применить все", { apply(offers) }, enabled = !busy)
    }
}

@Composable
internal fun EnrichmentHint(count: Int, padding: PaddingValues, onOpen: () -> Unit) {
    if (count <= 0) return
    val word = when {
        count % 100 in 11..14 -> "правок"
        count % 10 == 1 -> "правку"
        count % 10 in 2..4 -> "правки"
        else -> "правок"
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
        val hits = RoomLayout(maxWidth.value, maxHeight.value).hits
        Box(Modifier.roomPlace(hits.copy(top = hits.centerY - 22f, height = 44f)), contentAlignment = Alignment.Center) {
            RoomLeather { PaperButton("✦ ИИ предлагает $count $word", onOpen, small = true) }
        }
    }
}

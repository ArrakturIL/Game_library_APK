package app.nastolki.prototype.feature.room

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.data.catalog.CatalogCircleState
import app.nastolki.prototype.data.catalog.PERSONAL_LIBRARY
import app.nastolki.prototype.ui.ArtChoice
import app.nastolki.prototype.ui.ArtChoices
import app.nastolki.prototype.ui.PaperBrownButton
import app.nastolki.prototype.ui.PaperGroup
import app.nastolki.prototype.ui.RoomPaper
import app.nastolki.prototype.ui.paperInk

@Composable
internal fun CatalogShelfPicker(viewId: String, ownCount: Int, circles: List<CatalogCircleState>, signedIn: Boolean,
    close: () -> Unit, choose: (String) -> Unit, profile: () -> Unit) {
    RoomPaper("Полки", close) {
        ArtChoices {
            ArtChoice("Мои игры", "$ownCount ${gameWord(ownCount)}, только твои", selected = viewId == PERSONAL_LIBRARY,
                icon = "library") { choose(PERSONAL_LIBRARY) }
            circles.filter { it.joined || it.gone }.forEach { library ->
                ArtChoice(library.name, if (library.gone) "код больше не действует" else
                    library.members.joinToString(", ") { it.name }.ifBlank { "общая библиотека" },
                    selected = viewId == library.id, icon = "circle") { if (!library.gone) choose(library.id) }
            }
            PaperGroup("Общие библиотеки")
            ArtChoice(if (circles.isEmpty()) "Семья, друзья, клуб" else "Создать или войти по коду",
                if (signedIn) "В профиле: новая общая библиотека или вход по коду"
                else "Сначала войди в профиль — потом общая библиотека по коду", icon = "circle", onClick = profile)
        }
    }
}

@Composable
internal fun CatalogNote(note: String, close: () -> Unit) {
    RoomPaper("Заметка", close, compact = true) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(note, style = paperInk)
            PaperBrownButton("Закрыть", close, Modifier.fillMaxWidth().padding(top = 12.dp), ghost = true)
        }
    }
}

internal val catalogVellum = lightColorScheme(
    primary = Color(0xFF6C361D), onPrimary = Color(0xFFFFF0D3),
    surface = Color(0xFFF9EBD0), surfaceContainer = Color(0xFFF3E4C6),
    surfaceContainerHigh = Color(0xFFF1E2C1), onSurface = Color(0xFF362113),
    onSurfaceVariant = Color(0xFF61412A), outline = Color(0xFF876442),
    error = Color(0xFF932E23),
)

@Composable
internal fun CatalogAddPicker(close: () -> Unit, choose: (String) -> Unit) {
    RoomPaper("Добавить", close) {
        ArtChoices {
            val choices = listOf(
                Triple("Через ИИ по фото полок", "Твой ИИ-помощник соберёт файл со всеми играми", "import"),
                Triple("Коллекция с BGG", "Если игры уже отмечены на BoardGameGeek — по нику", "collection"),
                Triple("Из файла", "Копия библиотеки или готовый файл «Настолок»", "file"),
                Triple("Штрихкод", "Камерой, одну коробку или подряд", "scan"),
                Triple("Найти по названию", "В BoardGameGeek, параметры и обложка подтянутся сами", "bgg"),
                Triple("Вручную", "Название и параметры, всё остальное по желанию", "manual"),
            )
            choices.forEachIndexed { i, (title, hint, target) ->
                if (i == 0 || i == 3) PaperGroup(if (i == 0) "Много сразу" else "По одной")
                ArtChoice(title, hint, icon = target) { choose(target) }
            }
        }
    }
}

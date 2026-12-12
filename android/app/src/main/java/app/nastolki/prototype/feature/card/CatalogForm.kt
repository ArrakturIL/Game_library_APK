package app.nastolki.prototype.feature.card

import app.nastolki.prototype.data.catalog.GameFields
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.ui.RoomPaper
import app.nastolki.prototype.ui.PaperBrownButton
import app.nastolki.prototype.ui.PaperSave
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.ui.roomHand
import app.nastolki.prototype.ui.roomSerif
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal val gameFieldsSaver = listSaver<GameFields, String>(
    save = { listOf(it.title, it.note, it.year, it.minPlayers, it.maxPlayers, it.minMinutes, it.maxMinutes,
        it.minAge, it.complexity, it.categories, it.played, it.barcodes, it.coverUrl) },
    restore = { GameFields(it[0], it[1], it[2], it[3], it[4], it[5], it[6], it[7], it[8], it[9], it[10], it[11], it[12]) },
)

@Composable
internal fun LocalCover(cover: String, modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext
    val bitmap by produceState<ImageBitmap?>(null, cover) {
        this.value = withContext(Dispatchers.IO) { catalogCover(app, cover)?.asImageBitmap() }
    }
    bitmap?.let { Image(it, "Обложка игры", modifier, contentScale = ContentScale.Fit) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatalogForm(
    fields: GameFields,
    onChange: (GameFields) -> Unit,
    isEdit: Boolean,
    busy: Boolean,
    message: String?,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val currentFields by rememberUpdatedState(fields)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photoBusy by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var pendingCamera by rememberSaveable { mutableStateOf("") }
    fun readPhoto(uri: Uri, path: String? = null) {
        photoBusy = true
        photoError = null
        scope.launch {
            try {
                val cover = withContext(Dispatchers.IO) { loadCoverPhoto(context, uri) }
                onChange(currentFields.copy(coverUrl = cover))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                photoError = "Фото не удалось открыть. Выбери другое или попробуй ещё раз."
            } finally {
                path?.let { File(it).delete() }
                photoBusy = false
            }
        }
    }
    val choosePhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let { uri -> readPhoto(uri) } }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val path = pendingCamera
        pendingCamera = ""
        if (path.isNotEmpty()) {
            if (success) readPhoto(Uri.fromFile(File(path)), path) else File(path).delete()
        }
    }
    val blocked = busy || photoBusy
    val categories = fields.categories.split(',').map(String::trim).filter(String::isNotEmpty)
    val complexity = fields.complexity.toDoubleOrNull()?.let { if (it < 2.2) "1.5" else if (it < 3.4) "2.8" else "4" }

    RoomPaper(if (isEdit) "Правка игры" else "Новая игра", { if (!blocked) onCancel() }) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Input("Название", fields.title, { if (it.length <= 240) onChange(fields.copy(title = it)) }, !busy)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Input("Игроков от", fields.minPlayers, { onChange(fields.copy(minPlayers = it)) }, !busy, Modifier.weight(1f), number = true)
                    Input("до", fields.maxPlayers, { onChange(fields.copy(maxPlayers = it)) }, !busy, Modifier.weight(1f), number = true, spokenLabel = "Игроков до")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Input("Минут от", fields.minMinutes, { onChange(fields.copy(minMinutes = it)) }, !busy, Modifier.weight(1f), number = true)
                    Input("до", fields.maxMinutes, { onChange(fields.copy(maxMinutes = it)) }, !busy, Modifier.weight(1f), number = true, spokenLabel = "Минут до")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Input("Возраст от", fields.minAge, { onChange(fields.copy(minAge = it)) }, !busy, Modifier.weight(1f), number = true)
                    Input("Год", fields.year, { onChange(fields.copy(year = it)) }, !busy, Modifier.weight(1f), number = true)
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FormLabel("Сложность")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((value, label) in listOf("1.5" to "Лёгкая", "2.8" to "Средняя", "4" to "Сложная")) {
                            FormChip(label, complexity == value, !busy) {
                                onChange(fields.copy(complexity = if (complexity == value) "" else value))
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FormLabel("Категории")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (category in (standardFormCategories + categories).distinct()) {
                            FormChip(category, category in categories, !busy) {
                                val next = if (category in categories) categories - category else categories + category
                                onChange(fields.copy(categories = next.joinToString(", ")))
                            }
                        }
                    }
                }
                FormLabel("Обложка")
                LocalCover(fields.coverUrl, Modifier.size(128.dp))
                PaperBrownButton("Сфотографировать", enabled = !blocked, onClick = {
                    try {
                        val (path, uri) = cameraCoverTarget(context)
                        pendingCamera = path
                        takePhoto.launch(uri)
                    } catch (_: Exception) {
                        pendingCamera.takeIf(String::isNotEmpty)?.let { File(it).delete() }
                        pendingCamera = ""
                        photoError = "Камера недоступна. Можно выбрать готовое фото."
                    }
                }, modifier = Modifier.fillMaxWidth())
                PaperBrownButton("Выбрать фото", { choosePhoto.launch("image/*") }, Modifier.fillMaxWidth(), enabled = !blocked)
                if (fields.coverUrl.isNotEmpty()) {
                    PaperBrownButton("Убрать", { onChange(fields.copy(coverUrl = "")) }, Modifier.fillMaxWidth(), enabled = !blocked, ghost = true)
                }
                Input("Заметка", fields.note, { if (it.length <= 4000) onChange(fields.copy(note = it)) }, !busy, multiline = true)
                Selection(
                    "Играли",
                    listOf("unset" to "Не отмечено", "yes" to "Да", "no" to "Нет"),
                    fields.played, !busy, { onChange(fields.copy(played = it)) },
                )
                Input("Штрихкоды через запятую", fields.barcodes, { onChange(fields.copy(barcodes = it)) }, !busy)
                if (onDelete != null) TextButton(onClick = onDelete, enabled = !blocked) { Text("Удалить игру", color = Color(0xFF8A281D)) }
                if (photoBusy) Text("Обрабатываю фото…")
                photoError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                PaperSave(if (busy) "Сохраняю…" else if (isEdit) "Сохранить" else "Поставить на полку", onSave, enabled = !blocked)
            }
        }
    }
}

private val standardFormCategories = listOf(
    "Семейные", "Пати", "Стратегии", "Кооперативы", "Дуэльные",
    "Детские", "Карточные", "Абстрактные", "Приключения", "Детективы",
)

@Composable
private fun FormLabel(label: String) {
    Text(label, style = paperInk.copy(color = Color(0xFF7A4A22), fontSize = 12.sp, fontWeight = FontWeight.Bold))
}

@Composable
private fun FormChip(label: String, selected: Boolean, enabled: Boolean, change: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.background(if (selected) Color(0xFFF4D38A) else Color(0x80FFFAEB), shape)
        .border(1.dp, if (selected) Color(0xFF8C5A1E) else Color(0x805A3714), shape)
        .toggleable(value = selected, enabled = enabled, role = Role.Checkbox) { change() }
        .padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(label, style = paperInk.copy(fontFamily = roomHand, fontSize = 16.sp, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun Input(
    label: String, value: String, onChange: (String) -> Unit, enabled: Boolean,
    modifier: Modifier = Modifier, number: Boolean = false, multiline: Boolean = false, spokenLabel: String = label,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        FormLabel(label)
        BasicTextField(
            value = value, onValueChange = onChange, enabled = enabled, singleLine = !multiline,
            minLines = if (multiline) 2 else 1, maxLines = if (multiline) 4 else 1,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "Поле: $spokenLabel" },
            textStyle = paperInk.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            cursorBrush = SolidColor(Color(0xFF3B2410)),
            keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
            decorationBox = { input ->
                Box(Modifier.fillMaxWidth().heightIn(min = if (multiline) 58.dp else 44.dp)
                    .background(Color(0xD9FFFAEC), shape)
                    .border(if (focused) 2.dp else 1.dp, if (focused) Color(0xFF8A3416) else Color(0x8C7A4A22), shape)
                    .padding(horizontal = 11.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) { input() }
            },
        )
    }
}

@Composable
private fun Selection(label: String, choices: List<Pair<String, String>>, current: String, enabled: Boolean, change: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(enabled = enabled, onClick = { open = true }) {
            Text("$label: ${choices.firstOrNull { it.first == current }?.second ?: current}")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { (value, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { change(value); open = false })
            }
        }
    }
}

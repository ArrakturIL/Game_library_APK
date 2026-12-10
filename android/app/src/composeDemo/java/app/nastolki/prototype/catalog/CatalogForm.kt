package app.nastolki.prototype.catalog

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    val bitmap by produceState<ImageBitmap?>(null, cover) {
        this.value = withContext(Dispatchers.IO) { decodeLocalCover(cover)?.asImageBitmap() }
    }
    bitmap?.let { Image(it, "Обложка игры", modifier, contentScale = ContentScale.Fit) }
}

@Composable
internal fun CatalogForm(
    fields: GameFields,
    onChange: (GameFields) -> Unit,
    isEdit: Boolean,
    busy: Boolean,
    message: String?,
    onCancel: () -> Unit,
    onSave: () -> Unit,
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

    Dialog(
        onDismissRequest = { if (!blocked) onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
            dismissOnClickOutside = false),
    ) {
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 510.dp).fillMaxWidth().heightIn(max = 640.dp),
                shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 13.dp)) {
                    Text(if (isEdit) "Изменить игру" else "Новая игра",
                        style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 12.dp))
                    Column(
                        Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Input("Название", fields.title, { if (it.length <= 240) onChange(fields.copy(title = it)) }, !busy)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Input("Год", fields.year, { onChange(fields.copy(year = it)) }, !busy, Modifier.weight(1f), number = true)
                            Input("Возраст от", fields.minAge, { onChange(fields.copy(minAge = it)) }, !busy, Modifier.weight(1f), number = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Input("Игроков от", fields.minPlayers, { onChange(fields.copy(minPlayers = it)) }, !busy, Modifier.weight(1f), number = true)
                            Input("Игроков до", fields.maxPlayers, { onChange(fields.copy(maxPlayers = it)) }, !busy, Modifier.weight(1f), number = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Input("Минут от", fields.minMinutes, { onChange(fields.copy(minMinutes = it)) }, !busy, Modifier.weight(1f), number = true)
                            Input("Минут до", fields.maxMinutes, { onChange(fields.copy(maxMinutes = it)) }, !busy, Modifier.weight(1f), number = true)
                        }
                        Selection(
                            "Сложность",
                            listOf("" to "Не указана", "1.5" to "Лёгкая", "2.8" to "Средняя", "4" to "Сложная"),
                            fields.complexity, !busy, { onChange(fields.copy(complexity = it)) },
                        )
                        Input("Категории через запятую", fields.categories, { onChange(fields.copy(categories = it)) }, !busy)
                        Selection(
                            "Играли",
                            listOf("unset" to "Не отмечено", "yes" to "Да", "no" to "Нет"),
                            fields.played, !busy, { onChange(fields.copy(played = it)) },
                        )
                        Input("Штрихкоды через запятую", fields.barcodes, { onChange(fields.copy(barcodes = it)) }, !busy)
                        OutlinedTextField(
                            value = fields.note, onValueChange = { if (it.length <= 4000) onChange(fields.copy(note = it)) },
                            label = { Text("Заметка") }, enabled = !busy, minLines = 2, maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("Обложка", style = MaterialTheme.typography.titleSmall)
                        LocalCover(fields.coverUrl, Modifier.size(128.dp))
                        TextButton(enabled = !blocked, onClick = {
                            try {
                                val (path, uri) = cameraCoverTarget(context)
                                pendingCamera = path
                                takePhoto.launch(uri)
                            } catch (_: Exception) {
                                pendingCamera.takeIf(String::isNotEmpty)?.let { File(it).delete() }
                                pendingCamera = ""
                                photoError = "Камера недоступна. Можно выбрать готовое фото."
                            }
                        }) { Text("Сфотографировать") }
                        TextButton(enabled = !blocked, onClick = { choosePhoto.launch("image/*") }) { Text("Выбрать фото") }
                        if (fields.coverUrl.isNotEmpty()) {
                            TextButton(enabled = !blocked, onClick = { onChange(fields.copy(coverUrl = "")) }) { Text("Убрать обложку") }
                        }
                        if (photoBusy) Text("Обрабатываю фото…")
                        photoError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onCancel, enabled = !blocked) { Text("Отмена") }
                        TextButton(onClick = onSave, enabled = !blocked) { Text(if (busy) "Сохраняю…" else "Сохранить") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Input(label: String, value: String, onChange: (String) -> Unit, enabled: Boolean, modifier: Modifier = Modifier, number: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
        label = { Text(label) }, modifier = modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
    )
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

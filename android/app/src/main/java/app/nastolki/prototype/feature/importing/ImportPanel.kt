package app.nastolki.prototype.feature.importing

import app.nastolki.prototype.ui.ArtChoices
import app.nastolki.prototype.data.catalog.GameDocument
import app.nastolki.prototype.data.catalog.LibraryImportError
import app.nastolki.prototype.data.catalog.LibraryImportPlan
import app.nastolki.prototype.ui.RoomPaper
import app.nastolki.prototype.ui.PaperBrownButton
import app.nastolki.prototype.ui.PaperSave
import app.nastolki.prototype.ui.paperInk
import app.nastolki.prototype.data.catalog.parseLibraryImport
import app.nastolki.prototype.data.catalog.readLibraryImport
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ImportPanel(
    fromFile: Boolean, own: List<GameDocument>, close: () -> Unit,
    commit: suspend (String) -> LibraryImportPlan,
    completed: (LibraryImportPlan) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf<LibraryImportPlan?>(null) }
    var prepared by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }

    fun run(work: suspend () -> Unit) {
        if (!busy) {
            busy = true
            error = null
            scope.launch {
                try { work() }
                catch (c: CancellationException) { throw c }
                catch (e: LibraryImportError) { error = e.message ?: "Не получилось прочитать файл." }
                catch (_: Exception) { error = "Не получилось обработать список. Попробуй снова." }
                finally { busy = false }
            }
        }
    }
    suspend fun prepare(raw: String) {
        val candidate = withContext(Dispatchers.Default) { parseLibraryImport(raw, own) }
        prepared = raw
        plan = candidate
    }

    val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run {
            val raw = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use(::readLibraryImport)
                    ?: throw LibraryImportError("Не получилось открыть файл.")
            }
            prepare(raw)
        } else if (fromFile && plan == null) close()
    }
    fun openFile() = upload.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    LaunchedEffect(fromFile) { if (fromFile) openFile() }

    RoomPaper(if (fromFile) "Из файла" else "Импорт через ИИ", { if (!busy) close() }) {
        ArtChoices {
            val pending = plan
            if (pending == null) {
                val step = paperInk.copy(fontSize = 15.sp, lineHeight = 20.sp)
                if (!fromFile) {
                    Text("1. Скопируй промпт и вставь в чат своего ИИ-помощника: Claude, ChatGPT, Gemini или другого.", style = step)
                    PaperBrownButton(if (copied) "Скопировано ✓" else "Скопировать промпт", {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Настолки", AI_IMPORT_PROMPT))
                        copied = true
                    }, enabled = !busy)
                    Text(AI_IMPORT_PROMPT, Modifier.fillMaxWidth().height(84.dp)
                        .background(Color(0xF2FFFFFF), RoundedCornerShape(6.dp)).border(1.dp, Color(0x4D5A3714), RoundedCornerShape(6.dp))
                        .verticalScroll(rememberScrollState()).padding(8.dp, 6.dp),
                        style = paperInk.copy(fontSize = 12.sp, lineHeight = 15.sp))
                    Text("2. Дальше он сам объяснит, что сфотографировать, и соберёт файл со всеми играми.", style = step)
                    Text("3. Загрузи этот файл сюда или вставь ответ текстом.", style = step)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaperBrownButton("Загрузить файл", { if (!busy) openFile() }, Modifier.weight(1f))
                    PaperBrownButton("Вставить текст", { editing = true }, Modifier.weight(1f))
                }
                if (editing) {
                    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), enabled = !busy,
                        textStyle = paperInk, placeholder = { Text("Вставь сюда ответ ИИ целиком", style = paperInk) }, minLines = 2, maxLines = 6)
                    PaperBrownButton("Разобрать", { run { prepare(input) } }, enabled = !busy && input.isNotBlank())
                }
            } else {
                Text("Новые: ${pending.added} · Дополнения: ${pending.supplemented} · Пропущено: ${pending.skipped}", style = paperInk)
                pending.items.take(300).forEach { row ->
                    Text(row.title + when { row.fillsMissingFields -> " · дополним пустые поля"; row.duplicate -> " · уже есть"; else -> "" }, style = paperInk)
                }
                if (pending.items.size > 300) Text("И ещё ${pending.items.size - 300} записей", style = paperInk)
                PaperSave("Поставить на полку", { run { completed(commit(prepared)) } },
                    Modifier.align(Alignment.CenterHorizontally), enabled = !busy && pending.added + pending.supplemented > 0)
            }
            if (busy) Text("Подожди…", style = paperInk)
            error?.let { Text(it, style = paperInk.copy(color = androidx.compose.ui.graphics.Color(0xFF8A281D))) }
        }
    }
}

package app.nastolki.prototype.feature.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.data.lookup.canonicalLookupBarcode
import app.nastolki.prototype.feature.lookup.NativeLookupCamera
import app.nastolki.prototype.ui.PaperBrownButton
import app.nastolki.prototype.ui.PaperButton
import app.nastolki.prototype.ui.PaperChip
import app.nastolki.prototype.ui.PaperField
import app.nastolki.prototype.ui.RoomPaper
import app.nastolki.prototype.ui.paperInk

internal fun splitBarcodes(raw: String) = raw.split(',', ' ', ';', '\n').map(String::trim).filter(String::isNotEmpty).distinct()

/**
 * Barcodes of a game (owner, 17.12: nobody types digits by hand). Codes are scanned with the camera and shown as
 * tags; a tap on a tag removes it. Several are allowed: editions of one game carry different codes.
 * Typing a code is a quiet fallback for a box with a torn label.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FormBarcodes(raw: String, enabled: Boolean, onChange: (String) -> Unit) {
    val codes = splitBarcodes(raw)
    var scanning by rememberSaveable { mutableStateOf(false) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    fun add(code: String): Boolean {
        val clean = canonicalLookupBarcode(code) ?: return false
        if (clean !in codes) onChange((codes + clean).joinToString(", "))
        return true
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Штрихкод", style = paperInk.copy(fontSize = 12.sp))
        if (codes.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            codes.forEach { code -> PaperChip("$code  ×", true, enabled) { onChange((codes - code).joinToString(", ")) } }
        }
        PaperBrownButton(if (codes.isEmpty()) "Сканировать штрихкод" else "Сканировать ещё", { scanning = true },
            Modifier.fillMaxWidth(), enabled = enabled, ghost = codes.isNotEmpty())
        if (!typing) PaperButton("ввести цифрами", { typing = true }, Modifier.align(Alignment.CenterHorizontally), enabled, link = true, small = true)
        else Row(verticalAlignment = Alignment.Bottom) {
            PaperField("", typed, { typed = it.filter(Char::isDigit).take(14) }, Modifier.weight(1f), enabled, number = true, placeholder = "Цифры под штрихкодом")
            PaperButton("Добавить", { if (add(typed)) { typed = ""; typing = false } }, enabled = enabled && typed.length >= 8, compact = true)
        }
    }
    if (scanning) RoomPaper("Штрихкод", { scanning = false }) {
        NativeLookupCamera({ code -> if (add(code)) scanning = false }, Modifier.fillMaxSize())
    }
}

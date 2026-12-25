package app.nastolki.prototype.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nastolki.prototype.ui.relief.Token
import app.nastolki.prototype.ui.relief.token

/*
 * Paper controls shared by every sheet, as in src/index.css: the field (.pf-field / .fld), the two-tap danger
 * button (.pf-link.sure) and the dashed delete (.del). Nothing here is Material: the owner wants every control
 * to look like the PWA, not like a stock Android dialog.
 */

/** Error ink on paper (.err / .pf-hint.err). */
internal val paperError = Color(0xFF8A1F10)

/** PWA .pf-field: label above, cream inset box, brown edge; focused = dark red edge with a gold ring. */
@Composable
internal fun PaperField(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    password: Boolean = false, number: Boolean = false, multiline: Boolean = false, code: Boolean = false,
    placeholder: String = "", onSubmit: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Column(modifier.fillMaxWidth().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotEmpty()) Text(label, style = paperInk.copy(fontSize = 15.sp, color = Color(0xFF5E3412)))
        BasicTextField(
            value = value, onValueChange = onChange, enabled = enabled, singleLine = !multiline,
            minLines = if (multiline) 3 else 1, maxLines = if (multiline) 6 else 1,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "Поле: ${label.ifEmpty { placeholder }}" },
            textStyle = if (code) paperInk.copy(fontFamily = roomKurale, fontSize = 22.sp, letterSpacing = 1.7.sp, textAlign = TextAlign.Center)
                else paperInk.copy(fontSize = 18.sp),
            cursorBrush = SolidColor(paperBrown),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = when { password -> KeyboardType.Password; number -> KeyboardType.Number; else -> KeyboardType.Text },
                capitalization = if (code) KeyboardCapitalization.Characters else KeyboardCapitalization.None,
                imeAction = if (onSubmit != null) ImeAction.Search else ImeAction.Default),
            keyboardActions = KeyboardActions(onSearch = { onSubmit?.invoke() }),
            decorationBox = { input ->
                Box(Modifier.fillMaxWidth()
                    .drawBehind {
                        if (focused) drawRoundRect(Color(0x73C9973F), Offset(-2.dp.toPx(), -2.dp.toPx()),
                            Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()), CornerRadius(10.dp.toPx()))
                    }
                    .token(if (focused) Token.TYPING else Token.FIELD, painted = Modifier.background(Color(0xD9FFFAEC), shape)
                        // inset shadow along the top edge (box-shadow: inset 0 2px 3px)
                        .drawBehind {
                            drawRoundRect(Brush.verticalGradient(0f to Color(0x2E5A3214), .25f to Color.Transparent, endY = size.height),
                                cornerRadius = CornerRadius(8.dp.toPx()))
                        }
                        .border(1.dp, if (focused) Color(0xFF8A3416) else Color(0x8C7A4A22), shape))
                    .heightIn(min = if (multiline) 72.dp else 40.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, Modifier.fillMaxWidth(),
                        style = paperInk.copy(fontSize = 18.sp, color = Color(0x995A3416), textAlign = if (code) TextAlign.Center else TextAlign.Start))
                    input()
                }
            },
        )
    }
}

/**
 * A dangerous action, PWA style: the first tap arms it (red, the question as its label), the second runs it.
 * No system dialog. [armed] is owned by the caller so only one action is armed at a time.
 */
@Composable
internal fun PaperDanger(label: String, ask: String, armed: Boolean, onArm: () -> Unit, onRun: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, red: Boolean = false, small: Boolean = false) {
    PaperButton(if (armed) ask else label, { if (armed) onRun() else onArm() }, modifier, enabled, link = true,
        red = red && !armed, sure = armed, small = small)
}

/** PWA .del: dashed red outline «Убрать из библиотеки»; first tap turns it solid red and asks, second deletes. */
@Composable
internal fun PaperDelete(label: String, ask: String, onDelete: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var sure by remember { mutableStateOf(false) }
    val tap = roomTap(if (sure) Sfx.CLOSE else Sfx.CLICK, .22f)
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)
        .then(if (sure) Modifier.background(Color(0xFF8A1F10), shape) else Modifier.drawBehind {
            drawRoundRect(Color(0x998A1F10), cornerRadius = CornerRadius(8.dp.toPx()),
                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))))
        })
        .paperPress(enabled) { tap(); if (sure) onDelete() else sure = true }
        .heightIn(min = 40.dp).padding(8.dp), contentAlignment = Alignment.Center) {
        Text(if (sure) ask else label, style = paperInk.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Bold,
            color = if (sure) Color(0xFFFFF1CF) else Color(0xFF8A1F10), textAlign = TextAlign.Center))
    }
}

/** PWA .chip on paper: a small pill; chosen = gold. */
@Composable
internal fun PaperChip(label: String, selected: Boolean, enabled: Boolean = true, change: () -> Unit) {
    val tap = roomTap(Sfx.CLICK, .14f, 1.2f)
    // On paper a chip is a small stamp too (owner, 16.12): faint blue until chosen, then red with a light ink wash.
    if (!LocalLeatherButtons.current) return StampButton(label, if (selected) Stamp.PICKED else Stamp.FAINT, { tap(); change() },
        enabled = enabled, textSize = 15f, minHeight = 36.dp, caps = false, selected = selected)
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.alpha(if (enabled) 1f else .5f).background(if (selected) Color(0xFFF4D38A) else Color(0x80FFFAEB), shape)
        .border(1.dp, if (selected) Color(0xFF8C5A1E) else Color(0x805A3714), shape)
        .toggleable(value = selected, enabled = enabled, role = Role.Checkbox) { tap(); change() }
        .padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(label, style = paperInk.copy(fontFamily = roomHand, fontSize = 16.sp, fontWeight = FontWeight.Bold))
    }
}

/** A field that opens a picker instead of a keyboard (PWA .pick in the journal): same cream box, dashed edge. */
@Composable
internal fun PaperPickField(value: String?, placeholder: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tap = roomTap(Sfx.CLICK, .14f, 1.1f)
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.fillMaxWidth().padding(bottom = 6.dp)
        .paperPress(label = placeholder) { tap(); onClick() }
        .token(Token.FIELD, painted = Modifier.background(Color(0xD9FFFAEC), shape).drawBehind {
            drawRoundRect(Brush.verticalGradient(0f to Color(0x2E5A3214), .25f to Color.Transparent, endY = size.height),
                cornerRadius = CornerRadius(8.dp.toPx()))
            drawRoundRect(Color(0x997A4A22), cornerRadius = CornerRadius(8.dp.toPx()),
                style = Stroke(1.dp.toPx()))
        })
        .heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
        // Same frame and ink as a typed field (PaperField), so a form reads as one sheet.
        Text(value ?: placeholder, style = paperInk.copy(fontSize = 18.sp,
            color = if (value == null) Color(0x995A3416) else Color(0xFF3B2410)))
    }
}

/** PWA #toast: a dark plate with a thin gold edge above the bottom bar, instead of the stock Snackbar. */
@Composable
internal fun PaperToast(message: String) {
    Box(Modifier.fillMaxWidth().padding(bottom = 130.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 330.dp).background(Color(0xEB140A04), RoundedCornerShape(8.dp))
            .border(1.dp, Color(0xFFD9A443), RoundedCornerShape(8.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(message, style = paperInk.copy(fontSize = 15.sp, color = Color(0xFFF3E9D7), textAlign = TextAlign.Center))
        }
    }
}

/** A pickable line in a paper list (search hits, games): ruled underneath, a brass «›» shows it opens. */
@Composable
internal fun PaperListRow(title: String, sub: String = "", enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    val tap = roomTap(Sfx.CLICK, .14f, 1.1f)
    Row(Modifier.fillMaxWidth().alpha(if (enabled) 1f else .55f)
        .then(if (onClick != null) Modifier.paperPress(enabled) { tap(); onClick() } else Modifier)
        .drawBehind { drawLine(Color(0x407A4A22), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
        .padding(horizontal = 4.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = paperInk.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold))
            if (sub.isNotBlank()) Text(sub, style = paperInk.copy(fontSize = 15.sp, color = Color(0xFF5E3412)))
        }
        if (onClick != null) Text("›", style = paperInk.copy(fontFamily = roomKurale, fontSize = 22.sp, color = Color(0xFF9C6A1C)))
    }
}

/**
 * A check box drawn by hand on the paper (owner, 12.12: «галочка в стиле пометки ручкой»): an ink square a bit
 * uneven, and a quick pen tick that is written stroke by stroke when checked and fades when cleared.
 */
@Composable
internal fun PaperCheck(label: String, checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val tap = roomTap(Sfx.PAGE, .22f, 1.2f)
    val ink by androidx.compose.animation.core.animateFloatAsState(if (checked) 1f else 0f,
        androidx.compose.animation.core.tween(if (checked) 260 else 160), label = "tick")
    Row(modifier.paperPress(role = androidx.compose.ui.semantics.Role.Checkbox) { tap(); onToggle() }
        .semantics { stateDescription = if (checked) "включён" else "выключен" }
        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Canvas(Modifier.size(30.dp)) {
            val w = size.width; val pen = Color(0xFF2A1A3E)
            val box = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * .14f, w * .22f); cubicTo(w * .4f, w * .18f, w * .62f, w * .2f, w * .84f, w * .19f)
                cubicTo(w * .85f, w * .42f, w * .83f, w * .64f, w * .85f, w * .86f)
                cubicTo(w * .6f, w * .87f, w * .38f, w * .85f, w * .15f, w * .87f)
                cubicTo(w * .13f, w * .64f, w * .16f, w * .42f, w * .13f, w * .2f)
            }
            drawPath(box, pen.copy(alpha = .75f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round))
            if (ink > 0f) {
                val tick = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * .22f, w * .5f); quadraticTo(w * .34f, w * .6f, w * .44f, w * .78f)
                    quadraticTo(w * .62f, w * .38f, w * 1.02f, w * .02f)
                }
                val m = android.graphics.PathMeasure(tick.asAndroidPath(), false)
                val part = android.graphics.Path(); m.getSegment(0f, m.length * ink, part, true)
                drawPath(part.asComposePath(), pen, style = androidx.compose.ui.graphics.drawscope.Stroke(2.6f.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
        Text(label, Modifier.padding(start = 8.dp), style = paperInk.copy(fontFamily = roomHand, fontSize = 19.sp, color = Color(0xFF3B2410)))
    }
}

package app.nastolki.prototype.ui

import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.abs

/** Screens change slowly and softly (owner, 22.12: «медленней, плавнее»): ms for a sheet to be laid down and taken away. */
internal const val SHEET_IN = 620
internal const val SHEET_OUT = 420

/** Runs fast at first and lies down gently; played backwards it lifts gently and leaves fast. */
internal val softEase = CubicBezierEasing(.25f, .7f, .2f, 1f)

/** The way of one screen in and out: [at] runs evenly from 0 to 1 and back, whoever draws it bends it. */
internal class Passage(start: Float) {
    val at = Animatable(start)
    var leaving by mutableStateOf(false)
    val eased get() = softEase.transform(at.value.coerceIn(0f, 1f))
}

internal val LocalPassage = compositionLocalOf<Passage?> { null }

private class Stay<T>(val what: T, val passage: Passage)

/**
 * Shows [content] for [target] and lets it come and go: what has been closed stays until it is out of sight.
 * What is there from the first moment stands in place at once.
 */
@Composable
internal fun <T : Any> Passing(target: T?, enter: (T) -> Int = { SHEET_IN }, leave: (T) -> Int = { SHEET_OUT }, content: @Composable (T) -> Unit) {
    val stays = remember { mutableStateListOf<Stay<T>>().apply { if (target != null) add(Stay(target, Passage(1f))) } }
    LaunchedEffect(target) {
        stays.forEach { it.passage.leaving = it.what != target }
        if (target != null && stays.none { it.what == target }) stays.add(Stay(target, Passage(0f)))
    }
    stays.toList().forEach { stay ->
        key(stay) {
            val passage = stay.passage
            LaunchedEffect(passage.leaving) {
                val aim = if (passage.leaving) 0f else 1f
                val whole = if (passage.leaving) leave(stay.what) else enter(stay.what)
                passage.at.animateTo(aim, tween((whole * abs(aim - passage.at.value)).toInt(), easing = LinearEasing))
                if (passage.leaving) stays.remove(stay)
            }
            CompositionLocalProvider(LocalPassage provides passage) { content(stay.what) }
        }
    }
}

/** The passage of a sheet in a window of its own: the room behind it darkens with it, and a leaving one lets every tap through. */
@Composable
internal fun rememberSheetPassage(): Passage {
    val given = LocalPassage.current
    val passage = given ?: remember { Passage(0f) }
    if (given == null) LaunchedEffect(Unit) { passage.at.animateTo(1f, tween(SHEET_IN, easing = LinearEasing)) }
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    LaunchedEffect(window) {
        val dim = window?.attributes?.dimAmount ?: return@LaunchedEffect
        window.setWindowAnimations(0)
        snapshotFlow { passage.eased }.collect { window.setDimAmount(dim * it) }
    }
    LaunchedEffect(window, passage.leaving) {
        val through = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (passage.leaving) window?.addFlags(through) else window?.clearFlags(through)
    }
    return passage
}

/** The sheet is laid on the table: it slides up from the edge and straightens out of a slight [turn]. */
internal fun Modifier.laid(passage: Passage, turn: Float = -3f): Modifier = graphicsLayer {
    val k = passage.eased
    translationY = (1f - k) * size.height * .3f
    rotationZ = (1f - k) * turn
    alpha = (passage.at.value * 2.4f).coerceIn(0f, 1f)
}

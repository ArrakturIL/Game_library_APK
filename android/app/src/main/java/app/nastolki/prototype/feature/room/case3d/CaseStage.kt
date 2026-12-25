package app.nastolki.prototype.feature.room.case3d

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.nastolki.prototype.feature.room.home3d.printed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/** Room around the words for the tails that hang out of the line. */
private val MARGIN = 8.dp
private const val SHARP = 1.5f

/** The 3D case on the screen, [size] pixels large: it draws itself, the layout only keeps the places and the touches. */
internal data class CaseStage(val scene: CaseScene, val size: IntSize, val frame: CaseTimeline.Frame) {
    val aspect get() = size.width.toFloat() / size.height

    fun spot(at: LayoutCoordinates, margin: Float = 0f): CaseSpot {
        val from = at.positionInRoot()
        return CaseSpot((from.x - margin) / size.width, (from.y - margin) / size.height,
            (at.size.width + 2 * margin) / size.width, (at.size.height + 2 * margin) / size.height)
    }
}

/** Null when there is no 3D case: then the painted one is drawn. */
internal val LocalCaseStage = compositionLocalOf<CaseStage?> { null }

/** [part] of the model stands where this element is laid out, and the element itself is not drawn. */
@Composable
internal fun Modifier.caseModel(part: CasePart): Modifier {
    val stage = LocalCaseStage.current ?: return this
    DisposableEffect(stage.scene, part) { onDispose { stage.scene.put(part, null) } }
    return onGloballyPositioned { stage.scene.put(part, stage.spot(it)) }.drawWithContent { }
}

/** The words of this element lie on the felt as a picture; over the model Compose draws nothing. */
@Composable
internal fun Modifier.casePrint(part: CasePart): Modifier {
    val stage = LocalCaseStage.current ?: return this
    val scene = stage.scene
    val layer = rememberGraphicsLayer()
    val drawn = remember { Channel<Unit>(Channel.CONFLATED) }
    val margin = with(LocalDensity.current) { MARGIN.toPx() }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(scene, layer) {
        var shown: Bitmap? = null
        for (again in drawn) try {
            val next = layer.toImageBitmap().asAndroidBitmap().let { withContext(Dispatchers.Default) { printed(it) } }
            if (shown?.sameAs(next) != true) { shown = next; scene.print(part, next) }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    DisposableEffect(scene, part) { onDispose { scene.put(part, null) } }
    return onGloballyPositioned { scene.put(part, stage.spot(it, margin)) }.graphicsLayer().drawWithContent {
        layer.record(IntSize(ceil((size.width + 2 * margin) * SHARP).toInt(), ceil((size.height + 2 * margin) * SHARP).toInt())) {
            scale(SHARP, SHARP, Offset.Zero) { translate(margin, margin) { this@drawWithContent.drawContent() } }
        }
        drawn.trySend(Unit)
        if (failed) drawContent()
    }
}

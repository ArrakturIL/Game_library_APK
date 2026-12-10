package app.nastolki.prototype

import kotlin.math.abs

internal class CaseLayout(private val width: Float, private val height: Float, private val density: Float) {
    private val imageAspect = 806f / 1050f
    val caseWidth = minOf(width * .78f, height * .75f * imageAspect)
    val caseHeight = caseWidth / imageAspect
    val handleWidth = minOf(34f * density, caseWidth * .12f)
    val handleHeight = handleWidth * (74f / 34f)
    val mountOverlap = handleWidth * (7f / 34f)
    private val openLeft = (width - caseWidth) / 2f
    private val closedLeft = width - minOf(20f * density, caseWidth * .08f)
    val travel = closedLeft - openLeft

    fun left(progress: Float): Float = closedLeft - travel * progress.coerceIn(0f, 1f)
    fun handleLeft(progress: Float): Float = left(progress) - handleWidth + mountOverlap

    fun canGrab(progress: Float, x: Float, y: Float): Boolean {
        val hitPadding = 10f * density
        val overHandle = x in (handleLeft(progress) - hitPadding)..(left(progress) + hitPadding) &&
            abs(y - height / 2f) <= handleHeight / 2f + hitPadding
        val overCase = progress > .1f && x in left(progress)..(left(progress) + caseWidth) &&
            abs(y - height / 2f) <= caseHeight / 2f
        return overHandle || overCase
    }
}

package com.marktime.core.watermark

/**
 * Pure-Kotlin line stacking math shared by [WatermarkRenderer] and JVM unit tests.
 *
 * Every watermark line is measured by its own [android.text.StaticLayout] height. Lines are
 * stacked top-to-bottom with a non-negative gap (`spacingAfter`) between neighbours only; the
 * last line never contributes a trailing gap to the block height. Keeping this arithmetic in a
 * plain object makes it impossible for the renderer to derive the draw Y from a second, drifting
 * formula (the old code accumulated height in one pass and advanced a separate cursor in another).
 */
object WatermarkLineLayout {

    /** Top offset (relative to the text block) of every line, in the same unit as the inputs. */
    fun lineTops(heights: List<Float>, spacingAfter: List<Float>): List<Float> {
        require(spacingAfter.isEmpty() || spacingAfter.size == heights.size) {
            "heights (${heights.size}) and spacingAfter (${spacingAfter.size}) must have the same size"
        }
        val tops = ArrayList<Float>(heights.size)
        var cursor = 0f
        for (i in heights.indices) {
            tops.add(cursor)
            cursor += heights[i].coerceAtLeast(0f)
            if (i < heights.lastIndex) cursor += spacingAfter.getOrElse(i) { 0f }.coerceAtLeast(0f)
        }
        return tops
    }

    /** Total height of the text block: top of the last line plus its owned height. */
    fun blockHeight(heights: List<Float>, spacingAfter: List<Float>): Float {
        if (heights.isEmpty()) return 0f
        val tops = lineTops(heights, spacingAfter)
        return tops.last() + heights.last().coerceAtLeast(0f)
    }

    /**
     * Pairs of line indices whose vertical ranges intersect by more than [epsilon].
     * A correct layout returns an empty list for every template and font size.
     */
    fun overlappingPairs(
        heights: List<Float>,
        spacingAfter: List<Float>,
        epsilon: Float = 0.001f
    ): List<Pair<Int, Int>> {
        val tops = lineTops(heights, spacingAfter)
        val overlaps = ArrayList<Pair<Int, Int>>()
        for (i in heights.indices) {
            val bottom = tops[i] + heights[i]
            for (j in i + 1 until heights.size) {
                if (tops[j] < bottom - epsilon) overlaps.add(i to j)
            }
        }
        return overlaps
    }

    /**
     * Single text run for a line: an optional label is rendered exactly once, followed by one
     * separating space and the resolved body. Never pre-concatenate the body into the label.
     */
    fun composeText(label: String, body: String): String =
        if (label.isEmpty()) body else "$label $body"
}

package com.marktime.core.watermark

import com.marktime.core.model.RenderContext
import com.marktime.core.model.WatermarkSpec
import com.marktime.core.watermark_model.BuiltinTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM regression tests for watermark line stacking. Canvas/TextPaint cannot be constructed on
 * the host JVM, so line heights are simulated with a conservative glyph box (1.25 * font px —
 * above Android's typical StaticLayout height). The stacking contract itself is production code
 * in [WatermarkLineLayout], used by [WatermarkRenderer].
 */
class WatermarkLineLayoutTest {

    private val context = RenderContext(
        nowMillis = 1798118041000L,
        locationText = "徐汇滨江",
        latitude = 31.1805,
        longitude = 121.4637,
        projectName = "滨江项目",
        note = "底板验收",
        weatherText = "晴",
    )

    private val shortSides = listOf(1080f, 1440f, 2400f, 3000f)

    private fun visualLines(spec: WatermarkSpec, shortSide: Float): List<Triple<String, Float, Float>> =
        spec.lines.mapNotNull { line ->
            val (label, body) = PlaceholderResolver.lineDisplayText(line, context)
            if (body.isBlank()) return@mapNotNull null
            // A wrapped glyph box adds width-based line breaks on top of the row count; 1.25
            // already exceeds the single-row StaticLayout height at these sizes.
            val height = shortSide * line.style.textSizeSpRatio * 1.25f
            Triple(WatermarkLineLayout.composeText(label, body), height, shortSide * line.style.textSizeSpRatio)
        }

    @Test
    fun everyBuiltinTemplateStacksLinesWithoutVerticalOverlap() {
        assertTrue("expected the 9 built-in templates", BuiltinTemplates.all.size >= 9)
        for (spec in BuiltinTemplates.all) {
            for (shortSide in shortSides) {
                val lines = visualLines(spec, shortSide)
                if (lines.size < 2) continue
                val heights = lines.map { it.second }
                val spacing = lines.indices.map { i ->
                    if (i == lines.lastIndex) 0f
                    else shortSide * spec.lineSpacingRatio * (lines[i].third / shortSide)
                }
                val tops = WatermarkLineLayout.lineTops(heights, spacing)
                for (i in 1 until tops.size) {
                    assertTrue(
                        "${spec.id}@$shortSide line $i top ${tops[i]} overlaps line ${i - 1} bottom ${tops[i - 1] + heights[i - 1]}",
                        tops[i] >= tops[i - 1] + heights[i - 1] - 0.001f
                    )
                }
                assertEquals(emptyList<Pair<Int, Int>>(), WatermarkLineLayout.overlappingPairs(heights, spacing))
                val total = WatermarkLineLayout.blockHeight(heights, spacing)
                assertEquals(tops.last() + heights.last(), total, 0.01f)
                assertTrue(
                    "${spec.id}@$shortSide last line extends past block height",
                    total >= tops.last() + heights.last() - 0.01f
                )
            }
        }
    }

    @Test
    fun negativeOrTinySpacingCannotCollapseLines() {
        val heights = listOf(10f, 30f)
        val spacing = listOf(-100f, 0f)
        val tops = WatermarkLineLayout.lineTops(heights, spacing)
        assertEquals(listOf(0f, 10f), tops)
        assertEquals(40f, WatermarkLineLayout.blockHeight(heights, spacing), 0.001f)
        assertTrue(WatermarkLineLayout.overlappingPairs(heights, spacing).isEmpty())
    }

    @Test
    fun blockHeightIncludesOnlyInteriorGaps() {
        val heights = listOf(10f, 10f, 10f)
        val spacing = listOf(5f, 7f, 999f)
        assertEquals(listOf(0f, 15f, 32f), WatermarkLineLayout.lineTops(heights, spacing))
        assertEquals(42f, WatermarkLineLayout.blockHeight(heights, spacing), 0.001f)
    }

    @Test
    fun eachResolvedLineAppearsExactlyOnce() {
        for (spec in BuiltinTemplates.all) {
            val lines = visualLines(spec, 1440f)
            for ((text, _, _) in lines) {
                assertTrue("${spec.id} produced blank line text", text.isNotBlank())
                assertFalse("${spec.id} leaked an unresolved placeholder: $text", text.contains("{date}") || text.contains("{time}"))
            }
            val texts = lines.map { it.first }
            assertEquals("${spec.id} drew a duplicate line: $texts", texts.size, texts.toSet().size)
        }
    }

    @Test
    fun placeholderValuesAreSubstitutedForEveryTemplate() {
        val joined = BuiltinTemplates.all.joinToString("|") { spec ->
            visualLines(spec, 1440f).joinToString("|") { it.first }
        }
        assertTrue(joined.contains("徐汇滨江"))
        assertTrue(joined.contains("滨江项目"))
    }

    @Test
    fun labeledLineRendersLabelOnceBeforeBody() {
        val text = WatermarkLineLayout.composeText("DATE", "2026.12.24")
        assertEquals("DATE 2026.12.24", text)
        assertEquals(1, Regex("DATE").findAll(text).count())
        assertEquals(1, Regex("2026.12.24").findAll(text).count())
        assertEquals("body only", WatermarkLineLayout.composeText("", "body only"))
    }
}

package com.marktime.core.watermark

import com.marktime.core.model.RenderContext
import com.marktime.core.model.WatermarkLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class PlaceholderResolverTest {

    private val nowMillis: Long = LocalDateTime.of(2026, 12, 24, 20, 15, 30)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    private fun context(
        location: String = "",
        latitude: Double? = null,
        longitude: Double? = null,
        project: String = "",
        note: String = "",
        weather: String = "",
        custom: Map<String, String> = emptyMap()
    ): RenderContext = RenderContext(
        nowMillis = nowMillis,
        locationText = location,
        latitude = latitude,
        longitude = longitude,
        projectName = project,
        note = note,
        weatherText = weather,
        customValues = custom
    )

    @Test
    fun resolvesDateAndTimePlaceholders() {
        val ctx = context()
        assertEquals("2026.12.24", PlaceholderResolver.resolve("{date}", ctx))
        assertEquals("20:15:30", PlaceholderResolver.resolve("{time}", ctx))
        assertEquals("2026.12.24 20:15", PlaceholderResolver.resolve("{datetime}", ctx))
        assertEquals("周四", PlaceholderResolver.resolve("{weekday}", ctx))
    }

    @Test
    fun resolvesLocationAndLatLng() {
        val shanghai = context(latitude = 31.2304, longitude = 121.4737)
        assertEquals("31.2304°N, 121.4737°E", PlaceholderResolver.resolve("{latlng}", shanghai))
        assertEquals("地点 上海", PlaceholderResolver.resolve("地点 {location}", context(location = "上海")))
        val southern = context(latitude = -33.8688, longitude = -70.6693)
        assertEquals("33.8688°S, 70.6693°W", PlaceholderResolver.resolve("{latlng}", southern))
    }

    @Test
    fun latLngFallsBackToLocationWithoutNull() {
        val withLocation = context(location = "杭州西湖")
        assertEquals("杭州西湖", PlaceholderResolver.resolve("{latlng}", withLocation))
        val empty = context()
        val resolved = PlaceholderResolver.resolve("{latlng}", empty)
        assertEquals("", resolved)
        assertFalse(resolved.contains("null"))
        assertFalse(PlaceholderResolver.resolve("地点：{location}", empty).contains("null"))
    }

    @Test
    fun cleansUpExtraSpacesWhenPlaceholderIsEmpty() {
        val emptyLocation = context(location = "   ")
        assertEquals("地点", PlaceholderResolver.resolve("地点 {location} ", emptyLocation))
        assertEquals("上海 2026.12.24", PlaceholderResolver.resolve("上海   {date}", context()))
        assertEquals("项目：", PlaceholderResolver.resolve("项目：{project}", context()))
    }

    @Test
    fun resolvesOtherPlaceholdersAndCustomValues() {
        val ctx = context(
            project = "滨江项目",
            note = "底板验收",
            weather = "晴",
            custom = mapOf("sn" to "A-001")
        )
        assertEquals("滨江项目", PlaceholderResolver.resolve("{project}", ctx))
        assertEquals("底板验收", PlaceholderResolver.resolve("{note}", ctx))
        assertEquals("晴", PlaceholderResolver.resolve("{weather}", ctx))
        assertEquals("A-001", PlaceholderResolver.resolve("{custom:sn}", ctx))
        assertEquals("", PlaceholderResolver.resolve("{custom:missing}", ctx))
        assertEquals("SN A-001", PlaceholderResolver.resolve("SN {custom:sn}", ctx))
    }

    @Test
    fun keepsUnknownPlaceholdersAsIs() {
        val ctx = context()
        assertEquals("x {unknown} y", PlaceholderResolver.resolve("x {unknown} y", ctx))
        assertEquals("{foo:bar}", PlaceholderResolver.resolve("{foo:bar}", ctx))
        assertEquals("{date", PlaceholderResolver.resolve("{date", ctx))
    }

    @Test
    fun serialNumberIsSixDigitsFromEpochSeconds() {
        val expected = String.format(Locale.US, "%06d", (nowMillis / 1000L) % 1_000_000L)
        assertEquals(expected, PlaceholderResolver.resolve("{sn}", context()))
        assertEquals(6, PlaceholderResolver.resolve("{sn}", context()).length)
    }

    @Test
    fun lineDisplayTextCombinesLabelAndBody() {
        val ctx = context(location = "杭州", project = "滨江")
        val labeled = WatermarkLine(id = "line-1", label = "地点", templateText = "{location}")
        assertEquals("地点" to "杭州", PlaceholderResolver.lineDisplayText(labeled, ctx))

        val unlabeled = WatermarkLine(id = "line-2", templateText = "{project} · {date}")
        assertEquals("" to "滨江 · 2026.12.24", PlaceholderResolver.lineDisplayText(unlabeled, ctx))

        val withPrefix = WatermarkLine(id = "line-3", prefix = "拍摄于 ", templateText = "{location}")
        assertEquals("" to "拍摄于 杭州", PlaceholderResolver.lineDisplayText(withPrefix, ctx))
    }

    @Test
    fun lineDisplayTextIsEmptyWhenTemplateOrResolvedTextIsBlank() {
        val ctx = context(location = "")
        val noTemplate = WatermarkLine(id = "line-4", label = "备注", templateText = "")
        assertEquals("备注" to "", PlaceholderResolver.lineDisplayText(noTemplate, ctx))

        val emptyLocation = WatermarkLine(id = "line-5", label = "地点", templateText = "{location}")
        assertEquals("地点" to "", PlaceholderResolver.lineDisplayText(emptyLocation, ctx))
    }
}

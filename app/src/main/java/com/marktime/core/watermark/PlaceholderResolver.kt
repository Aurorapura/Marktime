package com.marktime.core.watermark

import com.marktime.core.model.RenderContext
import com.marktime.core.model.WatermarkLine
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * 水印文案占位符解析。
 *
 * 纯 Kotlin / java.time 实现，不依赖任何 android.*，可在普通 JVM 单元测试中直接运行。
 * 未识别的 `{xxx}` 会原样保留；可识别但值为空的占位符替换为空串，并顺带清理多余空格。
 */
object PlaceholderResolver {

    private val DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.US)
    private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
    private val DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm", Locale.US)
    private val PLACEHOLDER = Regex("\\{([^{}]+)\\}")
    private val MULTI_SPACE = Regex("[ \\t\\u3000]{2,}")
    private val WEEKDAYS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    /**
     * 解析文本中的水印占位符。
     *
     * 支持：{date} {time} {datetime} {weekday} {location} {latlng} {project} {note}
     * {weather} {sn} {custom:key}。
     */
    fun resolve(text: String, context: RenderContext): String {
        if (text.isEmpty()) return text
        val dateTime = Instant.ofEpochMilli(context.nowMillis).atZone(ZoneId.systemDefault())
        val substituted = PLACEHOLDER.replace(text) { match ->
            val key = match.groupValues[1]
            when {
                key == "date" -> DATE_FORMATTER.format(dateTime)
                key == "time" -> TIME_FORMATTER.format(dateTime)
                key == "datetime" -> DATETIME_FORMATTER.format(dateTime)
                key == "weekday" -> WEEKDAYS[dateTime.dayOfWeek.value - 1]
                key == "location" -> context.locationText
                key == "latlng" -> formatLatLng(context)
                key == "project" -> context.projectName
                key == "note" -> context.note
                key == "weather" -> context.weatherText
                key == "sn" -> String.format(
                    Locale.US,
                    "%06d",
                    Math.floorMod(context.nowMillis / 1000L, 1_000_000L)
                )
                key.startsWith("custom:") -> context.customValues[key.removePrefix("custom:")].orEmpty()
                else -> match.value
            }
        }
        return cleanupWhitespace(substituted)
    }

    /**
     * 返回 (label 文案, 正文文案)。
     *
     * 正文：templateText 为空时为空串；templateText 非空时解析 templateText，若 prefix 非空且
     * templateText 尚未以 prefix 开头，则把 prefix 作为字面量前置（避免重复前缀）。
     * label 只做 trim，不解析占位符。
     */
    fun lineDisplayText(line: WatermarkLine, context: RenderContext): Pair<String, String> {
        val labelText = line.label.trim()
        val template = line.templateText
        if (template.isEmpty()) return labelText to ""
        val prefix = line.prefix
        val rawBody = if (prefix.isNotEmpty() && !template.startsWith(prefix)) {
            prefix + template
        } else {
            template
        }
        return labelText to resolve(rawBody, context).trim()
    }

    private fun formatLatLng(context: RenderContext): String {
        val lat = context.latitude
        val lon = context.longitude
        if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) {
            return context.locationText
        }
        val latAbs = abs(lat).coerceIn(0.0, 90.0)
        val lonAbs = abs(lon).coerceIn(0.0, 180.0)
        val latDir = if (lat < 0) "S" else "N"
        val lonDir = if (lon < 0) "W" else "E"
        return String.format(Locale.US, "%.4f°%s, %.4f°%s", latAbs, latDir, lonAbs, lonDir)
    }

    private fun cleanupWhitespace(text: String): String {
        if (text.isEmpty()) return text
        return text.split('\n')
            .joinToString("\n") { line ->
                line.replace(MULTI_SPACE, " ").trim(' ', '\t', '\u3000', '\r')
            }
            .trim('\n', '\r')
    }
}

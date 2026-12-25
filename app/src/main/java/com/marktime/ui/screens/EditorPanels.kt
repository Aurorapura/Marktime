package com.marktime.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.marktime.core.model.SceneMode
import com.marktime.core.model.TextStyleSpec
import com.marktime.core.model.WatermarkAnchor
import com.marktime.core.model.WatermarkSpec
import com.marktime.ui.components.ChipToggle
import com.marktime.ui.components.MarktimeButton
import com.marktime.ui.components.MarktimeButtonStyle
import com.marktime.ui.components.MarktimeSlider
import com.marktime.ui.components.MarktimeSwitch
import com.marktime.ui.components.MarktimeTextField
import com.marktime.ui.components.OverlineLabel
import com.marktime.ui.theme.LabelLarge
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MonoSmall
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun WatermarkSpec.mapStyles(f: (TextStyleSpec) -> TextStyleSpec): WatermarkSpec =
    copy(lines = lines.map { it.copy(style = f(it.style)) })

private fun parseHexOrNull(hex: String): Color? = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull()

// ====================================================================== 内容
@Composable
fun ContentPanel(
    watermark: WatermarkSpec,
    templates: List<WatermarkSpec>,
    scene: SceneMode,
    onSelectTemplate: (WatermarkSpec) -> Unit,
    onChange: (WatermarkSpec) -> Unit,
    onPickLogo: () -> Unit,
    onSaveAsTemplate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Marktime.colors
    var activeLine by remember(watermark.id) { mutableIntStateOf(watermark.lines.lastIndex.coerceAtLeast(0)) }
    Column(modifier.fillMaxWidth()) {
        OverlineLabel("水印模板")
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 8.dp)) {
            items(items = templates, key = { it.id }) { t ->
                val selected = t.id == watermark.id
                Column(
                    Modifier.width(116.dp).height(58.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (selected) colors.accent.copy(alpha = 0.08f) else Color.Transparent)
                        .border(1.dp, if (selected) colors.accent else colors.outline.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                        .clickable { onSelectTemplate(t) }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        t.name, style = LabelLarge, color = if (selected) colors.accent else colors.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (t.sceneMode == SceneMode.WORK) "WORK · 工作" else "LIFE · 生活",
                        style = MonoSmall.copy(fontSize = 9.sp), color = colors.onSurface.copy(alpha = 0.5f),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("显示此水印", style = LabelLarge, color = colors.onSurface)
                Text("关闭后仍保留模板，只隐藏叠加层", style = MonoSmall, color = colors.onSurface.copy(alpha = 0.5f))
            }
            MarktimeSwitch(checked = watermark.enabled, onCheckedChange = { onChange(watermark.copy(enabled = it)) })
        }
        Spacer(Modifier.height(10.dp))
        OverlineLabel("水印文字")
        Spacer(Modifier.height(4.dp))
        watermark.lines.forEachIndexed { i, line ->
            MarktimeTextField(
                value = line.templateText,
                onValueChange = { text ->
                    onChange(watermark.copy(lines = watermark.lines.mapIndexed { j, l -> if (j == i) l.copy(templateText = text) else l }))
                },
                placeholder = line.label.ifBlank { "第 ${i + 1} 行" },
                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) activeLine = i },
            )
        }
        if (watermark.lines.isEmpty()) {
            Text(
                "该模板没有文字行，可添加 Logo 或更换模板。",
                style = MonoSmall, color = colors.onSurface.copy(alpha = 0.5f),
            )
        }
        Spacer(Modifier.height(10.dp))
        OverlineLabel("占位符 · 自动替换")
        Spacer(Modifier.height(4.dp))
        val tokens = if (scene == SceneMode.WORK) {
            listOf("{project}", "{date}", "{note}", "{location}", "{weekday}", "{datetime}", "{sn}", "{custom:key}")
        } else {
            listOf("{date}", "{time}", "{datetime}", "{weekday}", "{location}", "{weather}", "{latlng}", "{note}")
        }
        tokens.chunked(3).forEach { rowTokens ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                rowTokens.forEach { tok ->
                    ChipToggle(label = tok, selected = false, onClick = {
                        if (watermark.lines.isNotEmpty()) {
                            val idx = activeLine.coerceIn(0, watermark.lines.lastIndex)
                            onChange(
                                watermark.copy(
                                    lines = watermark.lines.mapIndexed { j, l ->
                                        if (j == idx) l.copy(templateText = l.templateText + tok) else l
                                    },
                                ),
                            )
                        }
                    })
                }
            }
        }
        Text(
            "点击输入框后再点占位符，会追加到该行。",
            style = MonoSmall, color = colors.onSurface.copy(alpha = 0.42f),
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.height(12.dp))
        OverlineLabel("标识 Logo")
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (watermark.logoPath.isNullOrBlank()) "未添加 Logo" else "已添加本地 Logo",
                    style = LabelLarge, color = colors.onSurface,
                )
                Text(
                    if (watermark.logoPath.isNullOrBlank()) "建议使用透明底 PNG，按短边比例缩放。"
                    else watermark.logoPath.substringAfterLast('/'),
                    style = MonoSmall, color = colors.onSurface.copy(alpha = 0.5f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            MarktimeButton(
                text = if (watermark.logoPath.isNullOrBlank()) "选择图片" else "更换",
                onClick = onPickLogo,
                style = MarktimeButtonStyle.OUTLINED,
            )
            if (!watermark.logoPath.isNullOrBlank()) {
                MarktimeButton(text = "移除", onClick = { onChange(watermark.copy(logoPath = null)) }, style = MarktimeButtonStyle.TEXT)
            }
        }
        Spacer(Modifier.height(8.dp))
        MarktimeButton(
            text = "把当前水印存为自定义模板",
            onClick = onSaveAsTemplate,
            style = MarktimeButtonStyle.TEXT,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ====================================================================== 样式
@Composable
fun StylePanel(watermark: WatermarkSpec, onChange: (WatermarkSpec) -> Unit, modifier: Modifier = Modifier) {
    val colors = Marktime.colors
    val first = watermark.lines.firstOrNull()?.style ?: TextStyleSpec()
    // 外部 colorHex 变化（包括点色块）时同步输入框；用户正在手输但 colorHex 未变时保留草稿。
    var customHex by remember(watermark.id, first.colorHex) { mutableStateOf(first.colorHex) }
    var hexError by remember(watermark.id) { mutableStateOf(false) }
    var scale by remember(watermark.id) { mutableFloatStateOf(1f) }
    val baseSizes = remember(watermark.id) { watermark.lines.map { it.style.textSizeSpRatio } }
    val opacity = first.opacity.coerceIn(0.15f, 1f)
    val palette = listOf(
        "#FFF6E6", "#E8B86D", "#D9772E", "#B4553C", "#15130F", "#4A4A4A",
        "#8FA6B8", "#6F7F5B", "#CDBB96", "#5A3E2B", "#E6B7B7", "#FFFFFF",
    )
    Column(modifier.fillMaxWidth()) {
        OverlineLabel("文字颜色")
        Spacer(Modifier.height(6.dp))
        palette.chunked(6).forEach { rowItems ->
            Row(Modifier.fillMaxWidth()) {
                rowItems.forEach { hex ->
                    val selected = first.colorHex.equals(hex, ignoreCase = true)
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(4.dp))
                            .clickable {
                                customHex = hex
                                hexError = false
                                onChange(watermark.mapStyles { it.copy(colorHex = hex) })
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(32.dp).clip(RoundedCornerShape(4.dp)).background(parseHexOrNull(hex) ?: Color.White)
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) colors.accent else colors.outline.copy(alpha = 0.5f),
                                    RoundedCornerShape(4.dp),
                                ),
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MarktimeTextField(
                value = customHex,
                onValueChange = { customHex = it; hexError = false },
                placeholder = "#RRGGBB",
                modifier = Modifier.weight(1f),
                textStyle = MonoSmall,
            )
            Spacer(Modifier.width(8.dp))
            MarktimeButton(text = "应用", style = MarktimeButtonStyle.OUTLINED, onClick = {
                val hex = customHex.trim()
                if (Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$").matches(hex)) {
                    onChange(watermark.mapStyles { it.copy(colorHex = hex) })
                    hexError = false
                } else {
                    hexError = true
                }
            })
        }
        if (hexError) {
            Text("请输入 #RRGGBB 或 #AARRGGBB 形式的色值", style = MonoSmall, color = colors.accent)
        }
        Spacer(Modifier.height(8.dp))

        // font size — relative to each line's original ratio so hierarchy is kept
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字号", style = LabelLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
            Text(String.format(Locale.US, "×%.2f", scale), style = MonoSmall, color = colors.onSurface.copy(alpha = 0.6f))
        }
        MarktimeSlider(
            value = scale,
            onValueChange = { v ->
                scale = v
                onChange(
                    watermark.copy(
                        lines = watermark.lines.mapIndexed { i, l ->
                            l.copy(style = l.style.copy(textSizeSpRatio = ((baseSizes.getOrNull(i) ?: 0.032f) * v).coerceIn(0.012f, 0.16f)))
                        },
                    ),
                )
            },
            valueRange = 0.5f..2.2f,
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("不透明度", style = LabelLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
            Text("${(opacity * 100).roundToInt()}%", style = MonoSmall, color = colors.onSurface.copy(alpha = 0.6f))
        }
        MarktimeSlider(
            value = opacity,
            onValueChange = { v -> onChange(watermark.mapStyles { it.copy(opacity = v) }) },
            valueRange = 0.15f..1f,
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("文字阴影", style = LabelLarge, color = colors.onSurface)
                Text("让水印压在亮部时仍然可读", style = MonoSmall, color = colors.onSurface.copy(alpha = 0.5f))
            }
            MarktimeSwitch(
                checked = watermark.lines.any { it.style.shadowEnabled },
                onCheckedChange = { on -> onChange(watermark.mapStyles { it.copy(shadowEnabled = on) }) },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("文字描边", style = LabelLarge, color = colors.onSurface)
                Text("极细描边，适合复杂背景", style = MonoSmall, color = colors.onSurface.copy(alpha = 0.5f))
            }
            MarktimeSwitch(
                checked = watermark.lines.any { it.style.strokeEnabled },
                onCheckedChange = { on -> onChange(watermark.mapStyles { it.copy(strokeEnabled = on) }) },
            )
        }
        if (watermark.lines.any { it.style.strokeEnabled }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("描边颜色", style = LabelMedium, color = colors.onSurface.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                listOf("#80000000", "#B3FFFFFF", "#B3E4572E", "#B38FA6B8").forEach { hex ->
                    val sel = first.strokeColorHex.equals(hex, ignoreCase = true)
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(4.dp))
                            .clickable { onChange(watermark.mapStyles { it.copy(strokeColorHex = hex) }) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).background(parseHexOrNull(hex) ?: Color.Black)
                                .border(if (sel) 2.dp else 1.dp, if (sel) colors.accent else colors.outline.copy(alpha = 0.6f), CircleShape),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OverlineLabel("落印位置")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("九宫格锚点", style = LabelLarge, color = colors.onSurface)
                Text("在画面上拖动水印，松手也会吸附到最近锚点。", style = MonoSmall, color = colors.onSurface.copy(alpha = 0.5f))
            }
            AnchorGrid(anchor = watermark.anchor) { a -> onChange(watermark.copy(anchor = a)) }
        }
    }
}

@Composable
private fun AnchorGrid(anchor: WatermarkAnchor, onAnchor: (WatermarkAnchor) -> Unit) {
    val colors = Marktime.colors
    val rows = listOf(
        listOf(WatermarkAnchor.TOP_LEFT, WatermarkAnchor.TOP_CENTER, WatermarkAnchor.TOP_RIGHT),
        listOf(null, WatermarkAnchor.CENTER, null),
        listOf(WatermarkAnchor.BOTTOM_LEFT, WatermarkAnchor.BOTTOM_CENTER, WatermarkAnchor.BOTTOM_RIGHT),
    )
    Column {
        rows.forEach { row ->
            Row {
                row.forEach { a ->
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(4.dp))
                            .clickable(enabled = a != null) { if (a != null) onAnchor(a) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(30.dp).border(
                                1.dp,
                                if (a != null && a == anchor) colors.accent else colors.outline.copy(alpha = if (a != null) 0.55f else 0.18f),
                                RoundedCornerShape(3.dp),
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (a != null && a == anchor) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(colors.accent))
                            } else if (a != null) {
                                Box(Modifier.size(4.dp).clip(CircleShape).background(colors.outline.copy(alpha = 0.5f)))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ====================================================================== 字体
private data class FontChoice(
    val key: String,
    val label: String,
    val family: String,
    val spacing: Float? = null,
    val bold: Boolean? = null,
)

private val fontChoices = listOf(
    FontChoice("sans", "系统黑体", "sans_serif"),
    FontChoice("serif", "系统宋体", "serif"),
    FontChoice("mono", "等宽", "monospace", spacing = 0.06f, bold = false),
    FontChoice("hand", "手写衬线感", "serif", spacing = 0.1f, bold = false),
)

@Composable
fun FontPanel(watermark: WatermarkSpec, onChange: (WatermarkSpec) -> Unit, onImportFont: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Marktime.colors
    val first = watermark.lines.firstOrNull()?.style ?: TextStyleSpec()
    val current = first.fontFamily
    val isCustomFile = current.startsWith("/")
    val customFamily = remember(current, isCustomFile) {
        if (isCustomFile) runCatching { FontFamily(Font(File(current))) }.getOrNull() ?: FontFamily.Default else FontFamily.Default
    }
    Column(modifier.fillMaxWidth()) {
        OverlineLabel("字体")
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 8.dp)) {
            items(items = fontChoices, key = { it.key }) { choice ->
                val selected = !isCustomFile && choice.family == current &&
                    (choice.spacing == null || abs(first.letterSpacing - choice.spacing) < 0.025f)
                FontCard(
                    selected = selected,
                    label = choice.label,
                    family = when (choice.family) {
                        "serif" -> FontFamily.Serif
                        "monospace" -> FontFamily.Monospace
                        else -> FontFamily.SansSerif
                    },
                    letterSpacing = choice.spacing ?: 0.02f,
                    bold = choice.bold ?: false,
                    onClick = {
                        onChange(
                            watermark.mapStyles { s ->
                                s.copy(
                                    fontFamily = choice.family,
                                    letterSpacing = choice.spacing ?: s.letterSpacing,
                                    bold = choice.bold ?: s.bold,
                                )
                            },
                        )
                    },
                )
            }
            if (isCustomFile) {
                item(key = "custom_file") {
                    FontCard(
                        selected = true,
                        label = "我的字体 · 本机",
                        family = customFamily,
                        letterSpacing = first.letterSpacing,
                        bold = first.bold,
                        onClick = { },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("粗体", style = LabelLarge, color = colors.onSurface)
                Text("加粗整组水印文字", style = MonoSmall, color = colors.onSurface.copy(alpha = 0.5f))
            }
            MarktimeSwitch(
                checked = watermark.lines.any { it.style.bold },
                onCheckedChange = { on -> onChange(watermark.mapStyles { it.copy(bold = on) }) },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字间距", style = LabelLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
            Text(String.format(Locale.US, "%.2f em", first.letterSpacing), style = MonoSmall, color = colors.onSurface.copy(alpha = 0.6f))
        }
        MarktimeSlider(
            value = first.letterSpacing,
            onValueChange = { v -> onChange(watermark.mapStyles { it.copy(letterSpacing = v) }) },
            valueRange = -0.02f..0.24f,
        )
        Spacer(Modifier.height(4.dp))
        MarktimeButton(
            text = "导入 TTF / OTF 字体",
            onClick = onImportFont,
            style = MarktimeButtonStyle.OUTLINED,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "自定义字体会被复制到应用私有目录，仅本机使用，不随开源分发；\n请确认你拥有该字体的使用许可。",
            style = MonoSmall, color = colors.onSurface.copy(alpha = 0.46f),
        )
    }
}

@Composable
private fun FontCard(
    selected: Boolean,
    label: String,
    family: FontFamily,
    letterSpacing: Float,
    bold: Boolean,
    onClick: () -> Unit,
) {
    val colors = Marktime.colors
    Column(
        Modifier.width(148.dp).height(78.dp).clip(RoundedCornerShape(4.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.06f) else Color.Transparent)
            .border(1.dp, if (selected) colors.accent else colors.outline.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "光影 12:30",
            fontFamily = family,
            fontSize = 20.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            letterSpacing = letterSpacing.em,
            color = colors.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Text(label, style = LabelMedium.copy(fontSize = 11.sp), color = colors.onSurface.copy(alpha = 0.55f))
    }
}

// ====================================================================== 预览
/**
 * 编辑器「预览」Tab：直接复用页面已渲染的成片 Bitmap（preview / 渲染中保留上一帧 / source 兜底），
 * 整块大图就是导出前的结果；同时给出模板名、水印开关、颜色/字号/透明度摘要与全屏查看。
 */
@Composable
fun PreviewPanel(
    preview: Bitmap?,
    source: Bitmap?,
    sourceError: String?,
    rendering: Boolean,
    watermark: WatermarkSpec,
    hasWatermark: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = Marktime.colors
    var fullscreen by remember { mutableStateOf(false) }
    val shown = preview ?: source
    val style = watermark.lines.firstOrNull()?.style ?: TextStyleSpec()
    val status = when {
        !hasWatermark -> "未启用水印"
        watermark.enabled -> "显示水印"
        else -> "水印已隐藏"
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                OverlineLabel("成片预览")
                Spacer(Modifier.height(2.dp))
                Text(
                    "${watermark.name} · $status",
                    style = LabelLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (rendering) "显影中…" else "实时渲染",
                style = MonoSmall.copy(fontSize = 9.sp),
                color = colors.accent,
            )
        }
        Spacer(Modifier.height(8.dp))

        // 成片预览直接贴边显示：不加深色衬底、描边或内边距，避免被误读成“水印黑框”。
        // 图片按自身宽高比自适应，ContentScale.Fit 不裁切。
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                sourceError != null -> Text(
                    "无法打开原图",
                    style = LabelMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 40.dp),
                )
                shown == null -> Box(
                    Modifier.fillMaxWidth().aspectRatio(4f / 5f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("正在读取原图…", style = MonoSmall, color = colors.onSurfaceVariant)
                }
                else -> Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = "成片效果预览",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(shown.width.toFloat() / shown.height.coerceAtLeast(1).toFloat())
                        .clip(RoundedCornerShape(4.dp)),
                    contentScale = ContentScale.Fit,
                )
            }
            if (rendering && shown != null) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Text("显影中", style = MonoSmall.copy(fontSize = 9.sp), color = Color.White)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "颜色 ${style.colorHex.uppercase(Locale.US)} · 字号 " +
                String.format(Locale.US, "%.1f%%", style.textSizeSpRatio * 100f) +
                " · 不透明度 ${(style.opacity * 100).roundToInt()}%",
            style = MonoSmall,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (hasWatermark && watermark.enabled) {
                "预览与「存为成片」走同一套渲染；回到其他 Tab 可继续拖动或调样式。"
            } else {
                "当前成片未显示水印；可在「内容」里开启水印或换模板。"
            },
            style = MonoSmall,
            color = colors.onSurface.copy(alpha = 0.5f),
        )
        Spacer(Modifier.height(10.dp))
        MarktimeButton(
            text = "全屏查看成片",
            onClick = { fullscreen = true },
            style = MarktimeButtonStyle.OUTLINED,
            enabled = shown != null,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (fullscreen && shown != null) {
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { fullscreen = false }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = "成片效果全屏预览",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
                MarktimeButton(
                    text = "关闭",
                    onClick = { fullscreen = false },
                    style = MarktimeButtonStyle.TEXT,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                )
            }
        }
    }
}

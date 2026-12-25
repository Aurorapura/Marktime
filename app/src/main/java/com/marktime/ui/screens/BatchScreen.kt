package com.marktime.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marktime.core.filter.BuiltinFilters
import com.marktime.core.image.ImagePipeline
import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.RenderContext
import com.marktime.core.model.SceneMode
import com.marktime.core.model.WatermarkSpec
import com.marktime.core.watermark_model.BuiltinTemplates
import com.marktime.ui.components.ChipToggle
import com.marktime.ui.components.FilterStrip
import com.marktime.ui.components.MarktimeButton
import com.marktime.ui.components.MarktimeButtonStyle
import com.marktime.ui.components.MarktimeTextField
import com.marktime.ui.components.PanelTabBar
import com.marktime.ui.components.UriThumbnail
import com.marktime.ui.motion.MarktimeMotion
import com.marktime.ui.motion.RollingCounter
import com.marktime.ui.motion.StaggeredAppear
import com.marktime.ui.theme.BodyMedium
import com.marktime.ui.theme.DisplaySerif
import com.marktime.ui.theme.HeadlineSerif
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MonoSmall
import com.marktime.ui.theme.Overline
import com.marktime.ui.util.importIntoPrivate
import com.marktime.ui.vm.BatchItemUi
import com.marktime.ui.vm.MarktimeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 批量落印 — pick many photos, one look, one watermark, one queue.
 * Placeholders {location} / {project} / {note} are baked into the task's watermark copy
 * when the user fills the quick fields below (all other placeholders are left for the engine).
 */
@Composable
fun BatchScreen(
    vm: MarktimeViewModel,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var importing by remember { mutableStateOf(false) }
    // 批量草稿状态保存在 ViewModel：切 Tab / 返回取景再回来不会丢。
    val selected = vm.batchSelectedUris
    val recipe = vm.batchRecipeOverride ?: vm.currentRecipe()
    val locationText = vm.batchLocationText
    val projectName = vm.batchProjectName
    val note = vm.batchNote
    var styleOpen by remember { mutableStateOf(false) }
    // 0 = 预览（第一项，默认），1 = 样式；水印自定义区的唯一 Tab 状态。
    var watermarkTab by remember { mutableIntStateOf(0) }
    // 输入框聚焦时，返回键先收键盘、清焦点，不把整页切回取景。
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var fieldFocused by remember { mutableStateOf(false) }
    BackHandler(enabled = fieldFocused) {
        focusManager.clearFocus()
        keyboard?.hide()
    }

    val templates = vm.allTemplates()
    val activeTemplate = recipe.watermark ?: vm.currentWatermark() ?: BuiltinTemplates.all.first()
    val preset = remember(recipe.filterId) {
        runCatching { BuiltinFilters.find(recipe.filterId) }.getOrNull() ?: BuiltinFilters.all.first()
    }
    val intensity = recipe.filterIntensity ?: preset.lutIntensity

    fun addUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importing = true
        scope.launch {
            val copies = withContext(Dispatchers.IO) {
                uris.mapNotNull { u -> runCatching { importIntoPrivate(context, u, "batch") }.getOrNull() }
            }
            vm.batchSelectedUris = (vm.batchSelectedUris + copies).distinct()
            importing = false
            if (copies.size < uris.size) vm.notify("有 ${uris.size - copies.size} 张照片未能读取")
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        addUris(uris)
    }
    val legacyPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        addUris(uris)
    }

    val busy = vm.batchRunning || importing
    val finished = !vm.batchRunning && vm.batchTaskId != null && vm.batchItems.isNotEmpty() && vm.batchItems.all { isDoneUi(it) }

    Box(
        modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding(),
    ) {
        // The scroll viewport starts below the status bar; scrolling content is clipped here
        // instead of sliding under the clock / signal icons.
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
        // ---------- title ----------
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text("BATCH · WATERMARK", style = Overline, color = c.accent)
            Spacer(Modifier.height(6.dp))
            Text("批量落印", style = DisplaySerif, color = c.onSurface)
            Spacer(Modifier.height(8.dp))
            Text(
                "一次选好滤镜与水印，整组写入相册。原图保持不动。",
                style = BodyMedium,
                color = c.onSurfaceVariant,
            )
        }

        // ---------- photo selection ----------
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarktimeButton(
                text = if (importing) "正在导入…" else "从相册选多张",
                onClick = {
                    if (!busy) {
                        runCatching {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }.onFailure { runCatching { legacyPicker.launch("image/*") } }
                    }
                },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(8.dp))
            MarktimeButton(
                text = "旧版选择器",
                onClick = { if (!busy) runCatching { legacyPicker.launch("image/*") } },
                style = MarktimeButtonStyle.TEXT,
                enabled = !busy,
            )
        }

        Spacer(Modifier.height(10.dp))

        if (selected.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.dp, c.outline, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("还没有照片 · 从相册一次选多张", style = MonoSmall, color = c.onSurfaceVariant)
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "已选 ${selected.size} 张" + if (importing) " · 导入中…" else "",
                    style = MonoSmall,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                MarktimeButton(
                    text = "清空",
                    onClick = { if (!busy) vm.batchSelectedUris = emptyList() },
                    style = MarktimeButtonStyle.TEXT,
                    enabled = !busy,
                )
            }
            Spacer(Modifier.height(4.dp))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                selected.chunked(4).forEachIndexed { rowIndex, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEachIndexed { colIndex, uri ->
                            val number = rowIndex * 4 + colIndex + 1
                            Box(Modifier.weight(1f).aspectRatio(1f)) {
                                UriThumbnail(
                                    uri = uri,
                                    contentDescription = "已选第 $number 张",
                                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)),
                                    maxSide = 240,
                                )
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .size(48.dp)
                                        .clickable(
                                            enabled = !busy,
                                            role = Role.Button,
                                            onClickLabel = "移除第 $number 张",
                                        ) { vm.batchSelectedUris = vm.batchSelectedUris - uri },
                                    contentAlignment = Alignment.TopEnd,
                                ) {
                                    Box(
                                        Modifier
                                            .padding(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.Black.copy(alpha = 0.64f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            number.toString().padStart(2, '0'),
                                            style = MonoSmall.copy(fontSize = 9.sp),
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // ---------- unified filter ----------
        Text("统一调色", style = Overline, color = c.accent, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(4.dp))
        FilterStrip(
            presets = BuiltinFilters.all,
            selectedId = recipe.filterId,
            intensity = intensity,
            onSelect = { p -> if (!busy) vm.batchRecipeOverride = recipe.copy(filterId = p.id, filterIntensity = p.lutIntensity) },
            onIntensityChange = { if (!busy) vm.batchRecipeOverride = recipe.copy(filterIntensity = it) },
            textColor = c.onSurface,
            dimColor = c.onSurfaceVariant,
            accentColor = c.accent,
        )

        Spacer(Modifier.height(18.dp))

        // ---------- watermark template ----------
        Text(
            "水印模板 · ${activeTemplate.name}",
            style = Overline,
            color = c.accent,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(templates, key = { it.id }) { t ->
                ChipToggle(
                    label = t.name,
                    selected = activeTemplate.id == t.id,
                    onClick = {
                        if (!busy) vm.batchRecipeOverride = recipe.copy(watermark = t.copy(enabled = true))
                    },
                    enabled = !busy,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (recipe.watermark == null) "当前水印来自默认场景 · 点击上方选择模板" else "水印已选 · ${activeTemplate.sceneLabel()}",
                style = LabelMedium,
                color = c.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            MarktimeButton(
                text = if (styleOpen) "收起编辑" else "展开编辑",
                onClick = { styleOpen = !styleOpen },
                style = MarktimeButtonStyle.TEXT,
                enabled = !busy,
            )
        }
        if (styleOpen) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.surface)
                    .padding(vertical = 4.dp),
            ) {
                PanelTabBar(
                    labels = listOf("预览", "样式"),
                    selectedIndex = watermarkTab,
                    onSelect = { watermarkTab = it },
                )
                // 两栏都保持组合：切换 Tab 时 StylePanel 内部的字号倍率/手输色值等仍留在原地。
                KeepComposedWhenHidden(watermarkTab == 0) {
                    BatchWatermarkPreview(
                        watermark = activeTemplate,
                        recipe = recipe,
                        firstSelectedUri = selected.firstOrNull(),
                        locationText = locationText,
                        projectName = projectName,
                        note = note,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                KeepComposedWhenHidden(watermarkTab == 1) {
                    StylePanel(
                        watermark = activeTemplate,
                        onChange = { updated ->
                            if (!busy) {
                                vm.batchRecipeOverride = recipe.copy(
                                    watermark = if (recipe.watermark == null) updated.copy(enabled = true) else updated,
                                )
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // ---------- quick placeholder values ----------
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("本次填写 · 占位符快捷值", style = Overline, color = c.accent)
            Spacer(Modifier.height(2.dp))
            Text(
                "填入后会替换本批次水印里的对应占位符；留空则保留占位符，由引擎逐张解析。",
                style = LabelMedium,
                color = c.onSurfaceVariant,
            )
            val hasWeatherToken = activeTemplate.lines.any { it.templateText.contains("{weather}") }
            val hasSnToken = activeTemplate.lines.any { it.templateText.contains("{sn}") }
            if (hasWeatherToken || hasSnToken) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "本模板还含：" + buildString {
                        if (hasWeatherToken) append("{weather} 读取天气信息，未填写则留空")
                        if (hasWeatherToken && hasSnToken) append("；")
                        if (hasSnToken) append("{sn} 按时间自动生成编号")
                    },
                    style = LabelMedium,
                    color = c.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text("地点 / 坐标（对应 {location}、{latlng}）", style = LabelMedium, color = c.accent)
            Spacer(Modifier.height(2.dp))
            MarktimeTextField(value = locationText, onValueChange = { vm.batchLocationText = it }, placeholder = "如：徐汇滨江 / 上海·徐汇", modifier = Modifier.fillMaxWidth(), onFocusChanged = { fieldFocused = it })
            Spacer(Modifier.height(10.dp))
            Text("项目 / 工程名称（对应 {project}）", style = LabelMedium, color = c.accent)
            Spacer(Modifier.height(2.dp))
            MarktimeTextField(value = projectName, onValueChange = { vm.batchProjectName = it }, placeholder = "如：3号厂房改造", modifier = Modifier.fillMaxWidth(), onFocusChanged = { fieldFocused = it })
            Spacer(Modifier.height(10.dp))
            Text("工序 / 备注说明（对应 {note}）", style = LabelMedium, color = c.accent)
            Spacer(Modifier.height(2.dp))
            MarktimeTextField(value = note, onValueChange = { vm.batchNote = it }, placeholder = "如：基础验收合格", modifier = Modifier.fillMaxWidth(), onFocusChanged = { fieldFocused = it })
        }

        Spacer(Modifier.height(20.dp))

        // ---------- progress / result ----------
        if (vm.batchItems.isNotEmpty() || vm.batchMessage != null) {
            val total = vm.batchItems.size
            val done = vm.batchDone
            val success = vm.batchSuccessCount
            val failed = vm.batchFailed
            val progress = if (total == 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(if (vm.batchRunning) "正在落印…" else "处理结果", style = Overline, color = c.accent)
                        Spacer(Modifier.height(2.dp))
                        RollingCounter(
                            value = done,
                            suffix = " / $total",
                            style = HeadlineSerif,
                            color = c.onSurface,
                        )
                    }
                    Text(
                        "成功 $success · 失败 $failed",
                        style = MonoSmall,
                        color = if (failed > 0) c.error else c.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                val animatedProgress by animateFloatAsState(
                    targetValue = progress,
                    animationSpec = tween(200, easing = MarktimeMotion.ExpoOut),
                    label = "batchProgress",
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(c.surfaceContainerHigh),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = animatedProgress
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .background(c.accent),
                    )
                }
                if (total > 0) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(vm.batchItems, key = { _, it -> it.id }) { index, item ->
                            StaggeredAppear(index = index) { BatchItemCell(item, c) }
                        }
                    }
                }
                val firstError = vm.batchItems.firstOrNull { !it.errorMessage.isNullOrBlank() }?.errorMessage
                if (firstError != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "失败原因：${firstError.take(140)}",
                        style = LabelMedium,
                        color = c.error,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val message = vm.batchMessage
                if (message != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        message,
                        style = if (message.contains("失败")) LabelMedium else MonoSmall,
                        color = if (message.contains("失败")) c.error else c.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // ---------- primary actions ----------
        Column(Modifier.padding(horizontal = 20.dp)) {
            when {
                finished -> {
                    MarktimeButton(
                        text = "查看成片",
                        onClick = onOpenLibrary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    MarktimeButton(
                        text = "再批一组",
                        onClick = {
                            vm.resetBatch()
                            vm.clearBatchDraft()
                        },
                        style = MarktimeButtonStyle.TEXT,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    MarktimeButton(
                        text = if (vm.batchRunning) "正在处理…" else "开始批量处理（共 ${selected.size} 张）",
                        onClick = {
                            if (!busy && selected.isNotEmpty()) {
                                val base = recipe.watermark ?: vm.currentWatermark() ?: BuiltinTemplates.all.first()
                                val finalWm = fillQuickPlaceholders(base.copy(enabled = true), locationText, projectName, note)
                                vm.startBatch(selected, recipe.copy(watermark = finalWm), vm.scene)
                            }
                        },
                        enabled = selected.isNotEmpty() && !vm.batchRunning && !importing,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "WatermarkWorker · 本机离线处理，进度会自动刷新",
                        style = MonoSmall.copy(fontSize = 9.sp),
                        color = c.onSurfaceVariant,
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun BatchItemCell(item: BatchItemUi, c: com.marktime.ui.theme.MarktimePalette) {
    val failed = !item.errorMessage.isNullOrBlank() ||
        item.status.uppercase().contains("FAIL") || item.status.uppercase().contains("ERROR")
    val done = failed || !item.resultUri.isNullOrBlank() || item.status.uppercase().let {
        it.contains("DONE") || it.contains("SUCCESS") || it.contains("COMPLET")
    }
    Column(Modifier.size(56.dp)) {
        Box(Modifier.size(56.dp)) {
            UriThumbnail(
                uri = item.sourceUri,
                contentDescription = "批量项 ${if (failed) "失败" else if (done) "完成" else "处理中"}",
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)),
                maxSide = 160,
            )
            if (done) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(3.dp).size(16.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (failed) c.error else c.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (failed) Icons.Rounded.Warning else Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (failed) c.onError else c.onAccent,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    }
}

private fun isDoneUi(item: BatchItemUi): Boolean {
    val s = item.status.uppercase()
    return !item.errorMessage.isNullOrBlank() || !item.resultUri.isNullOrBlank() ||
        s.contains("DONE") || s.contains("SUCCESS") || s.contains("FAIL") || s.contains("ERROR") || s.contains("COMPLET")
}

private fun WatermarkSpec.sceneLabel(): String = when (sceneMode) {
    SceneMode.WORK -> "工作"
    else -> "生活"
}

private fun fillQuickPlaceholders(
    spec: WatermarkSpec,
    location: String,
    project: String,
    note: String,
): WatermarkSpec {
    fun fill(text: String): String = text
        // 批量任务不保存经纬度，{latlng} 走与编辑器相同的「无坐标时用地点名」回退。
        .let { if (location.isNotBlank()) it.replace("{location}", location).replace("{latlng}", location) else it }
        .let { if (project.isNotBlank()) it.replace("{project}", project) else it }
        .let { if (note.isNotBlank()) it.replace("{note}", note) else it }

    return spec.copy(
        lines = spec.lines.map { line -> line.copy(templateText = fill(line.templateText), prefix = fill(line.prefix)) },
    )
}

/**
 * 让「预览 / 样式」两个水印自定义栏都保持组合：不可见时测量但不占位、不绘制、不响应点击。
 * 这样来回切换 Tab 不会把 StylePanel 内部的字号倍率、手输色值草稿等 remember 状态清掉。
 */
@Composable
private fun KeepComposedWhenHidden(visible: Boolean, content: @Composable () -> Unit) {
    Box(
        Modifier.then(
            if (visible) {
                Modifier.fillMaxWidth()
            } else {
                Modifier.layout { measurable, constraints ->
                    measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    layout(0, 0) {}
                }
            },
        ),
    ) { content() }
}

/**
 * 批量页水印「预览」栏：第一张已选照片（或示例渐变底图）× 当前模板/样式 × 本页本次填写的占位符，
 * 用与导出完全相同的 ImagePipeline.renderPhoto 离屏渲染；150ms 防抖 + Dispatchers.Default。
 */
@Composable
private fun BatchWatermarkPreview(
    watermark: WatermarkSpec,
    recipe: PhotoRecipe,
    firstSelectedUri: String?,
    locationText: String,
    projectName: String,
    note: String,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    val context = LocalContext.current
    var base by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var rendering by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var baseNote by remember { mutableStateOf("正在准备示例底图…") }

    LaunchedEffect(firstSelectedUri) {
        rendering = true
        val loaded = withContext(Dispatchers.Default) {
            if (firstSelectedUri == null) {
                null
            } else {
                runCatching { ImagePipeline.decodeForDisplay(context, Uri.parse(firstSelectedUri), 1080) }.getOrNull()
            }
        }
        base = loaded ?: fallbackPreviewBase()
        baseNote = when {
            firstSelectedUri == null -> "示例底图 · 选图后自动替换为第一张已选照片"
            loaded == null -> "示例底图 · 未能读取第一张已选照片"
            else -> "底图 · 已选第一张 · 占位符按本次填写渲染"
        }
    }

    val previewWatermark = remember(watermark, locationText, projectName, note) {
        fillQuickPlaceholders(watermark.copy(enabled = true), locationText, projectName, note)
    }
    val previewRecipe = recipe.copy(watermark = previewWatermark)

    LaunchedEffect(base, previewRecipe, locationText, projectName, note) {
        val src = base ?: return@LaunchedEffect
        if (preview != null) delay(150) // 与编辑器同一防抖思路：连续拖动滑块只渲染静止后的状态
        rendering = true
        error = null
        val out = withContext(Dispatchers.Default) {
            runCatching {
                ImagePipeline.renderPhoto(
                    context = context,
                    source = src,
                    recipe = previewRecipe,
                    contextData = RenderContext(
                        nowMillis = System.currentTimeMillis(),
                        locationText = locationText,
                        projectName = projectName,
                        note = note,
                    ),
                )
            }.getOrNull()
        }
        if (out != null) preview = out else error = "预览生成失败，样式仍可正常编辑"
        rendering = false
    }

    val shown = preview ?: base
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("实时效果预览", style = Overline, color = c.accent, modifier = Modifier.weight(1f))
            Text(
                if (rendering) "显影中…" else watermark.name,
                style = MonoSmall,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        // 预览直接贴边显示成片本身，不加深色衬底、描边或内边距，避免被误读成“水印黑框”。
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (shown == null) {
                Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f), contentAlignment = Alignment.Center) {
                    Text("正在准备预览…", style = MonoSmall, color = c.onSurfaceVariant)
                }
            } else {
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = "批量水印实时预览",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(shown.width.toFloat() / shown.height.coerceAtLeast(1).toFloat())
                        .clip(RoundedCornerShape(4.dp)),
                    contentScale = ContentScale.Fit,
                )
            }
            if (rendering) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Text("显影中", style = MonoSmall.copy(fontSize = 9.sp), color = Color.White)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(baseNote, style = MonoSmall, color = c.onSurfaceVariant)
        if (error != null) {
            Text(error ?: "", style = LabelMedium, color = c.error)
        }
    }
}

/** 未选图时的兜底底图：深色渐变 + 冷调网格 + 暖色取景角标，保证预览栏永远有画面可看。 */
private fun fallbackPreviewBase(): Bitmap {
    val w = 1080
    val h = 1350
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.shader = LinearGradient(
        0f, 0f, w.toFloat(), h.toFloat(),
        intArrayOf(0xFF213245.toInt(), 0xFF111B27.toInt(), 0xFF080C11.toInt()),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

    paint.shader = RadialGradient(
        w * 0.78f, h * 0.2f, w * 0.62f,
        0x55E8B86D, 0x00E8B86D, Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2f
    paint.color = 0x1FFFFFFF
    val step = w / 9
    var x = step
    while (x < w) {
        canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h.toFloat(), paint)
        x += step
    }
    var y = step
    while (y < h) {
        canvas.drawLine(0f, y.toFloat(), w.toFloat(), y.toFloat(), paint)
        y += step
    }

    // 取景角标（暖色），四角各两段
    paint.color = 0x99E8B86D.toInt()
    paint.strokeWidth = 6f
    val inset = 52f
    val arm = 92f
    val right = w - inset
    val bottom = h - inset
    val points = listOf(
        floatArrayOf(inset, inset, inset + arm, inset),
        floatArrayOf(inset, inset, inset, inset + arm),
        floatArrayOf(right, inset, right - arm, inset),
        floatArrayOf(right, inset, right, inset + arm),
        floatArrayOf(inset, bottom, inset + arm, bottom),
        floatArrayOf(inset, bottom, inset, bottom - arm),
        floatArrayOf(right, bottom, right - arm, bottom),
        floatArrayOf(right, bottom, right, bottom - arm),
    )
    points.forEach { p -> canvas.drawLine(p[0], p[1], p[2], p[3], paint) }

    // 水平参考线与柔和的取景圆心
    paint.color = 0x33FFFFFF
    paint.strokeWidth = 2f
    canvas.drawLine(inset + 8f, h * 0.5f, right - 8f, h * 0.5f, paint)
    paint.color = 0x22FFFFFF
    canvas.drawCircle(w * 0.5f, h * 0.46f, w * 0.2f, paint)

    return bitmap
}

package com.marktime.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marktime.core.filter.BuiltinFilters
import com.marktime.core.image.ImagePipeline
import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.RenderContext
import com.marktime.core.model.SceneMode
import com.marktime.core.model.WatermarkAnchor
import com.marktime.core.watermark_model.BuiltinTemplates
import com.marktime.ui.components.FilterStrip
import com.marktime.ui.components.MarktimeButton
import com.marktime.ui.components.MarktimeButtonStyle
import com.marktime.ui.components.MarktimeIconButton
import com.marktime.ui.components.PanelTabBar
import com.marktime.ui.theme.BodyMedium
import com.marktime.ui.theme.HeadlineSerif
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MonoSmall
import com.marktime.ui.theme.Overline
import com.marktime.ui.util.copyIntoAppFiles
import com.marktime.ui.util.fontFileExtension
import com.marktime.ui.util.imageFileExtension
import com.marktime.ui.vm.MarktimeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 调色与落印 — the non-destructive recipe editor. The canvas is the real renderer output
 * (ImagePipeline.renderPhoto) debounced 160ms behind the controls, so what is on screen is
 * the same Canvas pass that will be exported. Drag moves the watermark (anchor-aware),
 * pinch changes the type ratio. Nothing here touches ImagePipeline/core files.
 */
@Composable
fun EditorScreen(
    vm: MarktimeViewModel,
    sourceUri: String,
    initialRecipe: PhotoRecipe,
    sceneMode: SceneMode,
    onBack: () -> Unit,
    onExported: (Long, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var recipe by remember(sourceUri) { mutableStateOf(initialRecipe) }
    var source by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var sourceError by remember(sourceUri) { mutableStateOf<String?>(null) }
    var preview by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var rendering by remember(sourceUri) { mutableStateOf(false) }
    var exporting by remember(sourceUri) { mutableStateOf(false) }
    var notice by remember(sourceUri) { mutableStateOf<String?>(null) }
    var tab by remember(sourceUri) { mutableStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragTick by remember { mutableIntStateOf(0) }

    // 离开编辑器时保留配方：输入/拖动都实时写入本地 recipe，这里把它同步回数据库，
    // 避免顶部返回或系统返回键把未导出的修改丢掉。原图像素始终不被改写。
    val leaveEditor: () -> Unit = {
        if (recipe != initialRecipe) {
            vm.saveEditorRecipe(sourceUri, recipe, sceneMode)
        }
        onBack()
    }
    BackHandler { leaveEditor() }

    val wm = recipe.watermark ?: vm.currentWatermark() ?: BuiltinTemplates.all.first()
    val hasWatermark = recipe.watermark != null
    val preset = remember(recipe.filterId) {
        runCatching { BuiltinFilters.find(recipe.filterId) }.getOrNull() ?: BuiltinFilters.all.first()
    }
    val intensity = recipe.filterIntensity ?: preset.lutIntensity

    // ----- clean source (once per uri) -----
    LaunchedEffect(sourceUri) {
        sourceError = null
        val bmp = withContext(Dispatchers.IO) {
            runCatching { ImagePipeline.decodeForDisplay(context, Uri.parse(sourceUri), 1280) }.getOrNull()
        }
        if (bmp != null) source = bmp else sourceError = "无法读取这张照片，可能已被移除"
    }

    // ----- debounced real renderer preview -----
    LaunchedEffect(source, recipe) {
        val src = source ?: return@LaunchedEffect
        if (preview != null) delay(160)
        rendering = true
        val out = withContext(Dispatchers.Default) {
            runCatching {
                ImagePipeline.renderPhoto(context, src, recipe, RenderContext(nowMillis = System.currentTimeMillis()))
            }.getOrNull()
        }
        if (out != null) preview = out
        rendering = false
    }

    LaunchedEffect(dragTick) {
        if (dragTick > 0) {
            delay(700)
            dragging = false
        }
    }

    // ----- asset pickers -----
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val name = "logo_${System.currentTimeMillis()}.${imageFileExtension(context, uri)}"
                val path = copyIntoAppFiles(context, uri, "logo", name)
                if (path != null) {
                    recipe = recipe.copy(watermark = wm.copy(logoPath = path))
                    notice = "已添加 Logo"
                } else {
                    vm.notify("Logo 导入失败，请换一张图片")
                }
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val ext = fontFileExtension(context, uri)
                val path = copyIntoAppFiles(context, uri, "fonts", "imported_${System.currentTimeMillis()}.$ext")
                if (path != null) {
                    recipe = recipe.copy(
                        watermark = wm.copy(
                            lines = wm.lines.map { line ->
                                line.copy(style = line.style.copy(fontFamily = path))
                            },
                        ),
                    )
                    notice = "字体已导入 · 自定义字体仅本机使用"
                } else {
                    vm.notify("字体导入失败，请选择 TTF / OTF 文件")
                }
            }
        }
    }

    val onExport: () -> Unit = {
        if (!exporting) {
            if (source == null) {
                notice = "原图尚未准备就绪"
            } else {
                exporting = true
                notice = null
                vm.exportEdited(Uri.parse(sourceUri), recipe, sceneMode, "editor") { id, _ ->
                    exporting = false
                    if (id > 0L) {
                        onExported(id, sourceUri)
                    } else {
                        notice = "导出失败，请检查存储权限后重试"
                    }
                }
            }
        }
    }

    // ----- gesture modifier: one-finger drag (anchor-aware) + pinch type scale -----
    val gestureModifier: Modifier =
        if (hasWatermark && wm.enabled) {
            Modifier.pointerInput(hasWatermark, wm.enabled) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val cur = recipe.watermark ?: return@detectTransformGestures
                    if (!cur.enabled) return@detectTransformGestures
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    if (!dragging) {
                        dragging = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    dragTick++
                    val dx = pan.x / w
                    val dy = pan.y / h
                    val rightAnchor = cur.anchor == WatermarkAnchor.TOP_RIGHT ||
                        cur.anchor == WatermarkAnchor.BOTTOM_RIGHT
                    val bottomAnchor = cur.anchor == WatermarkAnchor.BOTTOM_LEFT ||
                        cur.anchor == WatermarkAnchor.BOTTOM_RIGHT ||
                        cur.anchor == WatermarkAnchor.BOTTOM_CENTER
                    val centeredX = cur.anchor == WatermarkAnchor.TOP_CENTER ||
                        cur.anchor == WatermarkAnchor.BOTTOM_CENTER ||
                        cur.anchor == WatermarkAnchor.CENTER
                    val centeredY = cur.anchor == WatermarkAnchor.CENTER
                    val nx = if (centeredX) cur.offsetXRatio else (cur.offsetXRatio + dx * (if (rightAnchor) -1f else 1f)).coerceIn(0f, 0.9f)
                    val ny = if (centeredY) cur.offsetYRatio else (cur.offsetYRatio + dy * (if (bottomAnchor) -1f else 1f)).coerceIn(0f, 0.9f)
                    val z = zoom.coerceIn(0.5f, 2.5f)
                    val scaled = cur.copy(
                        offsetXRatio = nx,
                        offsetYRatio = ny,
                        lines = cur.lines.map { line ->
                            line.copy(style = line.style.copy(textSizeSpRatio = (line.style.textSizeSpRatio * z).coerceIn(0.012f, 0.12f)))
                        },
                    )
                    recipe = recipe.copy(watermark = scaled)
                }
            }
        } else Modifier

    Column(
        modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // ---------- top bar ----------
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarktimeIconButton(Icons.Rounded.ArrowBack, "返回", leaveEditor)
            Text(
                "调色与落印",
                style = HeadlineSerif,
                color = c.onSurface,
                modifier = Modifier.weight(1f).padding(start = 2.dp),
            )
            MarktimeButton(
                text = if (exporting) "显影中…" else "存为成片",
                onClick = onExport,
                style = MarktimeButtonStyle.TEXT,
                enabled = !exporting && source != null,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (sceneMode == SceneMode.WORK) "WORK · ${preset.name}" else "LIFE · ${preset.name}",
                style = Overline,
                color = c.accent,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (rendering) {
                    "显影中…"
                } else if (tab == 3) {
                    "预览即将导出的成片"
                } else if (hasWatermark && wm.enabled) {
                    "拖动移动 · 双指缩放字号"
                } else {
                    "实时成片预览"
                },
                style = MonoSmall.copy(fontSize = 9.sp),
                color = c.onSurfaceVariant,
            )
        }

        // ---------- canvas (预览 Tab 时折叠，把整块空间让给下方的大图预览) ----------
        if (tab != 3) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    sourceError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("无法打开原图", style = HeadlineSerif.copy(fontSize = 19.sp), color = c.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(sourceError ?: "", style = LabelMedium, color = c.onSurfaceVariant)
                    }
                    source == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("正在读取原图…", style = MonoSmall, color = c.onSurfaceVariant)
                    }
                    else -> {
                        val shown = preview ?: source!!
                        Box(
                            modifier = Modifier
                                .aspectRatio(shown.width.toFloat() / shown.height.coerceAtLeast(1).toFloat())
                                .clip(RoundedCornerShape(4.dp))
                                .then(gestureModifier),
                        ) {
                            Image(
                                bitmap = shown.asImageBitmap(),
                                contentDescription = "实时成片预览",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit,
                            )
                            if (dragging) {
                                val line = Color.White.copy(alpha = 0.42f)
                                Canvas(Modifier.fillMaxSize()) {
                                    val sw = 1.dp.toPx()
                                    drawLine(line, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), sw)
                                    drawLine(line, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), sw)
                                    drawLine(line, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), sw)
                                    drawLine(line, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), sw)
                                }
                            }
                            if (rendering) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.Black.copy(alpha = 0.48f))
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                ) {
                                    Text("显影中", style = MonoSmall.copy(fontSize = 9.sp), color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (notice != null) {
            Text(
                notice ?: "",
                style = LabelMedium,
                color = c.accent,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 3.dp),
            )
        }

        // ---------- bottom panel: 内容 / 样式 / 字体 / 预览 ----------
        Column(
            Modifier
                .fillMaxWidth()
                .weight(0.95f)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .background(c.surfaceContainer),
        ) {
            PanelTabBar(
                labels = listOf("内容", "样式", "字体", "预览"),
                selectedIndex = tab,
                onSelect = { tab = it },
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
            ) {
                when (tab) {
                    0 -> Column(Modifier.fillMaxWidth()) {
                        FilterStrip(
                            presets = BuiltinFilters.all,
                            selectedId = recipe.filterId,
                            intensity = intensity,
                            onSelect = { p -> recipe = recipe.copy(filterId = p.id, filterIntensity = p.lutIntensity) },
                            onIntensityChange = { recipe = recipe.copy(filterIntensity = it) },
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        ContentPanel(
                            watermark = wm,
                            templates = vm.allTemplates(),
                            scene = sceneMode,
                            onSelectTemplate = { t -> recipe = recipe.copy(watermark = t.copy(enabled = true)) },
                            onChange = { recipe = recipe.copy(watermark = it) },
                            onPickLogo = { logoPicker.launch("image/*") },
                            onSaveAsTemplate = {
                                val base = recipe.watermark ?: wm
                                vm.saveCustomTemplate(
                                    base.copy(
                                        id = "custom_${System.currentTimeMillis()}",
                                        name = (base.name.ifBlank { "自定义水印" }) + " 副本",
                                    ),
                                )
                                notice = "已另存为自定义模板"
                            },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    1 -> StylePanel(
                        watermark = wm,
                        onChange = { recipe = recipe.copy(watermark = it) },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                    2 -> FontPanel(
                        watermark = wm,
                        onChange = { recipe = recipe.copy(watermark = it) },
                        onImportFont = { fontPicker.launch("*/*") },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                    3 -> PreviewPanel(
                        preview = preview,
                        source = source,
                        sourceError = sourceError,
                        rendering = rendering,
                        watermark = wm,
                        hasWatermark = hasWatermark,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}

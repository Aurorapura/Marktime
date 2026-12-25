package com.marktime.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.ZoomState
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.marktime.core.filter.BuiltinFilters
import com.marktime.core.model.SceneMode
import com.marktime.ui.components.FilterStrip
import com.marktime.ui.components.MarktimeGlyph
import com.marktime.ui.components.ShutterButton
import com.marktime.ui.components.UriThumbnail
import com.marktime.ui.components.previewTintForFilter
import com.marktime.ui.motion.FilterDevelopOverlay
import com.marktime.ui.motion.PressRingShutterButton
import com.marktime.ui.motion.ShutterCurtainOverlay
import com.marktime.ui.motion.tactileClickable
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.MarktimeBrand
import com.marktime.ui.theme.MonoSmall
import com.marktime.ui.vm.MarktimeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

/**
 * Full-bleed viewfinder home. Always dark regardless of the system theme.
 *
 * Live LUT preview note (integrator): CameraX `CameraEffect` must be created from the
 * core engine and attached to the camera. Hook it where marked below with
 *   createPreviewEffect(context) { presetProvider() } -> controller.setEffects(listOf(effect))
 * and release the PreviewSurfaceProcessor when the binding is disposed. Until that hook is
 * wired, a lightweight ColorFilter tint (previewTintForFilter) approximates the look; the
 * burned-in export is always exact because it uses ImagePipeline.renderPhoto.
 */
@Composable
fun CameraScreen(
    vm: MarktimeViewModel,
    active: Boolean,
    onImportPhoto: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenStudio: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val work = vm.scene == SceneMode.WORK
    val bg = if (work) MarktimeBrand.Graphite else MarktimeBrand.Ink
    // 工作场景：石墨冷银工程相机；生活场景：暖奶油胶片。
    val paper = if (work) MarktimeBrand.WorkText else MarktimeBrand.Paper
    val accent = if (work) MarktimeBrand.WorkSilver else MarktimeBrand.Signal
    val dim = if (work) MarktimeBrand.WorkMuted else paper.copy(alpha = 0.62f)
    val preset = vm.currentPreset()
    // The GL preview thread reads this on every frame. Keep it a plain atomic reference rather
    // than a Compose MutableState snapshot (no snapshot bookkeeping across threads, no effect on
    // recomposition). Switching a filter only swaps this reference; the CameraEffect /
    // PreviewSurfaceProcessor / PreviewView are never rebuilt on preset change.
    val presetRef = remember { AtomicReference(preset) }
    presetRef.set(preset)

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var denied by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        denied = !granted
    }

    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var gridOn by rememberSaveable { mutableStateOf(true) }
    // 硬件 CameraX zoom（后置支持时）与软件中心裁切变焦（模拟器后置 zoomRange=1..1 时兜底）。
    var zoomStateMax by remember { mutableFloatStateOf(1f) }
    var hardwareZoomRatio by remember { mutableFloatStateOf(1f) }
    var softwareZoomRatio by remember { mutableFloatStateOf(1f) }
    val usingHardwareZoom = zoomStateMax > 1.01f
    val zoomRatio = if (usingHardwareZoom) hardwareZoomRatio else softwareZoomRatio
    val zoomLabel = String.format(Locale.US, "%.1f×", zoomRatio)
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTick by remember { mutableIntStateOf(0) }
    var lutLive by remember { mutableStateOf(false) }
    var shutterRitual by remember { mutableIntStateOf(0) }
    // Pinch-to-zoom feedback capsule (1.6×): visible during the gesture and fades 1.2s after.
    var zoomPillVisible by remember { mutableStateOf(false) }
    var zoomPillTick by remember { mutableIntStateOf(0) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val controller: LifecycleCameraController? = remember(hasPermission) {
        if (!hasPermission) null else runCatching { LifecycleCameraController(context) }.getOrNull()
    }

    // Live LUT: CameraEffect comes from core/engine and its provider reads the latest preset.
    // The processor is closed when the binding is disposed; the tint below stays as fallback.
    val previewEffect = remember(controller) {
        controller?.let {
            runCatching { com.marktime.core.engine.createPreviewEffect(context) { presetRef.get() } }.getOrNull()
        }
    }

    // ---- CameraX binding (also wire the live LUT effect here, see KDoc) ----
    DisposableEffect(controller, lifecycleOwner, hasPermission, previewEffect) {
        val c = controller
        if (c != null) {
            try {
                c.setEnabledUseCases(CameraController.IMAGE_CAPTURE)
                previewEffect?.let { (effect, _) ->
                    // CameraX 1.7 CameraController.setEffects(Set<CameraEffect>) must precede binding.
                    lutLive = runCatching { c.setEffects(setOf(effect)) }.isSuccess
                }
                c.isTapToFocusEnabled = true
                c.bindToLifecycle(lifecycleOwner)
                c.imageCaptureFlashMode = ImageCapture.FLASH_MODE_OFF
                previewView.controller = c
            } catch (t: Throwable) {
                cameraError = "相机初始化失败：${t.message ?: "未知错误"}"
            }
        } else if (hasPermission) {
            cameraError = "这台设备上没有可用的相机"
        }
        onDispose {
            val bound = controller ?: return@onDispose
            runCatching { bound.unbind() }
            runCatching { previewEffect?.second?.close() }
            lutLive = false
            runCatching { if (previewView.controller === bound) previewView.controller = null }
        }
    }

    DisposableEffect(controller, lifecycleOwner) {
        val c = controller
        if (c == null) {
            onDispose { }
        } else {
            val observer = Observer<ZoomState> { state ->
                hardwareZoomRatio = state.zoomRatio
                zoomStateMax = state.maxZoomRatio
            }
            runCatching { c.zoomState.observe(lifecycleOwner, observer) }
            onDispose { runCatching { c.zoomState.removeObserver(observer) } }
        }
    }

    // 点击倍率读数循环 1.0× → 1.5× → 2.0× → 3.0×。
    // 后置镜头支持 CameraX zoom 时走 setZoomRatio；本模拟器后置 Camera2 实测 zoomRatioRange=1..1
    // （camera id 10），此时降级为 PreviewView 中心裁切的数字变焦，并在拍摄时对成片做同样裁切。
    val zoomStops = remember { listOf(1f, 1.5f, 2f, 3f) }
    val cycleZoom: () -> Unit = {
        val c = controller
        val state = c?.zoomState?.value
        val max = state?.maxZoomRatio ?: 1f
        if (c != null && max > 1.01f) {
            val stops = zoomStops.filter { it <= max + 0.01f }.ifEmpty { listOf(1f) }
            val current = state?.zoomRatio ?: hardwareZoomRatio
            val next = stops.firstOrNull { it > current + 0.05f } ?: stops.first()
            if (runCatching { c.setZoomRatio(next) }.isSuccess) {
                hardwareZoomRatio = next
            } else {
                vm.notify("当前镜头不支持变焦")
            }
        } else if (c != null) {
            val next = zoomStops.firstOrNull { it > softwareZoomRatio + 0.05f } ?: zoomStops.first()
            softwareZoomRatio = next
        } else {
            vm.notify("相机尚未就绪，请稍候再试")
        }
    }

    // ---- Permission gate: composed, complete fallback screen ----
    if (!hasPermission) {
        Column(Modifier.fillMaxSize().background(bg)) {
            Spacer(Modifier.statusBarsPadding())
            CameraTopHud(
                work = work,
                onSceneSelected = { vm.setScene(if (it) SceneMode.WORK else SceneMode.LIFE) },
                flashMode = flashMode,
                onFlashTap = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                gridVisible = gridOn,
                onGridTap = { gridOn = !gridOn },
                onSettingsTap = onOpenStudio,
            )
            CameraPermissionPanel(
                denied = denied,
                onAllow = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onImport = onImportPhoto,
                modifier = Modifier.weight(1f),
            )
        }
        return
    }

    val wm = vm.liveWatermark()
    val tint = previewTintForFilter(preset.id)
    // Root-Y of the ISO/EV readout row. The bottom controls sit above the navigation inset,
    // so this is the top of the bottom safe area the live watermark must stay clear of.
    var watermarkFrameBottom by remember { mutableStateOf(0f) }
    val shutter: () -> Unit = {
        if (!vm.capturing) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val c = controller
            if (c == null) {
                vm.notify("相机尚未就绪，请稍候再试")
            } else {
                shutterRitual++
                vm.markCapturing()
                try {
                    c.takePicture(
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                // This callback is dispatched on the MAIN executor. JPEG decode +
                                // rotation + software-zoom scaling are multi-megapixel work: keep
                                // them off the UI thread so tapping the shutter does not freeze
                                // the preview/HUD for tens of milliseconds.
                                scope.launch {
                                    val raw = try {
                                        withContext(Dispatchers.IO) { imageProxyToBitmap(image) }
                                    } catch (t: Throwable) {
                                        null
                                    } finally {
                                        runCatching { image.close() }
                                    }
                                    if (raw != null) {
                                        // 软件变焦时成片也中心裁切，预览看到的构图 = 烧录成片。
                                        val zoom = if (usingHardwareZoom) hardwareZoomRatio else softwareZoomRatio
                                        val bmp = withContext(Dispatchers.IO) {
                                            runCatching { applySoftwareZoom(raw, zoom) }.getOrElse { raw }
                                        }
                                        if (bmp !== raw) runCatching { raw.recycle() }
                                        vm.captureFromCamera(bmp)
                                    } else {
                                        vm.cancelCapturing("未能读取这张照片，请重试")
                                    }
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                vm.cancelCapturing("拍摄失败：${exception.message ?: "请重试"}")
                            }
                        },
                    )
                } catch (t: Throwable) {
                    vm.cancelCapturing("拍摄失败：${t.message ?: "请重试"}")
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        // 1) CameraX preview
        AndroidView(
            factory = { previewView },
            update = { view -> if (view.controller !== controller) view.controller = controller },
            // 软件变焦时把 PreviewView 中心放大（clip 到取景框）；水印/HUD 不跟随缩放。
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomRatio
                    scaleY = zoomRatio
                    clip = true
                },
        )
        // 2) fallback LUT tint — remove once CameraEffect is attached to the controller
        if (!lutLive && tint.alpha > 0f) {
            Box(Modifier.fillMaxSize().background(tint))
        }
        // 2b) film-develop breath over the preview only: 160ms, 0 -> 10% -> 0 warm paper.
        FilterDevelopOverlay(
            intensityKey = vm.selectedFilterId,
            modifier = Modifier.matchParentSize(),
        )
        // 3) bottom scrim. It must stay UNDER the watermark layer: previously the watermark
        //    was painted first and this black gradient (alpha .74-.97) then dimmed the cream
        //    date to an unreadable dark grey. The HUD controls still paint above both.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(380.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.74f), bg.copy(alpha = 0.97f)))),
        )
        // 4) live watermark, placed in the safe area above the controls at exporter scale
        AndroidView(
            factory = { ctx -> LiveWatermarkView(ctx) },
            update = { view ->
                view.spec = wm
                view.showWatermark = vm.watermarkEnabled
                view.frameBottomPx = watermarkFrameBottom
                view.invalidate()
            },
            modifier = Modifier.fillMaxSize(),
        )
        // 5) framing guides
        if (gridOn) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Color.White.copy(alpha = 0.2f)
                val sw = 0.5.dp.toPx().coerceAtLeast(1f)
                for (i in 1..2) {
                    val x = size.width * i / 3f
                    val y = size.height * i / 3f
                    drawLine(c, Offset(x, 0f), Offset(x, size.height), strokeWidth = sw)
                    drawLine(c, Offset(0f, y), Offset(size.width, y), strokeWidth = sw)
                }
            }
        }
        CameraCornerMarks(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = 112.dp, bottom = 240.dp),
            color = paper.copy(alpha = 0.82f),
        )

        // 6) tap-to-focus surface (behind HUD controls in z-order)
        Box(
            Modifier.fillMaxSize().pointerInput(controller) {
                detectTapGestures { offset ->
                    focusPoint = offset
                    focusTick++

                }
            }.pointerInput(controller) {
                // Pinch-to-zoom: a second, independent pointerInput so single-tap focus still
                // works. Only the relative `zoom` factor is applied; single-finger pan is ignored
                // and never moves the preview. Zoom state is shared with the click-to-cycle label.
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) {
                        val c = controller
                        val state = c?.zoomState?.value
                        val max = state?.maxZoomRatio ?: 1f
                        val hardware = max > 1.01f
                        val current = if (hardware) hardwareZoomRatio else softwareZoomRatio
                        val next = computeNextZoom(current, zoom, 1f, if (hardware) max else 3f)
                        if (next != current) {
                            if (hardware) {
                                if (c != null && runCatching { c.setZoomRatio(next) }.isSuccess) {
                                    hardwareZoomRatio = next
                                }
                            } else {
                                softwareZoomRatio = next
                            }
                            zoomPillVisible = true
                            zoomPillTick++
                        }
                    }
                }
            },
        )
        val fp = focusPoint
        if (fp != null) {
            val density = LocalDensity.current
            val halfPx = with(density) { 32.dp.toPx().roundToInt() }
            key(focusTick) {
                val s = remember { Animatable(0.62f) }
                LaunchedEffect(Unit) { s.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 650f)) }
                Box(
                    Modifier
                        .offset { IntOffset(fp.x.roundToInt() - halfPx, fp.y.roundToInt() - halfPx) }
                        .size(64.dp)
                        .graphicsLayer { scaleX = s.value; scaleY = s.value; alpha = s.value.coerceIn(0f, 1f) },
                ) {
                    FocusBrackets(Modifier.fillMaxSize(), paper)
                }
            }
        }
        LaunchedEffect(focusTick) {
            if (focusTick > 0) {
                delay(1150)
                focusPoint = null
            }
        }

        // 6b) pinch-to-zoom feedback capsule — fades in place, never shifts layout.
        val zoomPillAlpha by animateFloatAsState(
            targetValue = if (zoomPillVisible) 1f else 0f,
            animationSpec = tween(durationMillis = 220),
            label = "zoomPillAlpha",
        )
        Box(
            Modifier.align(Alignment.Center).graphicsLayer { alpha = zoomPillAlpha }
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(String.format(Locale.US, "%.1f×", zoomRatio), style = MonoSmall, color = paper)
        }
        LaunchedEffect(zoomPillTick) {
            if (zoomPillTick > 0) {
                delay(1200)
                zoomPillVisible = false
            }
        }

        // 7) scrims + HUD
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(170.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent))),
        )
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding()) {
            CameraTopHud(
                work = work,
                onSceneSelected = { vm.setScene(if (it) SceneMode.WORK else SceneMode.LIFE) },
                flashMode = flashMode,
                onFlashTap = {
                    val next = when (flashMode) {
                        ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                        ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                        else -> ImageCapture.FLASH_MODE_OFF
                    }
                    flashMode = next
                    runCatching { controller?.imageCaptureFlashMode = next }
                },
                gridVisible = gridOn,
                onGridTap = { gridOn = !gridOn },
                onSettingsTap = onOpenStudio,
            )
            Box(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(top = 4.dp, start = 20.dp, end = 20.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (vm.captureNotice != null) {
                    Text(
                        text = vm.captureNotice.orEmpty(),
                        style = MonoSmall,
                        color = paper,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(1.dp, paper.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
                val err = cameraError
                if (err != null && vm.captureNotice == null) {
                    Text(
                        text = err,
                        style = MonoSmall,
                        color = paper,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        // 8b) bottom controls (their scrim is painted earlier, below the watermark)
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 20.dp)
                    .onGloballyPositioned { coords -> watermarkFrameBottom = coords.boundsInRoot().top },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("ISO AUTO · EV 0.0", style = MonoSmall, color = paper.copy(alpha = 0.72f))
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.fillMaxHeight().clickable { vm.toggleWatermark() }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (vm.watermarkEnabled) accent else paper.copy(alpha = 0.3f)),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (vm.watermarkEnabled) "水印 开" else "水印 关",
                        style = MonoSmall,
                        color = if (vm.watermarkEnabled) paper else paper.copy(alpha = 0.55f),
                        modifier = Modifier.semantics { contentDescription = "水印实时叠加开关" },
                    )
                }
                Spacer(Modifier.width(2.dp))
                Box(
                    Modifier
                        .fillMaxHeight()
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "切换变焦倍率",
                            onClick = cycleZoom,
                        )
                        .padding(horizontal = 8.dp)
                        .semantics { contentDescription = "变焦 $zoomLabel，点击切换倍率" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(zoomLabel, style = MonoSmall, color = paper)
                }
            }
            FilterStrip(
                presets = BuiltinFilters.all,
                selectedId = vm.selectedFilterId,
                intensity = vm.effectiveIntensity(),
                onSelect = { vm.selectFilter(it.id) },
                onIntensityChange = { vm.setIntensity(it) },
                textColor = paper,
                dimColor = dim,
                accentColor = accent,
                sliderTrackColor = if (work) MarktimeBrand.WorkSliderTrack else MarktimeBrand.SliderTrack,
            )
            Box(Modifier.fillMaxWidth().height(108.dp)) {
                CameraCornerAction(
                    label = "导入",
                    onClick = onImportPhoto,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp),
                    color = paper,
                ) {
                    MarktimeGlyph(MarktimeGlyph.GALLERY, paper.copy(alpha = 0.74f), Modifier.size(20.dp), strokeWidth = 1.4.dp)
                }
                PressRingShutterButton(
                    capturing = vm.capturing,
                    enabled = true,
                    onClick = shutter,
                    modifier = Modifier.align(Alignment.Center),
                    tint = if (work) accent else paper,
                    accent = accent,
                    innerTint = paper,
                )
                CameraCornerAction(
                    label = "成片",
                    onClick = onOpenLibrary,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
                    color = paper,
                ) {
                    val last = vm.lastShotUri
                    if (last != null) {
                        UriThumbnail(last, "最近成片", Modifier.fillMaxSize(), maxSide = 200)
                    } else {
                        MarktimeGlyph(MarktimeGlyph.GALLERY, paper.copy(alpha = 0.74f), Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        // 9) shutter ritual (screen-only; never enters the exported photo)
        ShutterCurtainOverlay(
            trigger = shutterRitual,
            modifier = Modifier.matchParentSize(),
        )
        if (!active) {
            // invisible while another tab owns the root; also stops stray taps
            Box(Modifier.fillMaxSize().background(bg).clickable(enabled = false) {})
        }
    }
}

/**
 * 软件数字变焦：中心裁切 1/zoom 区域后放大回原尺寸。
 * 模拟器后置摄像头实测 Camera2 zoomRatioRange=1..1，无法用 CameraX setZoomRatio；预览用
 * graphicsLayer 放大同一比例，成片也走这里，保证「预览构图 = 烧录成片」。
 */
private fun applySoftwareZoom(bitmap: Bitmap, zoom: Float): Bitmap {
    if (zoom <= 1.001f) return bitmap
    val w = bitmap.width
    val h = bitmap.height
    val cw = (w / zoom).roundToInt().coerceAtLeast(1)
    val ch = (h / zoom).roundToInt().coerceAtLeast(1)
    if (cw >= w && ch >= h) return bitmap
    val x = ((w - cw) / 2f).roundToInt().coerceAtLeast(0)
    val y = ((h - ch) / 2f).roundToInt().coerceAtLeast(0)
    val cropped = Bitmap.createBitmap(bitmap, x, y, cw, ch)
    val scaled = Bitmap.createScaledBitmap(cropped, w, h, true)
    if (scaled !== cropped) cropped.recycle()
    return scaled
}

/** Decode the JPEG ImageProxy produced by ImageCapture and bake rotation into pixels. */
private fun imageProxyToBitmap(image: ImageProxy): Bitmap {
    val buffer = image.planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("无法解码相机照片")
    val degrees = image.imageInfo.rotationDegrees
    if (degrees == 0) return raw
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (rotated !== raw) raw.recycle()
    return rotated
}

/**
 * The pair of framed corner actions either side of the shutter (导入 / 成片). One shared
 * composable keeps the 44dp tile, 6dp rounded outline, glyph size and label metrics
 * identical on both sides; callers only supply the symmetric outer alignment/padding.
 */
@Composable
private fun CameraCornerAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MarktimeBrand.Paper,
    content: @Composable () -> Unit,
) {
    val paper = color
    Column(
        modifier = modifier
            .width(60.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(6.dp))
            .tactileClickable(
                pressedScale = 0.95f,
                shape = RoundedCornerShape(6.dp),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(paper.copy(alpha = 0.06f))
                .border(1.dp, paper.copy(alpha = 0.32f), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = LabelMedium.copy(fontSize = 10.sp), color = paper.copy(alpha = 0.82f))
    }
}

package com.marktime.ui

import android.app.Activity
import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.marktime.core.model.SceneMode
import com.marktime.ui.camera.CameraScreen
import com.marktime.ui.components.BootOverlay
import com.marktime.ui.components.BootState
import com.marktime.ui.motion.MarktimeSharedAxisHost
import com.marktime.ui.navigation.MarktimeTabBar
import com.marktime.ui.navigation.Overlay
import com.marktime.ui.screens.BatchScreen
import com.marktime.ui.screens.DetailScreen
import com.marktime.ui.screens.EditorScreen
import com.marktime.ui.screens.LibraryScreen
import com.marktime.ui.screens.LicensesScreen
import com.marktime.ui.screens.StudioScreen
import com.marktime.ui.screens.TemplatesScreen
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MarktimeTheme
import com.marktime.ui.theme.Scene
import com.marktime.ui.util.importIntoPrivate
import com.marktime.ui.vm.MarktimeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Marktime entry point. Owns the whole Compose UI: a 960ms aperture boot (once per process),
 * four root tabs (取景 / 成片 / 批量 / 工作室) and a hand-rolled overlay stack
 * (Editor / Detail / Templates / Licenses) animated with a 220ms fade + 6% horizontal slide.
 *
 * Wiring note for the integrator: MainActivity should call `setContent { MarktimeApp() }`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarktimeApp() {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val vm = remember { MarktimeViewModel(app) }
    val scope = rememberCoroutineScope()

    // BootState is process-wide, so rotation during (or after) the boot never replays it.
    var booted by remember { mutableStateOf(BootState.played) }
    var rootTab by rememberSaveable { mutableIntStateOf(0) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }

    DisposableEffect(vm) {
        onDispose { vm.dispose() }
    }

    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) {
                    runCatching { importIntoPrivate(context, uri, "import") }.getOrNull()
                }
                if (path != null) {
                    overlay = Overlay.Editor(sourceUri = path, recipe = vm.currentRecipe(), scene = vm.scene)
                } else {
                    vm.notify("无法读取这张照片，请换一张")
                }
            }
        }
    }
    fun openPicker() {
        runCatching {
            singlePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure { vm.notify("没有可用的相册选择器") }
    }

    MarktimeTheme(
        themeMode = vm.themeMode,
        scene = if (vm.scene == SceneMode.WORK) Scene.WORK else Scene.LIFE,
    ) {
        val colors = Marktime.colors
        val cameraShell = overlay == null && rootTab == 0
        val view = LocalView.current
        // The viewfinder is always dark. While its dark shell owns the bottom of the screen,
        // ask for light system-bar icons too (the theme's light-mode setting is for other tabs).
        SideEffect {
            if (!view.isInEditMode) {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !cameraShell && !colors.isDark
                controller.isAppearanceLightNavigationBars = !cameraShell && !colors.isDark
            }
        }
        Box(Modifier.fillMaxSize().background(colors.background)) {
            if (!booted) {
                BootOverlay(
                    onFinished = {
                        BootState.played = true
                        booted = true
                    },
                )
            } else {
                val imeVisible = WindowInsets.isImeVisible
                BackHandler(enabled = overlay != null) { overlay = null }
                // 输入法弹出时让系统/IME 优先消费返回键（先收键盘），而不是直接切回取景。
                BackHandler(enabled = overlay == null && rootTab != 0 && !imeVisible) { rootTab = 0 }

                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        when (rootTab) {
                            0 -> CameraScreen(
                                vm = vm,
                                active = overlay == null,
                                onImportPhoto = { openPicker() },
                                onOpenLibrary = { rootTab = 1 },
                                onOpenStudio = { rootTab = 3 },
                            )
                            1 -> LibraryScreen(
                                vm = vm,
                                onOpenDetail = { id -> overlay = Overlay.Detail(id) },
                                onGoCamera = { rootTab = 0 },
                                onImportPhoto = { openPicker() },
                                onEdit = { uri, recipe, scene ->
                                    overlay = Overlay.Editor(sourceUri = uri, recipe = recipe, scene = scene)
                                },
                            )
                            2 -> BatchScreen(
                                vm = vm,
                                onOpenLibrary = { rootTab = 1 },
                            )
                            else -> StudioScreen(
                                vm = vm,
                                onOpenTemplates = { overlay = Overlay.Templates },
                                onOpenLicenses = { overlay = Overlay.Licenses },
                            )
                        }
                    }
                    if (overlay == null) {
                        MarktimeTabBar(
                            selectedIndex = rootTab,
                            onSelect = { rootTab = it },
                            work = vm.scene == SceneMode.WORK,
                        )
                    }
                }

                MarktimeSharedAxisHost(
                    targetState = overlay,
                    modifier = Modifier.fillMaxSize(),
                    label = "overlay",
                ) { target ->
                    when (target) {
                        null -> Box(Modifier.fillMaxSize())
                        is Overlay.Editor -> EditorScreen(
                            vm = vm,
                            sourceUri = target.sourceUri,
                            initialRecipe = target.recipe,
                            sceneMode = target.scene,
                            onBack = { overlay = null },
                            onExported = { _, _ ->
                                overlay = null
                                rootTab = 1
                                vm.notify("已存入相册 · Pictures/Marktime")
                            },
                        )
                        is Overlay.Detail -> DetailScreen(
                            vm = vm,
                            photoId = target.photoId,
                            onBack = { overlay = null },
                            onEdit = { uri, recipe, scene ->
                                overlay = Overlay.Editor(sourceUri = uri, recipe = recipe, scene = scene)
                            },
                        )
                        Overlay.Templates -> TemplatesScreen(vm = vm, onBack = { overlay = null })
                        Overlay.Licenses -> LicensesScreen(onBack = { overlay = null })
                    }
                }
            }
        }
    }
}

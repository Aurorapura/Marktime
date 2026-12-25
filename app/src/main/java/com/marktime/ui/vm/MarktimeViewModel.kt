package com.marktime.ui.vm

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marktime.core.batch.BatchWatermarkWorker
import com.marktime.core.filter.BuiltinFilters
import com.marktime.core.image.ImagePipeline
import com.marktime.core.model.JsonCodec
import com.marktime.core.model.OutputSpec
import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.RenderContext
import com.marktime.core.model.SceneMode
import com.marktime.core.model.WatermarkSpec
import com.marktime.core.watermark_model.BuiltinTemplates
import com.marktime.data.repo.BatchRepository
import com.marktime.data.repo.PhotoRepository
import com.marktime.data.repo.TemplateRepository
import com.marktime.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** One clean-original photo asset + its non-destructive recipe. */
data class PhotoItem(
    val id: Long,
    val uri: String,
    val recipe: PhotoRecipe,
    val sceneMode: SceneMode,
    val createdAt: Long = 0L,
)

/** One row of the batch queue UI (mapped from BatchItemEntity without importing data classes). */
data class BatchItemUi(
    val id: Long,
    val sourceUri: String,
    val status: String,
    val resultUri: String?,
    val errorMessage: String?,
)

/**
 * Session ViewModel owned by MarktimeApp (remembered, disposed with the composition).
 *
 * A deliberately plain class with Compose snapshot state: no lifecycle-viewmodel dependency
 * beyond what Compose already ships, and every dependency (repos, ImagePipeline) is created
 * or called through the documented core/data signatures. If a data type differs slightly,
 * adapt at the repo boundary here only.
 */
class MarktimeViewModel(val app: Application) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val photoRepo = PhotoRepository(app)
    private val templateRepo = TemplateRepository(app)
    private val batchRepo = BatchRepository(app)

    // ---------- session / capture ----------
    private var sceneState by mutableStateOf(SceneMode.LIFE)
    val scene: SceneMode get() = sceneState
    var selectedFilterId by mutableStateOf("original")
        private set
    var filterIntensity by mutableStateOf<Float?>(null)
        private set
    var watermarkEnabled by mutableStateOf(true)
    private var selectedWatermarkId by mutableStateOf<String?>(null)

    var capturing by mutableStateOf(false)
        private set
    var captureNotice by mutableStateOf<String?>(null)
        private set
    var lastShotUri by mutableStateOf<String?>(null)
        private set
    var lastExportUri by mutableStateOf<String?>(null)
        private set
    var lastExportPhotoId by mutableStateOf<Long?>(null)
        private set

    // ---------- settings ----------
    private var jpegQualityState by mutableStateOf(96)
    val jpegQuality: Int get() = jpegQualityState
    private var themeModeState by mutableStateOf(ThemeMode.SYSTEM)
    val themeMode: ThemeMode get() = themeModeState

    // ---------- library / templates ----------
    var photos by mutableStateOf<List<PhotoItem>>(emptyList())
        private set
    var customTemplates by mutableStateOf<List<WatermarkSpec>>(emptyList())
        private set

    // ---------- batch ----------
    // 批量页草稿：已选图片 / 地点 / 项目 / 备注 / 调色方案在 Tab 切换与返回取景后仍然保留。
    var batchSelectedUris by mutableStateOf<List<String>>(emptyList())
    var batchLocationText by mutableStateOf("")
    var batchProjectName by mutableStateOf("")
    var batchNote by mutableStateOf("")
    var batchRecipeOverride by mutableStateOf<PhotoRecipe?>(null)

    var batchItems by mutableStateOf<List<BatchItemUi>>(emptyList())
        private set
    var batchTaskId by mutableStateOf<Long?>(null)
        private set
    var batchRunning by mutableStateOf(false)
        private set
    var batchMessage by mutableStateOf<String?>(null)
        private set

    init {
        // Library of clean originals (never filtered pixels)
        scope.launch {
            runCatching {
                photoRepo.observeAll().collect { rows ->
                    photos = rows.map { row ->
                        val recipe = runCatching { JsonCodec.decode<PhotoRecipe>(row.recipeJson) }
                            .getOrNull() ?: PhotoRecipe()
                        PhotoItem(row.id, row.uri, recipe, sceneOf(row.sceneMode.toString()), row.createdAt)
                    }
                }
            }
        }
        // Seed built-in templates once, then observe saved custom ones
        scope.launch {
            runCatching { templateRepo.seedBuiltinsIfNeeded(BuiltinTemplates.all) }
        }
        scope.launch {
            runCatching {
                templateRepo.observeAll().collect { rows ->
                    customTemplates = rows.filter { !it.isBuiltin }.mapNotNull { row ->
                        runCatching { JsonCodec.decode<WatermarkSpec>(row.specJson) }.getOrNull()
                    }
                }
            }
        }
        selectedWatermarkId = defaultTemplateFor(SceneMode.LIFE)?.id
    }

    fun dispose() {
        scope.cancel()
    }

    // ---------- scene / preset / watermark ----------
    fun setScene(mode: SceneMode) {
        if (scene == mode) return
        sceneState = mode
        selectedFilterId = "original"
        filterIntensity = null
        selectedWatermarkId = defaultTemplateFor(mode)?.id
        watermarkEnabled = true
    }

    fun currentPreset() =
        runCatching { BuiltinFilters.find(selectedFilterId) }.getOrNull()
            ?: BuiltinFilters.all.firstOrNull { it.id == selectedFilterId }
            ?: BuiltinFilters.all.first()

    fun selectFilter(id: String) {
        selectedFilterId = id
        filterIntensity = null
    }

    fun setIntensity(value: Float) {
        filterIntensity = value.coerceIn(0f, 2f)
    }

    fun effectiveIntensity(): Float = filterIntensity ?: currentPreset().lutIntensity

    fun toggleWatermark() {
        watermarkEnabled = !watermarkEnabled
    }

    private fun sceneOf(raw: String): SceneMode = if (raw.uppercase().contains("WORK")) SceneMode.WORK else SceneMode.LIFE

    private fun defaultTemplateFor(mode: SceneMode): WatermarkSpec? {
        val all = BuiltinTemplates.all
        val sameScene = all.filter { it.sceneMode == mode }.ifEmpty { all }
        if (mode == SceneMode.WORK) {
            return sameScene.firstOrNull { t ->
                val n = t.name
                n.contains("工程") || n.contains("打卡") || n.contains("项目") || n.contains("进度")
            } ?: sameScene.firstOrNull()
        }
        return sameScene.firstOrNull()
    }

    fun allTemplates(): List<WatermarkSpec> = (BuiltinTemplates.all + customTemplates).distinctBy { it.id }

    fun currentWatermark(): WatermarkSpec? {
        val all = allTemplates()
        val id = selectedWatermarkId
        return (if (id != null) all.firstOrNull { it.id == id } else null)
            ?: defaultTemplateFor(scene)?.let { d -> all.firstOrNull { it.id == d.id } ?: d }
    }

    fun selectWatermark(id: String) {
        selectedWatermarkId = id
        watermarkEnabled = true
    }

    /** Watermark as the camera live layer should show it (enabled flag follows the chip). */
    fun liveWatermark(): WatermarkSpec? = currentWatermark()?.copy(enabled = watermarkEnabled)

    fun currentRecipe(): PhotoRecipe = PhotoRecipe(
        filterId = selectedFilterId,
        filterIntensity = effectiveIntensity(),
        watermark = liveWatermark(),
        output = OutputSpec(format = "JPEG", jpegQuality = jpegQuality, preserveExif = true, writeToGallery = true),
    )

    // ---------- settings ----------
    fun setJpegQuality(value: Int) {
        jpegQualityState = value.coerceIn(90, 100)
    }

    fun setThemeMode(mode: ThemeMode) {
        themeModeState = mode
    }

    // ---------- notices ----------
    fun notify(message: String) {
        captureNotice = message
        scope.launch {
            delay(1800)
            if (captureNotice == message) captureNotice = null
        }
    }

    fun markCapturing() {
        capturing = true
    }

    fun cancelCapturing(message: String) {
        capturing = false
        notify(message)
    }

    // ---------- capture pipeline ----------
    /**
     * Called with the clean camera frame. Saves a JPEG original under filesDir/originals,
     * records the non-destructive recipe, renders filter + watermark, writes the result to
     * MediaStore Pictures/Marktime and shows a brief non-blocking notice.
     */
    fun captureFromCamera(clean: Bitmap) {
        capturing = true
        scope.launch {
            val recipe = currentRecipe()
            val mode = scene
            try {
                val originalUri = withContext(Dispatchers.IO) { writeOriginal(clean) }
                val id = photoRepo.saveCapture(originalUri, clean.width, clean.height, recipe, mode, "camera")
                lastShotUri = originalUri
                val preview = withContext(Dispatchers.IO) { ImagePipeline.decodeForDisplay(app, Uri.parse(originalUri), 2048) }
                val rendered = ImagePipeline.renderPhoto(
                    app, preview, recipe,
                    RenderContext(nowMillis = System.currentTimeMillis(), projectName = "Marktime 记录"),
                )
                val out = withContext(Dispatchers.IO) {
                    ImagePipeline.saveBitmapToGallery(app, rendered, "MARKTIME_${System.currentTimeMillis()}", recipe)
                }
                lastExportUri = out
                lastExportPhotoId = id
                captureNotice = "已存入相册"
                delay(1400)
                if (captureNotice == "已存入相册") captureNotice = null
            } catch (t: CancellationException) {
                throw t
            } catch (t: Throwable) {
                captureNotice = "处理失败：${t.message ?: "请重试"}"
                delay(2400)
                if (captureNotice?.startsWith("处理失败") == true) captureNotice = null
            } finally {
                capturing = false
                if (!clean.isRecycled) clean.recycle()
            }
        }
    }

    private fun writeOriginal(bitmap: Bitmap): String {
        val dir = File(app.filesDir, "originals").apply { mkdirs() }
        val file = File(dir, "orig_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 97, out) }
        return Uri.fromFile(file).toString()
    }

    /**
     * Export a modified recipe from any picker-or-library source. The source stays untouched;
     * a NEW photo_asset row is recorded (clean uri + new recipe) so "adjust & re-export" never
     * stacks filters on already-filtered pixels.
     */
    fun exportEdited(
        sourceUri: Uri,
        recipe: PhotoRecipe,
        sceneMode: SceneMode,
        source: String = "editor",
        onDone: (Long, String) -> Unit = { _, _ -> },
    ) {
        scope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) { ImagePipeline.decodeForDisplay(app, sourceUri, 1600) }
                val rendered = ImagePipeline.renderPhoto(
                    app, bitmap, recipe,
                    RenderContext(nowMillis = System.currentTimeMillis(), projectName = "Marktime 记录"),
                )
                val out = withContext(Dispatchers.IO) {
                    ImagePipeline.saveBitmapToGallery(app, rendered, "MARKTIME_${System.currentTimeMillis()}", recipe)
                }
                val id = photoRepo.saveCapture(sourceUri.toString(), bitmap.width, bitmap.height, recipe, sceneMode, source)
                lastExportUri = out
                lastExportPhotoId = id
                lastShotUri = sourceUri.toString()
                notify("已存入相册 · Pictures/Marktime")
                onDone(id, out)
            } catch (t: CancellationException) {
                throw t
            } catch (t: Throwable) {
                notify("导出失败：${t.message ?: "请重试"}")
                onDone(-1L, "")
            }
        }
    }

    /**
     * 返回编辑器时保留非破坏性修改：已有记录更新其配方，新导入的原图则补一条记录。
     * 只写 recipeJson，原图文件不动、也不额外渲染成片。
     */
    fun saveEditorRecipe(sourceUri: String, recipe: PhotoRecipe, sceneMode: SceneMode) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val existing = photoRepo.getByUri(sourceUri)
                    if (existing != null) {
                        photoRepo.updateRecipe(existing.id, recipe)
                    } else {
                        photoRepo.saveCapture(sourceUri, 0, 0, recipe, sceneMode, "editor")
                    }
                }
                notify("已保存配方 · 原图未改动")
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                notify("配方保存失败：${t.message ?: "请重试"}")
            }
        }
    }

    fun deletePhoto(id: Long) {
        scope.launch { runCatching { photoRepo.delete(id) } }
    }

    // ---------- template management ----------
    fun saveCustomTemplate(spec: WatermarkSpec) {
        scope.launch {
            runCatching { templateRepo.saveCustom(spec) }
                .onFailure { notify("模板保存失败：${it.message ?: "请重试"}") }
        }
    }

    fun deleteCustomTemplate(id: String) {
        scope.launch {
            runCatching { templateRepo.deleteCustom(id) }
            if (selectedWatermarkId == id) selectedWatermarkId = null
        }
    }

    // ---------- batch ----------
    val batchDone: Int get() = batchItems.count { isTerminal(it) }
    val batchFailed: Int get() = batchItems.count { isFailed(it) }
    val batchSuccessCount: Int get() = batchItems.count { !it.resultUri.isNullOrBlank() && it.errorMessage.isNullOrBlank() }

    private fun isFailed(item: BatchItemUi): Boolean {
        val s = item.status.uppercase()
        return !item.errorMessage.isNullOrBlank() || s.contains("FAIL") || s.contains("ERROR")
    }

    private fun isTerminal(item: BatchItemUi): Boolean {
        if (isFailed(item)) return true
        if (!item.resultUri.isNullOrBlank()) return true
        val s = item.status.uppercase()
        return s.contains("DONE") || s.contains("SUCCESS") || s.contains("COMPLET")
    }

    fun startBatch(uris: List<String>, recipe: PhotoRecipe, sceneMode: SceneMode) {
        if (batchRunning || uris.isEmpty()) return
        batchRunning = true
        batchMessage = null
        batchTaskId = null
        batchItems = uris.mapIndexed { i, u -> BatchItemUi(-(i + 1).toLong(), u, "WAITING", null, null) }
        scope.launch {
            try {
                val id = batchRepo.createBatchTask(recipe, sceneMode, uris)
                batchTaskId = id
                BatchWatermarkWorker.enqueueOneTime(app, id)
                var polls = 0
                while (isActive && polls < 2000) {
                    val rows = batchRepo.getItems(id)
                    if (rows.isNotEmpty()) {
                        batchItems = rows.map { row ->
                            BatchItemUi(row.id, row.sourceUri, row.status, row.resultUri, row.errorMessage)
                        }
                        if (batchItems.all { isTerminal(it) }) break
                    }
                    delay(700)
                    polls++
                }
                batchMessage = if (batchItems.all { isTerminal(it) }) {
                    "全部已写入相册 · Pictures/Marktime"
                } else {
                    "任务仍在后台处理，稍后可回到此页查看进度"
                }
            } catch (t: CancellationException) {
                throw t
            } catch (t: Throwable) {
                batchMessage = "批量任务失败：${t.message ?: "请重试"}"
            } finally {
                batchRunning = false
            }
        }
    }

    fun resetBatch() {
        if (batchRunning) return
        batchItems = emptyList()
        batchTaskId = null
        batchMessage = null
    }

    /** "再批一组"：清掉批量草稿（已选图片、参数与批量页专属调色方案）。 */
    fun clearBatchDraft() {
        batchSelectedUris = emptyList()
        batchLocationText = ""
        batchProjectName = ""
        batchNote = ""
        batchRecipeOverride = null
    }
}

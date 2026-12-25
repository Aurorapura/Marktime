package com.marktime.core.batch

import android.content.Context
import android.net.Uri
import com.marktime.core.image.ImagePipeline
import com.marktime.core.model.JsonCodec
import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.RenderContext
import com.marktime.data.repo.BatchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * 相册批量加水印的纯逻辑入口（不含 WorkManager 调度）。
 *
 * - 幂等 / 断点续跑：开头 resetRunningToPending，已 SUCCESS 且 resultUri 非空的 item 直接跳过并计入成功。
 * - 单张失败不中断整批：每张单独 catch，标记 FAILED 后继续下一张。
 * - 每张结束都 updateTaskProgress；每 2 张（或最后一张）回调 onProgress 给 Worker 写进度。
 * - 每张照片的 RenderContext.nowMillis 用该照片自己的 EXIF 拍摄时间填充（读不到才用 base 时间），
 *   location/project/note/weather/customValues 用默认空值（BatchTaskEntity 未持久化这些字段）。
 */
object BatchProcessor {

    private const val STATUS_SUCCESS = "SUCCESS"
    private const val STATUS_RUNNING = "RUNNING"
    private const val STATUS_DONE = "DONE"
    private const val PROGRESS_STEP = 2

    suspend fun runBatch(
        context: Context,
        taskId: Long,
        repo: BatchRepository = BatchRepository(context),
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Pair<Int, Int> {
        val task = repo.getTask(taskId) ?: return 0 to 0
        val recipe: PhotoRecipe = JsonCodec.decode<PhotoRecipe>(task.recipeJson)

        // 上次崩溃/被杀时停在 RUNNING 的 item 恢复为 PENDING，随后重新处理。
        repo.resetRunningToPending(taskId)

        val items = repo.getItems(taskId)
        val total = items.size
        var success = items.count { it.status == STATUS_SUCCESS && !it.resultUri.isNullOrBlank() }
        var fail = 0
        var done = success

        val baseContext = RenderContext(
            nowMillis = task.createdAt,
            locationText = "",
            latitude = null,
            longitude = null,
            projectName = "",
            note = "",
            weatherText = "",
            customValues = emptyMap()
        )

        repo.updateTaskProgress(taskId, done, success, fail, if (done >= total) STATUS_DONE else STATUS_RUNNING)
        onProgress(done, total)

        var processedThisRun = 0
        for (item in items) {
            currentCoroutineContext().ensureActive()
            if (item.status == STATUS_SUCCESS && !item.resultUri.isNullOrBlank()) continue

            try {
                repo.markItemRunning(item.id)
                val sourceUri = Uri.parse(item.sourceUri)
                val captureTime = try {
                    ImagePipeline.readCaptureTimeMillis(context, sourceUri)
                } catch (e: Exception) {
                    null
                }
                val itemContext = RenderContext(
                    nowMillis = captureTime ?: baseContext.nowMillis,
                    locationText = baseContext.locationText,
                    latitude = baseContext.latitude,
                    longitude = baseContext.longitude,
                    projectName = baseContext.projectName,
                    note = baseContext.note,
                    weatherText = baseContext.weatherText,
                    customValues = baseContext.customValues
                )
                val resultUri = ImagePipeline.processUriToGallery(
                    context, sourceUri, recipe, itemContext, nameSuffix = "_${item.id}"
                )
                repo.markItemSuccess(item.id, resultUri)
                success++
            } catch (e: CancellationException) {
                // 被取消时把 CancellationException 继续抛出；当前 item 可能留在 RUNNING，下次 reset 后恢复。
                throw e
            } catch (e: Exception) {
                fail++
                try {
                    repo.markItemFailed(item.id, e.message ?: e.javaClass.simpleName)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    // markItemFailed 自身失败不阻断后续 item。
                }
            }

            processedThisRun++
            done = success + fail
            repo.updateTaskProgress(
                taskId,
                done,
                success,
                fail,
                if (done >= total) STATUS_DONE else STATUS_RUNNING
            )
            if (processedThisRun % PROGRESS_STEP == 0 || done >= total) {
                onProgress(done, total)
            }
        }

        repo.updateTaskProgress(
            taskId,
            done,
            success,
            fail,
            if (done >= total) STATUS_DONE else STATUS_RUNNING
        )
        onProgress(done, total)

        return success to fail
    }
}

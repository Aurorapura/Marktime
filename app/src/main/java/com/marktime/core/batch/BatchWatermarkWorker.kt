package com.marktime.core.batch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.marktime.data.repo.BatchRepository
import kotlinx.coroutines.CancellationException
import java.util.UUID

/**
 * WorkManager 批量水印 Worker。
 *
 * - 唯一工作名 "marktime_batch_<taskId>" + ExistingWorkPolicy.KEEP，重复点击不会重复跑批。
 * - 进入 doWork 立刻 setForeground（低优先级通知渠道 "marktime_batch"，标题 "正在批量加水印"），
 *   并通过 setProgressAsync 写 done / total / success。
 * - 尊重协程取消：BatchProcessor 内 ensureActive()；捕获 CancellationException 返回 Result.retry()，
 *   重试时已 SUCCESS 的 item 自动跳过（不会重复写相册）。
 */
class BatchWatermarkWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(KEY_TASK_ID, -1L)
        if (taskId <= 0L) return Result.failure()

        val repo = BatchRepository(applicationContext)
        val task = try {
            repo.getTask(taskId)
        } catch (e: CancellationException) {
            return Result.retry()
        } catch (e: Exception) {
            Log.w(TAG, "读取批量任务失败", e)
            return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        } ?: return Result.failure()

        try {
            try {
                setForeground(createForegroundInfo())
            } catch (e: CancellationException) {
                return Result.retry()
            } catch (e: Exception) {
                // 部分系统可能禁止后台启动前台服务；继续跑批，由 WorkManager 的调度限制兜底。
                Log.w(TAG, "无法启动批量水印前台通知，继续执行", e)
            }

            val result = BatchProcessor.runBatch(
                context = applicationContext,
                taskId = taskId,
                repo = repo,
                onProgress = { done, total ->
                    val latest = try {
                        repo.getTask(taskId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    val success = latest?.successCount ?: 0
                    // 进度写入失败（例如前台服务被系统拒绝）绝不能把整批处理打崩。
                    try {
                        setProgressAsync(
                            workDataOf(
                                KEY_DONE to done,
                                KEY_TOTAL to total,
                                KEY_SUCCESS to success
                            )
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "写入批量进度失败，继续处理", e)
                    }
                }
            )

            try {
                val done = result.first + result.second
                setProgressAsync(
                    workDataOf(
                        KEY_DONE to done,
                        KEY_TOTAL to maxOf(task.totalCount, done),
                        KEY_SUCCESS to result.first
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            return Result.success()
        } catch (e: CancellationException) {
            Log.i(TAG, "批量水印被取消，重试时已成功项目会自动跳过")
            return Result.retry()
        } catch (e: Exception) {
            Log.e(TAG, "批量水印执行异常", e)
            return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private fun createForegroundInfo(): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "批量处理进度",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "批量给照片添加滤镜和水印的进度通知"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)

        val notification = Notification.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("正在批量加水印")
            .setContentText("正在处理照片，请保持应用运行")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .build()
        // targetSDK 36 / Android 15+ 要求显式声明 FGS 类型；minSdk 29 可直接用 dataSync 常量。
        // 必须用 (id, notification, foregroundServiceType) 三参构造器，二参构造等价于 type=none。
        return ForegroundInfo(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    companion object {
        const val KEY_TASK_ID = "taskId"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_SUCCESS = "success"

        private const val TAG = "BatchWatermarkWorker"
        private const val CHANNEL_ID = "marktime_batch"
        private const val NOTIFICATION_ID = 41001
        private const val UNIQUE_WORK_PREFIX = "marktime_batch_"
        private const val MAX_RETRY_ATTEMPTS = 3

        /** 入队并返回 OneTimeWorkRequest 的 UUID；同一 taskId 的未完成工作会被 KEEP 复用。 */
        fun enqueueOneTime(context: Context, taskId: Long): UUID {
            val request = OneTimeWorkRequestBuilder<BatchWatermarkWorker>()
                .setInputData(workDataOf(KEY_TASK_ID to taskId))
                .addTag("marktime_batch")
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(uniqueWorkName(taskId), ExistingWorkPolicy.KEEP, request)
            return request.id
        }

        fun uniqueWorkName(taskId: Long): String = "$UNIQUE_WORK_PREFIX$taskId"
    }
}

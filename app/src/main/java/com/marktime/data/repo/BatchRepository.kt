package com.marktime.data.repo

import android.content.Context
import com.marktime.core.model.JsonCodec
import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.SceneMode
import com.marktime.data.db.AppDatabase
import com.marktime.data.db.BatchItemEntity
import com.marktime.data.db.BatchTaskEntity
import kotlinx.coroutines.flow.Flow

class BatchRepository(context: Context) {
    private val dao = AppDatabase.getInstance(context).batchDao()

    suspend fun getTask(taskId: Long): BatchTaskEntity? = dao.getTask(taskId)

    suspend fun getItems(taskId: Long): List<BatchItemEntity> = dao.getItems(taskId)

    suspend fun markItemRunning(itemId: Long) =
        dao.markItemRunning(itemId, System.currentTimeMillis())

    suspend fun markItemSuccess(itemId: Long, resultUri: String) =
        dao.markItemSuccess(itemId, resultUri, System.currentTimeMillis())

    suspend fun markItemFailed(itemId: Long, error: String) =
        dao.markItemFailed(itemId, error, System.currentTimeMillis())

    suspend fun updateTaskProgress(
        taskId: Long,
        doneCount: Int,
        successCount: Int,
        failCount: Int,
        status: String,
    ) = dao.updateTaskProgress(taskId, doneCount, successCount, failCount, status)

    suspend fun resetRunningToPending(taskId: Long) = dao.resetRunningToPending(taskId)

    suspend fun updateWorkId(taskId: Long, workId: String) = dao.updateWorkId(taskId, workId)

    fun observeTasks(): Flow<List<BatchTaskEntity>> = dao.observeTasks()

    suspend fun createBatchTask(
        recipe: PhotoRecipe,
        sceneMode: SceneMode,
        sourceUris: List<String>,
    ): Long {
        val now = System.currentTimeMillis()
        val taskId = dao.insertTask(
            BatchTaskEntity(
                createdAt = now,
                status = "RUNNING",
                totalCount = sourceUris.size,
                doneCount = 0,
                successCount = 0,
                failCount = 0,
                recipeJson = JsonCodec.encode(recipe),
                sceneMode = sceneMode,
            ),
        )
        if (sourceUris.isNotEmpty()) {
            dao.insertItems(
                sourceUris.map { uri ->
                    BatchItemEntity(
                        taskId = taskId,
                        sourceUri = uri,
                        status = "PENDING",
                        updatedAt = now,
                    )
                },
            )
        }
        return taskId
    }
}
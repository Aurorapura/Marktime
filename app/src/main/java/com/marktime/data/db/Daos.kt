package com.marktime.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoDao {
    @Insert
    suspend fun insert(entity: PhotoAssetEntity): Long

    @Query("SELECT * FROM photo_asset ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PhotoAssetEntity>>

    @Query("SELECT * FROM photo_asset WHERE id = :id")
    suspend fun getById(id: Long): PhotoAssetEntity?

    @Query("SELECT * FROM photo_asset WHERE uri = :uri ORDER BY createdAt DESC LIMIT 1")
    suspend fun getByUri(uri: String): PhotoAssetEntity?

    @Query("UPDATE photo_asset SET recipeJson = :recipeJson WHERE id = :id")
    suspend fun updateRecipe(id: Long, recipeJson: String)

    @Query("DELETE FROM photo_asset WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TemplateDao {
    @Query("SELECT * FROM watermark_template ORDER BY isBuiltin DESC, updatedAt DESC")
    fun observeAll(): Flow<List<WatermarkTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WatermarkTemplateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatermarkTemplateEntity)

    @Query("DELETE FROM watermark_template WHERE id = :id AND isBuiltin = 0")
    suspend fun deleteCustom(id: String)
}

@Dao
interface BatchDao {
    @Insert
    suspend fun insertTask(task: BatchTaskEntity): Long

    @Insert
    suspend fun insertItems(items: List<BatchItemEntity>)

    @Query("SELECT * FROM batch_task WHERE id = :taskId")
    suspend fun getTask(taskId: Long): BatchTaskEntity?

    @Query("SELECT * FROM batch_item WHERE taskId = :taskId ORDER BY id ASC")
    suspend fun getItems(taskId: Long): List<BatchItemEntity>

    @Query("UPDATE batch_item SET status = 'RUNNING', updatedAt = :now WHERE id = :itemId")
    suspend fun markItemRunning(itemId: Long, now: Long)

    @Query("UPDATE batch_item SET status = 'SUCCESS', resultUri = :resultUri, errorMessage = NULL, updatedAt = :now WHERE id = :itemId")
    suspend fun markItemSuccess(itemId: Long, resultUri: String, now: Long)

    @Query("UPDATE batch_item SET status = 'FAILED', errorMessage = :error, updatedAt = :now WHERE id = :itemId")
    suspend fun markItemFailed(itemId: Long, error: String, now: Long)

    @Query("UPDATE batch_task SET doneCount = :done, successCount = :success, failCount = :fail, status = :status WHERE id = :taskId")
    suspend fun updateTaskProgress(taskId: Long, done: Int, success: Int, fail: Int, status: String)

    @Query("UPDATE batch_task SET workId = :workId WHERE id = :taskId")
    suspend fun updateWorkId(taskId: Long, workId: String)

    @Query("SELECT * FROM batch_task ORDER BY createdAt DESC")
    fun observeTasks(): Flow<List<BatchTaskEntity>>

    @Query("UPDATE batch_item SET status = 'PENDING' WHERE taskId = :taskId AND status = 'RUNNING'")
    suspend fun resetRunningToPending(taskId: Long)
}
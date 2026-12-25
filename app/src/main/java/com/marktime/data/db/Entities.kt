package com.marktime.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.marktime.core.model.SceneMode

@Entity(tableName = "photo_asset")
data class PhotoAssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val source: String,
    val width: Int,
    val height: Int,
    val recipeJson: String,
    val sceneMode: SceneMode,
    val createdAt: Long,
    val thumbUri: String = ""
)

@Entity(tableName = "watermark_template")
data class WatermarkTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sceneMode: SceneMode,
    val specJson: String,
    val isBuiltin: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "batch_task")
data class BatchTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val status: String,
    val totalCount: Int,
    val doneCount: Int,
    val successCount: Int,
    val failCount: Int,
    val recipeJson: String,
    val sceneMode: SceneMode,
    val workId: String = ""
)

@Entity(tableName = "batch_item", indices = [Index("taskId")])
data class BatchItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val sourceUri: String,
    val status: String,
    val resultUri: String? = null,
    val errorMessage: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)
package com.marktime.data.repo

import android.content.Context
import com.marktime.core.model.JsonCodec
import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.SceneMode
import com.marktime.data.db.AppDatabase
import com.marktime.data.db.PhotoAssetEntity
import kotlinx.coroutines.flow.Flow

class PhotoRepository(context: Context) {
    private val dao = AppDatabase.getInstance(context).photoDao()

    fun observeAll(): Flow<List<PhotoAssetEntity>> = dao.observeAll()

    suspend fun saveCapture(
        uri: String,
        width: Int,
        height: Int,
        recipe: PhotoRecipe,
        sceneMode: SceneMode,
        source: String = "camera",
    ): Long = dao.insert(
        PhotoAssetEntity(
            uri = uri,
            source = source,
            width = width,
            height = height,
            recipeJson = JsonCodec.encode(recipe),
            sceneMode = sceneMode,
            createdAt = System.currentTimeMillis(),
        ),
    )

    suspend fun updateRecipe(id: Long, recipe: PhotoRecipe) =
        dao.updateRecipe(id, JsonCodec.encode(recipe))

    suspend fun getById(id: Long): PhotoAssetEntity? = dao.getById(id)

    suspend fun getByUri(uri: String): PhotoAssetEntity? = dao.getByUri(uri)

    suspend fun delete(id: Long) = dao.deleteById(id)
}
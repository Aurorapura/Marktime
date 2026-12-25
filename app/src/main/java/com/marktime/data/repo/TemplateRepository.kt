package com.marktime.data.repo

import android.content.Context
import com.marktime.core.model.JsonCodec
import com.marktime.core.model.WatermarkSpec
import com.marktime.data.db.AppDatabase
import com.marktime.data.db.WatermarkTemplateEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class TemplateRepository(context: Context) {
    private val dao = AppDatabase.getInstance(context).templateDao()

    fun observeAll(): Flow<List<WatermarkTemplateEntity>> = dao.observeAll()

    suspend fun saveCustom(spec: WatermarkSpec) {
        dao.upsert(
            WatermarkTemplateEntity(
                id = spec.id,
                name = spec.name,
                sceneMode = spec.sceneMode,
                specJson = JsonCodec.encode(spec),
                isBuiltin = false,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteCustom(id: String) = dao.deleteCustom(id)

    suspend fun seedBuiltinsIfNeeded(builtins: List<WatermarkSpec>) {
        val existingIds = dao.observeAll().first().mapTo(HashSet()) { it.id }
        val now = System.currentTimeMillis()
        val missing = builtins.filter { it.id !in existingIds }.map { spec ->
            WatermarkTemplateEntity(
                id = spec.id,
                name = spec.name,
                sceneMode = spec.sceneMode,
                specJson = JsonCodec.encode(spec),
                isBuiltin = true,
                updatedAt = now,
            )
        }
        if (missing.isNotEmpty()) dao.upsertAll(missing)
    }
}
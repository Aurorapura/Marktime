package com.marktime.data.db

import androidx.room.TypeConverter
import com.marktime.core.model.SceneMode

class Converters {
    @TypeConverter
    fun fromSceneMode(value: SceneMode): String = value.name

    @TypeConverter
    fun toSceneMode(value: String): SceneMode =
        runCatching { SceneMode.valueOf(value) }.getOrDefault(SceneMode.LIFE)
}
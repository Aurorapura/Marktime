package com.marktime.ui.navigation

import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.SceneMode

/**
 * Full-screen destinations pushed on top of the tab host. The app owns a tiny stack in
 * MarktimeApp — no navigation dependency is needed for four screens and a linear flow.
 */
sealed interface Overlay {
    /** Non-destructive recipe editing for a clean source URI. */
    data class Editor(
        val sourceUri: String,
        val recipe: PhotoRecipe,
        val scene: SceneMode,
    ) : Overlay

    data class Detail(val photoId: Long) : Overlay
    data object Templates : Overlay
    data object Licenses : Overlay
}

enum class RootTab(val index: Int, val label: String) {
    CAMERA(0, "取景"),
    LIBRARY(1, "成片"),
    BATCH(2, "批量"),
    STUDIO(3, "工作室");

    companion object {
        fun of(index: Int): RootTab = values().firstOrNull { it.index == index } ?: CAMERA
    }
}

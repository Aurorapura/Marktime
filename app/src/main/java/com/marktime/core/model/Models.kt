package com.marktime.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class SceneMode { LIFE, WORK }

@Serializable
enum class FilterCategory { LIFE, WORK, ALL }

@Serializable
data class FilterPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val category: FilterCategory,
    val lutAssetPath: String? = null,
    val lutIntensity: Float = 0.8f,
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f
)

@Serializable
data class TextStyleSpec(
    val colorHex: String = "#FFFFFF",
    val fontFamily: String = "sans_serif",
    val textSizeSpRatio: Float = 0.032f,
    val opacity: Float = 0.95f,
    val shadowEnabled: Boolean = true,
    val shadowColorHex: String = "#66000000",
    val shadowDx: Float = 0f,
    val shadowDy: Float = 0f,
    val shadowRadiusRatio: Float = 0.003f,
    val strokeEnabled: Boolean = false,
    val strokeColorHex: String = "#80000000",
    val strokeWidthRatio: Float = 0.0008f,
    val letterSpacing: Float = 0.02f,
    val bold: Boolean = false
)

@Serializable
enum class WatermarkAnchor { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, TOP_CENTER, BOTTOM_CENTER, CENTER }

@Serializable
data class WatermarkLine(
    val id: String,
    val label: String = "",
    val templateText: String = "",
    val prefix: String = "",
    val style: TextStyleSpec = TextStyleSpec()
)

@Serializable
data class WatermarkSpec(
    val id: String = "wm_default",
    val name: String = "默认水印",
    val sceneMode: SceneMode = SceneMode.LIFE,
    val enabled: Boolean = true,
    val anchor: WatermarkAnchor = WatermarkAnchor.BOTTOM_LEFT,
    val offsetXRatio: Float = 0.05f,
    val offsetYRatio: Float = 0.05f,
    val rotationDeg: Float = 0f,
    val paddingRatio: Float = 0.028f,
    val lineSpacingRatio: Float = 0.35f,
    val backgroundColorHex: String? = null,
    val backgroundCornerRatio: Float = 0.4f,
    val backgroundPaddingRatio: Float = 0.65f,
    val maxWidthRatio: Float = 0.88f,
    val lines: List<WatermarkLine> = emptyList(),
    val logoPath: String? = null,
    val logoHeightRatio: Float = 0.07f,
    val logoSpacingRatio: Float = 0.8f
)

@Serializable
data class OutputSpec(
    val format: String = "JPEG",
    val jpegQuality: Int = 96,
    val preserveExif: Boolean = true,
    val writeToGallery: Boolean = true
)

@Serializable
data class PhotoRecipe(
    val filterId: String = "original",
    val filterIntensity: Float? = null,
    val watermark: WatermarkSpec? = null,
    val output: OutputSpec = OutputSpec()
)

data class RenderContext(
    val nowMillis: Long = System.currentTimeMillis(),
    val locationText: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val projectName: String = "",
    val note: String = "",
    val weatherText: String = "",
    val customValues: Map<String, String> = emptyMap()
)
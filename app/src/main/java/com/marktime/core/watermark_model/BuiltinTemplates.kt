package com.marktime.core.watermark_model

import com.marktime.core.model.SceneMode
import com.marktime.core.model.TextStyleSpec
import com.marktime.core.model.WatermarkAnchor
import com.marktime.core.model.WatermarkLine
import com.marktime.core.model.WatermarkSpec

/**
 * Original built-in watermark designs for Marktime.
 *
 * Placeholder keys are deliberately limited to the shared resolver contract:
 * {date} {time} {datetime} {weekday} {location} {latlng} {project} {note}
 * {weather} {sn}. `label` is a separate tag rendered by the watermark layer;
 * it is never a placeholder. Colour strings use #RRGGBB or #AARRGGBB.
 */
object BuiltinTemplates {
    val all: List<WatermarkSpec>
        get() = listOf(
        filmDate,
        polaroidNote,
        travelCoords,
        movieSubtitle,
        minimalSignature,
        engineeringCheckin,
        attendanceStamp,
        inspectionRecord,
        whiteWorkCard,
    )

    fun find(id: String): WatermarkSpec? = all.firstOrNull { it.id == id }

    private fun type(
        colorHex: String,
        fontFamily: String,
        textSizeSpRatio: Float,
        opacity: Float = 0.95f,
        shadowEnabled: Boolean = true,
        shadowColorHex: String = "#66000000",
        shadowDx: Float = 0f,
        shadowDy: Float = 0f,
        shadowRadiusRatio: Float = 0.003f,
        strokeEnabled: Boolean = false,
        strokeColorHex: String = "#80000000",
        strokeWidthRatio: Float = 0.0008f,
        letterSpacing: Float = 0.02f,
        bold: Boolean = false,
    ) = TextStyleSpec(
        colorHex = colorHex,
        fontFamily = fontFamily,
        textSizeSpRatio = textSizeSpRatio,
        opacity = opacity,
        shadowEnabled = shadowEnabled,
        shadowColorHex = shadowColorHex,
        shadowDx = shadowDx,
        shadowDy = shadowDy,
        shadowRadiusRatio = shadowRadiusRatio,
        strokeEnabled = strokeEnabled,
        strokeColorHex = strokeColorHex,
        strokeWidthRatio = strokeWidthRatio,
        letterSpacing = letterSpacing,
        bold = bold,
    )

    private fun wl(id: String, label: String, text: String, style: TextStyleSpec) =
        WatermarkLine(id = id, label = label, templateText = text, style = style)

    // ---------------------------------------------------------------- LIFE

    /** 胶片边框感日期：奶油白衬线大日期 + 宽字距胶片编号，无底卡。 */
    val filmDate = WatermarkSpec(
        id = "wm_life_film_date",
        name = "胶片边框日期",
        sceneMode = SceneMode.LIFE,
        anchor = WatermarkAnchor.BOTTOM_LEFT,
        offsetXRatio = 0.06f,
        offsetYRatio = 0.07f,
        paddingRatio = 0.035f,
        lineSpacingRatio = 0.30f,
        maxWidthRatio = 0.86f,
        lines = listOf(
            wl("film_date_main", "", "{date}", type(
                colorHex = "#F7F3E8", fontFamily = "serif", textSizeSpRatio = 0.054f,
                opacity = 0.95f, shadowEnabled = true, shadowColorHex = "#80000000",
                shadowDx = 0.0015f, shadowDy = 0.0025f, shadowRadiusRatio = 0.006f,
                letterSpacing = 0.12f,
            )),
            wl("film_date_sub", "", "{weekday} · {time} · MARKTIME", type(
                colorHex = "#F7F3E8", fontFamily = "sans_serif", textSizeSpRatio = 0.023f,
                opacity = 0.86f, shadowEnabled = true, shadowColorHex = "#80000000",
                shadowDx = 0.001f, shadowDy = 0.0015f, shadowRadiusRatio = 0.004f,
                letterSpacing = 0.18f,
            )),
        ),
    )

    /** 拍立得便签：半透明白卡、深灰字、微微倾斜的手账感。 */
    val polaroidNote = WatermarkSpec(
        id = "wm_life_polaroid_note",
        name = "拍立得便签",
        sceneMode = SceneMode.LIFE,
        anchor = WatermarkAnchor.BOTTOM_LEFT,
        offsetXRatio = 0.065f,
        offsetYRatio = 0.065f,
        rotationDeg = -2f,
        paddingRatio = 0.036f,
        lineSpacingRatio = 0.22f,
        backgroundColorHex = "#E6FFFFFF",
        backgroundCornerRatio = 0.16f,
        backgroundPaddingRatio = 0.58f,
        maxWidthRatio = 0.70f,
        lines = listOf(
            wl("polaroid_note_main", "", "{note}", type(
                colorHex = "#1E1E1E", fontFamily = "serif", textSizeSpRatio = 0.048f,
                opacity = 0.96f, shadowEnabled = false, letterSpacing = 0.02f,
            )),
            wl("polaroid_note_sub", "", "{date} · {time}", type(
                colorHex = "#5A5A5A", fontFamily = "sans_serif", textSizeSpRatio = 0.024f,
                opacity = 0.88f, shadowEnabled = false, letterSpacing = 0.04f,
            )),
        ),
    )

    /** 旅行坐标条：深色玻璃条 + 橙金 LOC 等宽字，带柔阴影。 */
    val travelCoords = WatermarkSpec(
        id = "wm_life_travel_coords",
        name = "旅行坐标条",
        sceneMode = SceneMode.LIFE,
        anchor = WatermarkAnchor.BOTTOM_LEFT,
        offsetXRatio = 0.055f,
        offsetYRatio = 0.06f,
        paddingRatio = 0.03f,
        lineSpacingRatio = 0.24f,
        backgroundColorHex = "#660B1018",
        backgroundCornerRatio = 0.22f,
        backgroundPaddingRatio = 0.5f,
        maxWidthRatio = 0.88f,
        lines = listOf(
            wl("travel_coords_loc", "LOC", "{latlng}", type(
                colorHex = "#FFD08A", fontFamily = "monospace", textSizeSpRatio = 0.028f,
                opacity = 0.98f, shadowEnabled = true, shadowColorHex = "#99000000",
                shadowDx = 0.001f, shadowDy = 0.0015f, shadowRadiusRatio = 0.004f,
                letterSpacing = 0.03f, bold = true,
            )),
            wl("travel_coords_date", "DATE", "{date} · {weekday}", type(
                colorHex = "#FFFFFF", fontFamily = "monospace", textSizeSpRatio = 0.024f,
                opacity = 0.92f, shadowEnabled = true, shadowColorHex = "#99000000",
                shadowDx = 0.001f, shadowDy = 0.0015f, shadowRadiusRatio = 0.004f,
                letterSpacing = 0.05f,
            )),
            wl("travel_coords_place", "PLACE", "{location}", type(
                colorHex = "#DDE3EA", fontFamily = "monospace", textSizeSpRatio = 0.024f,
                opacity = 0.88f, shadowEnabled = true, shadowColorHex = "#99000000",
                shadowDx = 0.001f, shadowDy = 0.0015f, shadowRadiusRatio = 0.004f,
                letterSpacing = 0.02f,
            )),
        ),
    )

    /** 电影字幕：底部居中短文案 + 宽字距英文小字，无卡片。 */
    val movieSubtitle = WatermarkSpec(
        id = "wm_life_movie_subtitle",
        name = "电影字幕",
        sceneMode = SceneMode.LIFE,
        anchor = WatermarkAnchor.BOTTOM_CENTER,
        offsetXRatio = 0.06f,
        offsetYRatio = 0.08f,
        paddingRatio = 0.04f,
        lineSpacingRatio = 0.32f,
        maxWidthRatio = 0.88f,
        lines = listOf(
            wl("subtitle_main", "", "{note}", type(
                colorHex = "#F7F3E8", fontFamily = "sans_serif", textSizeSpRatio = 0.042f,
                opacity = 0.96f, shadowEnabled = true, shadowColorHex = "#B3000000",
                shadowDx = 0.002f, shadowDy = 0.003f, shadowRadiusRatio = 0.008f,
                letterSpacing = 0.06f,
            )),
            wl("subtitle_en", "", "A MOMENT IN LIGHT · {date}", type(
                colorHex = "#F7F3E8", fontFamily = "sans_serif", textSizeSpRatio = 0.020f,
                opacity = 0.80f, shadowEnabled = true, shadowColorHex = "#B3000000",
                shadowDx = 0.001f, shadowDy = 0.002f, shadowRadiusRatio = 0.006f,
                letterSpacing = 0.22f,
            )),
        ),
    )

    /** 极简签名：右下 Serif 大号 {note} 名字感 + 品牌小字。 */
    val minimalSignature = WatermarkSpec(
        id = "wm_life_minimal_signature",
        name = "极简签名",
        sceneMode = SceneMode.LIFE,
        anchor = WatermarkAnchor.BOTTOM_RIGHT,
        offsetXRatio = 0.06f,
        offsetYRatio = 0.065f,
        paddingRatio = 0.035f,
        lineSpacingRatio = 0.22f,
        maxWidthRatio = 0.82f,
        lines = listOf(
            wl("signature_name", "", "{note}", type(
                colorHex = "#FFFFFF", fontFamily = "serif", textSizeSpRatio = 0.076f,
                opacity = 0.92f, shadowEnabled = true, shadowColorHex = "#80000000",
                shadowDx = 0.0015f, shadowDy = 0.003f, shadowRadiusRatio = 0.006f,
                letterSpacing = 0.02f,
            )),
            wl("signature_brand", "", "MARKTIME · {date}", type(
                colorHex = "#FFFFFF", fontFamily = "sans_serif", textSizeSpRatio = 0.018f,
                opacity = 0.72f, shadowEnabled = true, shadowColorHex = "#80000000",
                shadowDx = 0.001f, shadowDy = 0.002f, shadowRadiusRatio = 0.006f,
                letterSpacing = 0.22f,
            )),
        ),
    )

    // ---------------------------------------------------------------- WORK

    /** 工程打卡四要素：深色半透卡片、白色清晰四行、紧凑行距。 */
    val engineeringCheckin = WatermarkSpec(
        id = "wm_work_engineering_checkin",
        name = "工程打卡四要素",
        sceneMode = SceneMode.WORK,
        anchor = WatermarkAnchor.BOTTOM_LEFT,
        offsetXRatio = 0.05f,
        offsetYRatio = 0.055f,
        paddingRatio = 0.034f,
        lineSpacingRatio = 0.28f,
        backgroundColorHex = "#B8141820",
        backgroundCornerRatio = 0.14f,
        backgroundPaddingRatio = 0.58f,
        maxWidthRatio = 0.90f,
        lines = listOf(
            wl("site_project", "项目 ", "{project}", type(
                colorHex = "#FFFFFF", fontFamily = "sans_serif", textSizeSpRatio = 0.034f,
                opacity = 0.98f, shadowEnabled = false, letterSpacing = 0.03f, bold = true,
            )),
            wl("site_time", "时间 ", "{datetime}", type(
                colorHex = "#F2F4F7", fontFamily = "sans_serif", textSizeSpRatio = 0.030f,
                opacity = 0.95f, shadowEnabled = false, letterSpacing = 0.02f,
            )),
            wl("site_location", "地点 ", "{location}", type(
                colorHex = "#F2F4F7", fontFamily = "sans_serif", textSizeSpRatio = 0.030f,
                opacity = 0.95f, shadowEnabled = false, letterSpacing = 0.02f,
            )),
            wl("site_note", "备注 ", "{note}", type(
                colorHex = "#F2F4F7", fontFamily = "sans_serif", textSizeSpRatio = 0.030f,
                opacity = 0.88f, shadowEnabled = false, letterSpacing = 0.02f,
            )),
        ),
    )

    /** 考勤时间戳：超大粗体时间 + 描边强阴影，任何背景可读。 */
    val attendanceStamp = WatermarkSpec(
        id = "wm_work_attendance_stamp",
        name = "考勤时间戳",
        sceneMode = SceneMode.WORK,
        anchor = WatermarkAnchor.BOTTOM_LEFT,
        offsetXRatio = 0.055f,
        offsetYRatio = 0.065f,
        paddingRatio = 0.035f,
        lineSpacingRatio = 0.22f,
        maxWidthRatio = 0.92f,
        lines = listOf(
            wl("attendance_time", "", "{time}", type(
                colorHex = "#FFFFFF", fontFamily = "sans_serif", textSizeSpRatio = 0.085f,
                opacity = 0.98f, shadowEnabled = true, shadowColorHex = "#CC000000",
                shadowDx = 0.002f, shadowDy = 0.003f, shadowRadiusRatio = 0.010f,
                strokeEnabled = true, strokeColorHex = "#99000000", strokeWidthRatio = 0.0016f,
                letterSpacing = 0.01f, bold = true,
            )),
            wl("attendance_date", "DATE", "{date} · {weekday}", type(
                colorHex = "#FFFFFF", fontFamily = "sans_serif", textSizeSpRatio = 0.030f,
                opacity = 0.95f, shadowEnabled = true, shadowColorHex = "#B3000000",
                shadowDx = 0.001f, shadowDy = 0.002f, shadowRadiusRatio = 0.006f,
                strokeEnabled = true, strokeColorHex = "#80000000", strokeWidthRatio = 0.0008f,
                letterSpacing = 0.04f, bold = true,
            )),
            wl("attendance_location", "LOC", "{location}", type(
                colorHex = "#FFFFFF", fontFamily = "sans_serif", textSizeSpRatio = 0.026f,
                opacity = 0.90f, shadowEnabled = true, shadowColorHex = "#B3000000",
                shadowDx = 0.001f, shadowDy = 0.002f, shadowRadiusRatio = 0.005f,
                strokeEnabled = true, strokeColorHex = "#80000000", strokeWidthRatio = 0.0008f,
                letterSpacing = 0.03f,
            )),
        ),
    )

    /** 巡检取证记录：深底琥珀标题 + 等宽小字，编号/经纬度/时间一应俱全。 */
    val inspectionRecord = WatermarkSpec(
        id = "wm_work_inspection_record",
        name = "巡检取证记录",
        sceneMode = SceneMode.WORK,
        anchor = WatermarkAnchor.BOTTOM_LEFT,
        offsetXRatio = 0.045f,
        offsetYRatio = 0.05f,
        paddingRatio = 0.034f,
        lineSpacingRatio = 0.16f,
        backgroundColorHex = "#D10C1118",
        backgroundCornerRatio = 0.12f,
        backgroundPaddingRatio = 0.55f,
        maxWidthRatio = 0.90f,
        lines = listOf(
            wl("inspection_header", "INSPECTION", "巡检取证记录", type(
                colorHex = "#FFC76B", fontFamily = "sans_serif", textSizeSpRatio = 0.031f,
                opacity = 0.98f, shadowEnabled = false, letterSpacing = 0.06f, bold = true,
            )),
            wl("inspection_project", "项目 ", "{project}", type(
                colorHex = "#FFFFFF", fontFamily = "sans_serif", textSizeSpRatio = 0.030f,
                opacity = 0.98f, shadowEnabled = false, letterSpacing = 0.02f, bold = true,
            )),
            wl("inspection_time", "时间 ", "{datetime}", type(
                colorHex = "#EEF2F7", fontFamily = "monospace", textSizeSpRatio = 0.026f,
                opacity = 0.94f, shadowEnabled = false, letterSpacing = 0.01f,
            )),
            wl("inspection_location", "地点 ", "{location}", type(
                colorHex = "#EEF2F7", fontFamily = "monospace", textSizeSpRatio = 0.026f,
                opacity = 0.94f, shadowEnabled = false, letterSpacing = 0.01f,
            )),
            wl("inspection_geo", "坐标 ", "{latlng}", type(
                colorHex = "#FFD79A", fontFamily = "monospace", textSizeSpRatio = 0.024f,
                opacity = 0.96f, shadowEnabled = false, letterSpacing = 0.01f,
            )),
            wl("inspection_no", "编号 ", "No. {sn}", type(
                colorHex = "#FFD79A", fontFamily = "monospace", textSizeSpRatio = 0.024f,
                opacity = 0.96f, shadowEnabled = false, letterSpacing = 0.02f,
            )),
            wl("inspection_note", "备注 ", "{note}", type(
                colorHex = "#FFFFFF", fontFamily = "sans_serif", textSizeSpRatio = 0.026f,
                opacity = 0.88f, shadowEnabled = false, letterSpacing = 0.02f,
            )),
        ),
    )

    /** 纯白便签工作卡：白底黑字、橙褐标签行，像一张贴在照片上的记录卡。 */
    val whiteWorkCard = WatermarkSpec(
        id = "wm_work_white_card",
        name = "纯白便签工作卡",
        sceneMode = SceneMode.WORK,
        anchor = WatermarkAnchor.TOP_LEFT,
        offsetXRatio = 0.05f,
        offsetYRatio = 0.06f,
        paddingRatio = 0.038f,
        lineSpacingRatio = 0.24f,
        backgroundColorHex = "#F2FFFFFF",
        backgroundCornerRatio = 0.14f,
        backgroundPaddingRatio = 0.58f,
        maxWidthRatio = 0.72f,
        lines = listOf(
            wl("white_card_tag", "WORK NOTE", "{date}", type(
                colorHex = "#C65A1E", fontFamily = "monospace", textSizeSpRatio = 0.021f,
                opacity = 0.96f, shadowEnabled = false, letterSpacing = 0.14f, bold = true,
            )),
            wl("white_card_title", "", "{project}", type(
                colorHex = "#14171C", fontFamily = "sans_serif", textSizeSpRatio = 0.042f,
                opacity = 0.98f, shadowEnabled = false, letterSpacing = 0.01f, bold = true,
            )),
            wl("white_card_note", "备注 ", "{note}", type(
                colorHex = "#2D323A", fontFamily = "sans_serif", textSizeSpRatio = 0.028f,
                opacity = 0.95f, shadowEnabled = false, letterSpacing = 0.02f,
            )),
            wl("white_card_time", "记录 ", "{date} {time}", type(
                colorHex = "#5A626D", fontFamily = "monospace", textSizeSpRatio = 0.022f,
                opacity = 0.95f, shadowEnabled = false, letterSpacing = 0.02f,
            )),
        ),
    )
}
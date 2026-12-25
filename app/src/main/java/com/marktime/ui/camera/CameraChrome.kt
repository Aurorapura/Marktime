package com.marktime.ui.camera

import androidx.camera.core.ImageCapture
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marktime.ui.components.MarktimeButton
import com.marktime.ui.components.MarktimeButtonStyle
import com.marktime.ui.components.MarktimeGlyph
import com.marktime.ui.components.MarktimeGlyphButton
import com.marktime.ui.components.MarktimeGlyph as glyph
import com.marktime.ui.components.SegmentedPill
import com.marktime.ui.theme.BodyMedium
import com.marktime.ui.theme.HeadlineSerif
import com.marktime.ui.theme.MarktimeBrand
import com.marktime.ui.theme.MonoSmall

/** Live Camera HUD: mode pill on the left; flash, thirds grid and studio entry on the right. */
@Composable
fun CameraTopHud(
    work: Boolean,
    onSceneSelected: (Boolean) -> Unit,
    flashMode: Int,
    onFlashTap: () -> Unit,
    gridVisible: Boolean,
    onGridTap: () -> Unit,
    onSettingsTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 工作场景：石墨面板 + 冷银选中胶囊；生活场景：暖橙/暖奶油。
    val paper = if (work) MarktimeBrand.WorkText else MarktimeBrand.Paper
    val accent = if (work) MarktimeBrand.WorkSilver else MarktimeBrand.Signal
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))
        SegmentedPill(
            labels = listOf("生活", "工作"),
            selectedIndex = if (work) 1 else 0,
            onSelect = { onSceneSelected(it == 1) },
            track = if (work) MarktimeBrand.WorkPanel else paper.copy(alpha = 0.12f),
            indicator = if (work) accent else paper,
            selectedText = MarktimeBrand.Ink,
            unselectedText = paper.copy(alpha = 0.88f),
        )
        Spacer(Modifier.weight(1f))
        Box {
            MarktimeGlyphButton(
                glyph = if (flashMode == ImageCapture.FLASH_MODE_OFF) MarktimeGlyph.FLASH_OFF else MarktimeGlyph.FLASH,
                contentDescription = when (flashMode) {
                    ImageCapture.FLASH_MODE_ON -> "闪光灯：开，点击切换为自动"
                    ImageCapture.FLASH_MODE_AUTO -> "闪光灯：自动，点击关闭"
                    else -> "闪光灯：关，点击切换为自动"
                },
                onClick = onFlashTap,
                tint = paper,
                glyphAlpha = if (flashMode == ImageCapture.FLASH_MODE_OFF) 0.72f else 1f,
            )
            if (flashMode == ImageCapture.FLASH_MODE_AUTO) {
                Text(
                    "A",
                    style = MonoSmall.copy(fontSize = 8.sp),
                    color = paper,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 7.dp, bottom = 4.dp),
                )
            }
        }
        MarktimeGlyphButton(
            glyph = MarktimeGlyph.GRID,
            contentDescription = if (gridVisible) "三分线：开" else "三分线：关",
            onClick = onGridTap,
            tint = paper,
            glyphAlpha = if (gridVisible) 0.95f else 0.48f,
        )
        MarktimeGlyphButton(
            glyph = MarktimeGlyph.SLIDERS,
            contentDescription = "工作室与设置",
            onClick = onSettingsTap,
            tint = paper,
        )
    }
}

/** Graceful no-camera-permission state: still a complete, composed Marktime screen. */
@Composable
fun CameraPermissionPanel(
    denied: Boolean,
    onAllow: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val paper = MarktimeBrand.Paper
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MarktimeBrand.Ink)
            .padding(horizontal = 36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MarktimeGlyph(MarktimeGlyph.CAMERA, paper.copy(alpha = 0.86f), Modifier.size(40.dp), strokeWidth = 1.2.dp)
            Spacer(Modifier.height(22.dp))
            Text("先让光进来。", style = HeadlineSerif, color = paper, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(
                "Marktime 只在你的手机上完成调色与落印，\n不联网压缩，不上传照片。",
                style = BodyMedium,
                color = paper.copy(alpha = 0.62f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(30.dp))
            MarktimeButton(
                text = if (denied) "重新授权相机" else "允许访问相机",
                onClick = onAllow,
                modifier = Modifier.fillMaxWidth(),
                style = MarktimeButtonStyle.PRIMARY,
            )
            Spacer(Modifier.height(4.dp))
            MarktimeButton(
                text = "先从相册导入照片体验滤镜 / 水印",
                onClick = onImport,
                modifier = Modifier.fillMaxWidth(),
                style = MarktimeButtonStyle.TEXT,
            )
            if (denied) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "也可以前往 系统设置 → 应用 → Marktime 开启相机权限。",
                    style = MonoSmall.copy(fontSize = 10.sp),
                    color = paper.copy(alpha = 0.42f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 64dp viewfinder autofocus reticle: four hairline corners + centre dot. */
@Composable
fun FocusBrackets(modifier: Modifier = Modifier, color: Color = MarktimeBrand.Paper) {
    Canvas(modifier) {
        val sw = 1.5.dp.toPx()
        val arm = 12.dp.toPx()
        val inset = 2.dp.toPx()
        val w = size.width; val h = size.height
        fun c(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(color, Offset(x, y), Offset(x + dx, y), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color, Offset(x, y), Offset(x, y + dy), strokeWidth = sw, cap = StrokeCap.Round)
        }
        c(inset, inset, arm, arm); c(w - inset, inset, -arm, arm)
        c(inset, h - inset, arm, -arm); c(w - inset, h - inset, -arm, -arm)
        drawCircle(color, 1.8.dp.toPx(), center)
    }
}

/** Thin corner brackets around the viewfinder (non-intrusive; not a chunky border). */
@Composable
fun CameraCornerMarks(modifier: Modifier = Modifier, color: Color = MarktimeBrand.Paper, inset: Dp = 12.dp, arm: Dp = 16.dp) {
    Canvas(modifier) {
        val sw = 1.2.dp.toPx()
        val a = arm.toPx()
        val i = inset.toPx()
        val w = size.width; val h = size.height
        val c = color.copy(alpha = 0.6f)
        fun mark(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(c, Offset(x, y), Offset(x + dx, y), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(c, Offset(x, y), Offset(x, y + dy), strokeWidth = sw, cap = StrokeCap.Round)
        }
        mark(i, i, a, a); mark(w - i, i, -a, a); mark(i, h - i, a, -a); mark(w - i, h - i, -a, -a)
    }
}

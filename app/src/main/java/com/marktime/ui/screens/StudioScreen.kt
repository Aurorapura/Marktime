package com.marktime.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marktime.core.model.SceneMode
import com.marktime.ui.components.MarktimeDivider
import com.marktime.ui.components.MarktimeSlider
import com.marktime.ui.components.SegmentedPill
import com.marktime.ui.theme.BodyMedium
import com.marktime.ui.theme.DisplaySerif
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MonoReadout
import com.marktime.ui.theme.MonoSmall
import com.marktime.ui.theme.Overline
import com.marktime.ui.theme.PanelTitle
import com.marktime.ui.theme.ThemeMode
import com.marktime.ui.vm.MarktimeViewModel
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    vm: MarktimeViewModel,
    onOpenTemplates: () -> Unit,
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    val themeIndex = when (vm.themeMode) {
        ThemeMode.LIGHT -> 1
        ThemeMode.DARK -> 2
        else -> 0
    }
    Column(
        modifier
            .fillMaxSize()
            .background(c.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = 30.dp),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text("STUDIO · LOCAL FIRST", style = Overline, color = c.accent)
            Spacer(Modifier.height(6.dp))
            Text("工作室", style = DisplaySerif, color = c.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(
                "默认值、导出质量与开源说明。所有设置只影响本机。",
                style = BodyMedium,
                color = c.onSurfaceVariant,
            )
        }

        // ---------- default scene ----------
        SectionLabel("默认场景")
        SegmentedPill(
            labels = listOf("生活 · Life", "工作 · Work"),
            selectedIndex = if (vm.scene == SceneMode.WORK) 1 else 0,
            onSelect = { vm.setScene(if (it == 1) SceneMode.WORK else SceneMode.LIFE) },
            modifier = Modifier.padding(horizontal = 20.dp),
            itemWidth = 96.dp,
            track = c.surfaceContainerHigh,
            indicator = c.accent,
            selectedText = c.onAccent,
            unselectedText = c.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (vm.scene == SceneMode.WORK) "工作场景默认原色直出，可切换八阶太阳高度系列调色与工程 / 打卡水印。"
            else "生活场景默认原色直出，可切换八阶太阳高度系列调色与生活水印。",
            style = LabelMedium,
            color = c.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        // ---------- theme ----------
        SectionLabel("外观")
        SegmentedPill(
            labels = listOf("跟随系统", "浅色", "深色"),
            selectedIndex = themeIndex,
            onSelect = {
                vm.setThemeMode(
                    when (it) {
                        1 -> ThemeMode.LIGHT
                        2 -> ThemeMode.DARK
                        else -> ThemeMode.SYSTEM
                    },
                )
            },
            modifier = Modifier.padding(horizontal = 20.dp),
            itemWidth = 76.dp,
            track = c.surfaceContainerHigh,
            indicator = c.accent,
            selectedText = c.onAccent,
            unselectedText = c.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "取景页始终使用暗底，主题只影响其余页面。",
            style = LabelMedium,
            color = c.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        // ---------- jpeg quality ----------
        SectionLabel("导出")
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("JPEG 质量", style = PanelTitle, color = c.onSurface, modifier = Modifier.weight(1f))
                Text("${vm.jpegQuality}", style = MonoReadout, color = c.accent)
            }
            MarktimeSlider(
                value = vm.jpegQuality.toFloat(),
                onValueChange = { vm.setJpegQuality(it.roundToInt().coerceIn(90, 100)) },
                valueRange = 90f..100f,
                steps = 9,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth()) {
                Text("90", style = MonoSmall.copy(fontSize = 9.sp), color = c.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("100", style = MonoSmall.copy(fontSize = 9.sp), color = c.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "输出至 Pictures/Marktime · 尽量保留 EXIF，原图始终不改动。",
                style = LabelMedium,
                color = c.onSurfaceVariant,
            )
        }

        // ---------- watermark templates ----------
        SectionLabel("水印模板")
        StudioSettingRow(
            title = "模板管理",
            subtitle = "当前默认：${vm.currentWatermark()?.name ?: "未选择"} · 自定义 ${vm.customTemplates.size} 个",
            trailing = "管理  →",
            onClick = onOpenTemplates,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        // ---------- open source ----------
        SectionLabel("关于")
        StudioSettingRow(
            title = "开源与许可",
            subtitle = "MIT License · Apache-2.0 依赖 · 原创 LUT · 本地字体声明",
            trailing = "查看  →",
            onClick = onOpenLicenses,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        StudioSettingRow(
            title = "时痕 Marktime",
            subtitle = "给每一帧留下时间印记",
            trailing = "0.1.0 · MIT",
            onClick = onOpenLicenses,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        Spacer(Modifier.height(18.dp))
        MarktimeDivider(Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(14.dp))
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("MARKTIME", style = PanelTitle, color = c.onSurfaceVariant, letterSpacing = 4.sp)
            Spacer(Modifier.height(4.dp))
            Text("完全开源透明 · 无内购墙 · 无广告。", style = BodyMedium, color = c.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(
                "照片、配方与水印只保存在本机。",
                style = LabelMedium,
                color = c.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val c = Marktime.colors
    Text(
        text,
        style = Overline,
        color = c.accent,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun StudioSettingRow(
    title: String,
    subtitle: String,
    trailing: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = PanelTitle, color = c.onSurface)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = LabelMedium, color = c.onSurfaceVariant)
            }
            Text(trailing, style = MonoSmall, color = c.accent)
        }
    }
}

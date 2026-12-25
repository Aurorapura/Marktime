package com.marktime.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marktime.ui.components.MarktimeDivider
import com.marktime.ui.components.MarktimeIconButton
import com.marktime.ui.theme.BodyMedium
import com.marktime.ui.theme.DisplaySerif
import com.marktime.ui.theme.HeadlineSerif
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MonoSmall
import com.marktime.ui.theme.Overline
import com.marktime.ui.theme.PanelTitle

@Composable
fun LicensesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    Column(
        modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarktimeIconButton(Icons.Rounded.ArrowBack, "返回", onBack)
            Text("开源与许可", style = HeadlineSerif, color = c.onSurface, modifier = Modifier.weight(1f))
        }

        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("时痕 MARKTIME · OPEN SOURCE", style = Overline, color = c.accent)
                Spacer(Modifier.height(6.dp))
                Text("透明，可审计。", style = DisplaySerif, color = c.onSurface)
                Spacer(Modifier.height(8.dp))
                Text(
                    "时痕 Marktime 的全部代码以 MIT License 开源。没有会员墙、内购或广告；核心功能在本地完整可用。",
                    style = BodyMedium,
                    color = c.onSurfaceVariant,
                )
            }

            LicenseBlock(title = "MIT LICENSE") {
                Text(
                    "Copyright (c) 2026 The Project Contributors",
                    style = MonoSmall,
                    color = c.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the \"Software\"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:\n\n" +
                        "The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.\n\n" +
                        "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.",
                    style = LabelMedium,
                    color = c.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "标准全文见仓库根目录 LICENSE。",
                    style = MonoSmall.copy(fontSize = 9.sp),
                    color = c.onSurfaceVariant,
                )
            }

            LicenseBlock(title = "第三方依赖 · Apache-2.0") {
                Text(
                    "AndroidX · Jetpack Compose · CameraX · Room · SQLite · DataStore · WorkManager · Activity\n" +
                        "Kotlin · kotlinx.coroutines · ExifInterface",
                    style = MonoSmall.copy(fontSize = 10.sp, lineHeight = 17.sp),
                    color = c.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "以上组件均在 Apache License 2.0 下授权。每项依赖的版权声明、许可与通知文本见仓库根目录 THIRD_PARTY_NOTICES.md。",
                    style = LabelMedium,
                    color = c.onSurfaceVariant,
                )
            }

            LicenseBlock(title = "滤镜与 LUT · 原创声明") {
                Text(
                    "全部内置 3D LUT 与滤镜预设均为原创自制，以 MIT（代码）+ CC0 / MIT（预设文件）开源，并保留调色单与源工程记录。\n\n" +
                        "本项目未使用、抓取或逆向任何商业应用（如 NOMO、醒图、VSCO 等）的 LUT、滤镜包或素材。",
                    style = LabelMedium,
                    color = c.onSurfaceVariant,
                )
            }

            LicenseBlock(title = "字体 · 本地声明") {
                Text(
                    "默认使用 Android 系统字体（sans-serif / serif / monospace），不打包、不分发任何字体文件。\n\n" +
                        "用户导入的 TTF / OTF 字体会被复制到应用私有目录，仅限本机个人使用：不上传，不随模板、仓库或 APK 分发。",
                    style = LabelMedium,
                    color = c.onSurfaceVariant,
                )
            }

            LicenseBlock(title = "隐私与本地优先") {
                Text(
                    "无账号、无广告、无内购。照片、非破坏性配方与水印模板保存在本机；成片写入 Pictures/Marktime。\n\n" +
                        "原图保持不动 —— 每次「存为成片」都是按配方重新渲染一张新图。",
                    style = LabelMedium,
                    color = c.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(10.dp))
            MarktimeDivider(Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(14.dp))
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("时痕 Marktime 0.1.0", style = PanelTitle, color = c.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    "com.marktime · Copyright (c) 2026 The Project Contributors · MIT",
                    style = MonoSmall.copy(fontSize = 9.sp),
                    color = c.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LicenseBlock(title: String, content: @Composable () -> Unit) {
    val c = Marktime.colors
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(c.surface)
            .padding(16.dp),
    ) {
        Text(title, style = Overline, color = c.accent)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

package com.marktime.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marktime.core.model.SceneMode
import com.marktime.core.model.WatermarkSpec
import com.marktime.core.watermark_model.BuiltinTemplates
import com.marktime.ui.components.MarktimeButton
import com.marktime.ui.components.MarktimeButtonStyle
import com.marktime.ui.components.MarktimeIconButton
import com.marktime.ui.motion.StaggeredAppear
import com.marktime.ui.theme.BodyMedium
import com.marktime.ui.theme.HeadlineSerif
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MonoSmall
import com.marktime.ui.theme.Overline
import com.marktime.ui.theme.PanelTitle
import com.marktime.ui.vm.MarktimeViewModel

@Composable
fun TemplatesScreen(
    vm: MarktimeViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    val builtins = remember { BuiltinTemplates.all }
    val customs = vm.customTemplates
    val selectedId = vm.currentWatermark()?.id
    var confirmingId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarktimeIconButton(Icons.Rounded.ArrowBack, "返回", onBack)
            Text("水印模板", style = HeadlineSerif, color = c.onSurface, modifier = Modifier.weight(1f))
            MarktimeButton(
                text = "另存当前",
                onClick = {
                    val base = vm.currentWatermark() ?: BuiltinTemplates.all.first()
                    vm.saveCustomTemplate(
                        base.copy(
                            id = "custom_${System.currentTimeMillis()}",
                            name = base.name.ifBlank { "自定义水印" } + " 副本",
                        ),
                    )
                    vm.notify("已另存为自定义模板")
                },
                style = MarktimeButtonStyle.TEXT,
            )
        }

        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("WATERMARK LIBRARY", style = Overline, color = c.accent)
                Spacer(Modifier.height(6.dp))
                Text(
                    "内置模板与你的自定义模板。选中即成为默认水印，编辑器里可继续微调任意一行。",
                    style = BodyMedium,
                    color = c.onSurfaceVariant,
                )
            }

            Text(
                "内置模板 · ${builtins.size}",
                style = Overline,
                color = c.accent,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
            )
            Column(
                Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                builtins.forEachIndexed { index, spec ->
                    StaggeredAppear(index = index, modifier = Modifier.fillMaxWidth()) {
                        TemplateRow(
                            spec = spec,
                            selected = spec.id == selectedId,
                            builtin = true,
                            confirming = false,
                            onSelect = { vm.selectWatermark(spec.id) },
                            onAskDelete = {},
                            onConfirmDelete = {},
                            onCancelDelete = {},
                        )
                    }
                }
            }

            Text(
                "自定义模板 · ${customs.size}",
                style = Overline,
                color = c.accent,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
            )
            if (customs.isEmpty()) {
                Text(
                    "还没有自定义模板。在编辑器或批量页修改水印后，点「另存当前」保存一套属于你的落印。",
                    style = LabelMedium,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            } else {
                Column(
                    Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    customs.forEachIndexed { index, spec ->
                        StaggeredAppear(index = index, modifier = Modifier.fillMaxWidth()) {
                            TemplateRow(
                                spec = spec,
                                selected = spec.id == selectedId,
                                builtin = false,
                                confirming = confirmingId == spec.id,
                                onSelect = { vm.selectWatermark(spec.id) },
                                onAskDelete = { confirmingId = spec.id },
                                onConfirmDelete = {
                                    confirmingId = null
                                    vm.deleteCustomTemplate(spec.id)
                                },
                                onCancelDelete = { confirmingId = null },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateRow(
    spec: WatermarkSpec,
    selected: Boolean,
    builtin: Boolean,
    confirming: Boolean,
    onSelect: () -> Unit,
    onAskDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
) {
    val c = Marktime.colors
    val sample = spec.lines
        .joinToString("  ·  ") { line -> line.label.ifBlank { line.templateText } }
        .ifBlank { "（空白模板）" }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) c.surfaceContainer else c.surface)
            .border(1.dp, if (selected) c.accent.copy(alpha = 0.62f) else c.outline, RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(spec.name, style = PanelTitle, color = c.onSurface, modifier = Modifier.weight(1f))
            if (selected) {
                Text("已选", style = MonoSmall.copy(fontSize = 9.sp), color = c.accent)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            sample,
            style = MonoSmall.copy(fontSize = 10.sp),
            color = c.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (spec.sceneMode == SceneMode.WORK) "工作 · WORK" else "生活 · LIFE",
                style = Overline.copy(fontSize = 9.sp),
                color = c.accent,
                modifier = Modifier.weight(1f),
            )
            if (!builtin) {
                MarktimeButton(
                    text = "删除",
                    onClick = onAskDelete,
                    style = MarktimeButtonStyle.TEXT,
                    enabled = !confirming,
                )
            }
        }
        if (!builtin && confirming) {
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "删除这个自定义模板？",
                    style = LabelMedium,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                MarktimeButton("取消", onCancelDelete, style = MarktimeButtonStyle.TEXT)
                MarktimeButton("确认删除", onConfirmDelete, style = MarktimeButtonStyle.DANGER)
            }
        }
    }
}

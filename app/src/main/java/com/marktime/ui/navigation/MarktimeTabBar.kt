package com.marktime.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.marktime.ui.components.MarktimeDivider
import com.marktime.ui.components.MarktimeGlyph
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MarktimeBrand
import com.marktime.ui.theme.NavLabel

/**
 * Four quiet destinations: 取景 / 成片 / 批量 / 工作室. 56dp content height on top of the
 * navigation-bar inset, 48dp+ targets, line glyphs only.
 *
 * The viewfinder owns a permanently dark shell: while 取景 is selected the bar ignores the
 * light Life / Work palettes, so the camera frame flows straight into the tab bar instead of
 * ending on a bright white strip. Other tabs keep their MarktimeTheme palette.
 */
@Composable
fun MarktimeTabBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    work: Boolean = false,
) {
    val c = Marktime.colors
    val camera = selectedIndex == 0
    val glyphs = listOf(
        com.marktime.ui.components.MarktimeGlyph.CAMERA,
        com.marktime.ui.components.MarktimeGlyph.GALLERY,
        com.marktime.ui.components.MarktimeGlyph.BATCH,
        com.marktime.ui.components.MarktimeGlyph.SLIDERS,
    )
    val labels = listOf("取景", "成片", "批量", "工作室")
    val cameraWork = camera && work
    val barColor = when {
        !camera -> c.surface
        cameraWork -> MarktimeBrand.Graphite
        else -> MarktimeBrand.Ink
    }
    val dividerColor = when {
        !camera -> c.divider
        cameraWork -> MarktimeBrand.WorkMuted.copy(alpha = 0.22f)
        else -> MarktimeBrand.Paper.copy(alpha = 0.08f)
    }
    val accent = if (camera) {
        if (cameraWork) MarktimeBrand.WorkSilver else MarktimeBrand.Signal
    } else {
        c.accent
    }
    val idle = if (camera) {
        if (cameraWork) MarktimeBrand.WorkMuted else MarktimeBrand.TabIdle
    } else {
        c.onSurfaceVariant.copy(alpha = 0.82f)
    }
    val selectedLabel = if (cameraWork) MarktimeBrand.WorkText else MarktimeBrand.Paper

    Column(modifier.fillMaxWidth().background(barColor)) {
        MarktimeDivider(color = dividerColor)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp)) {
            labels.forEachIndexed { i, label ->
                val selected = i == selectedIndex
                // Camera: Signal-accent icon + warm-white label on the dark bar.
                // Other tabs keep their existing palette accent for both icon and label.
                val labelTint = if (selected) {
                    if (camera) selectedLabel else c.accent
                } else idle
                val iconTint = if (selected) accent else idle
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(i) },
                        )
                        .semantics { contentDescription = label },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MarktimeGlyph(
                        glyph = glyphs[i],
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = if (selected) 1.8.dp else 1.4.dp,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(label, style = NavLabel, color = labelTint, maxLines = 1)
                }
            }
        }
    }
}

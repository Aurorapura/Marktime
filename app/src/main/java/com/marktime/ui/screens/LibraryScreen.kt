package com.marktime.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marktime.core.filter.BuiltinFilters
import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.SceneMode
import com.marktime.ui.components.ChipToggle
import com.marktime.ui.components.EmptyFrameGlyph
import com.marktime.ui.components.MarktimeButton
import com.marktime.ui.components.MarktimeButtonStyle
import com.marktime.ui.components.OverlineLabel
import com.marktime.ui.components.UriThumbnail
import com.marktime.ui.theme.BodyMedium
import com.marktime.ui.theme.DisplaySerif
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MonoSmall
import com.marktime.ui.vm.MarktimeViewModel
import com.marktime.ui.vm.PhotoItem

/**
 * 成片库 — a tight 3-column contact sheet of clean originals. Thumbnails are decoded from
 * the unfiltered source without baking; the recipe is re-applied on open. Nothing here is
 * destructive: deleting a record never touches pictures already saved to the gallery.
 */
@Composable
fun LibraryScreen(
    vm: MarktimeViewModel,
    onOpenDetail: (Long) -> Unit,
    onGoCamera: () -> Unit,
    onImportPhoto: () -> Unit,
    onEdit: (String, PhotoRecipe, SceneMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    val photos = vm.photos
    var filterIndex by remember { mutableStateOf(0) }
    val filtered = when (filterIndex) {
        1 -> photos.filter { it.sceneMode == SceneMode.LIFE }
        2 -> photos.filter { it.sceneMode == SceneMode.WORK }
        else -> photos
    }

    Column(modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                OverlineLabel("LIGHT & PROOF", color = c.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text("成片", style = DisplaySerif, color = c.onSurface)
            }
            if (photos.isNotEmpty()) {
                MarktimeButton("导入", onClick = onImportPhoto, style = MarktimeButtonStyle.TEXT)
            }
        }

        if (photos.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${photos.size} 张 · 原图无损",
                    style = MonoSmall,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    ChipToggle("全部", filterIndex == 0, { filterIndex = 0 })
                    ChipToggle("生活", filterIndex == 1, { filterIndex = 1 })
                    ChipToggle("工作", filterIndex == 2, { filterIndex = 2 })
                }
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                photos.isEmpty() -> LibraryEmpty(c, onGoCamera, onImportPhoto)
                filtered.isEmpty() -> Column(
                    Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 40.dp),
                ) {
                    Text("这个场景还没有成片。", style = DisplaySerif.copy(fontSize = 22.sp), color = c.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Text("换一个分类看看，或去拍一张新的。", style = BodyMedium, color = c.onSurfaceVariant)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(filtered, key = { it.id }) { photo ->
                        LibraryCell(photo = photo, onClick = { onOpenDetail(photo.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryEmpty(c: com.marktime.ui.theme.MarktimePalette, onGoCamera: () -> Unit, onImportPhoto: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Spacer(Modifier.height(26.dp))
        EmptyFrameGlyph(modifier = Modifier.size(104.dp), color = c.outline, accent = c.accent)
        Spacer(Modifier.height(26.dp))
        Text("还没有冲印的成片。", style = DisplaySerif.copy(fontSize = 26.sp), color = c.onSurface)
        Spacer(Modifier.height(10.dp))
        Text(
            "按下快门，剩下的交给我们。滤镜与水印保存为可随时重调的配方，原图始终干净。",
            style = BodyMedium,
            color = c.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        MarktimeButton("去拍第一张", onClick = onGoCamera)
        Spacer(Modifier.height(8.dp))
        MarktimeButton("从相册导入一张", onClick = onImportPhoto, style = MarktimeButtonStyle.OUTLINED)
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(20.dp).height(1.dp).background(c.accent))
            Spacer(Modifier.width(8.dp))
            Text("NON-DESTRUCTIVE · LOCAL ONLY", style = MonoSmall.copy(fontSize = 9.sp), color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun LibraryCell(photo: PhotoItem, onClick: () -> Unit) {
    val c = Marktime.colors
    val preset = remember(photo.recipe.filterId) {
        runCatching { BuiltinFilters.find(photo.recipe.filterId) }.getOrNull()
    }
    val sceneLabel = if (photo.sceneMode == SceneMode.WORK) "WORK" else "LIFE"
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = "${preset?.name ?: "成片"}，$sceneLabel，配方成片"
            },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.84f)
                .clip(RoundedCornerShape(6.dp))
                .background(c.surfaceVariant),
        ) {
            UriThumbnail(
                uri = photo.uri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                maxSide = 420,
            )
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.Black.copy(alpha = 0.46f))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Text(
                    sceneLabel,
                    style = MonoSmall.copy(fontSize = 8.sp, lineHeight = 10.sp, letterSpacing = 0.9.sp),
                    color = Color.White,
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                preset?.name ?: photo.recipe.filterId,
                style = LabelMedium.copy(fontSize = 11.sp),
                color = c.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (photo.recipe.watermark?.enabled == true) {
                Box(Modifier.size(4.dp).clip(RoundedCornerShape(2.dp)).background(c.accent))
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

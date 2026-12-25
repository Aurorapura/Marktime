package com.marktime.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marktime.core.filter.BuiltinFilters
import com.marktime.core.image.ImagePipeline
import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.RenderContext
import com.marktime.core.model.SceneMode
import com.marktime.ui.components.MarktimeButton
import com.marktime.ui.components.MarktimeButtonStyle
import com.marktime.ui.components.MarktimeDivider
import com.marktime.ui.components.MarktimeIconButton
import com.marktime.ui.components.OverlineLabel
import com.marktime.ui.theme.HeadlineSerif
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MonoReadout
import com.marktime.ui.theme.MonoSmall
import com.marktime.ui.theme.Overline
import com.marktime.ui.vm.MarktimeViewModel
import com.marktime.ui.vm.PhotoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 成片详情 — a film-strip proof sheet. The large image is the live render of the clean
 * original + saved recipe (never a baked thumbnail), so what you see matches the export.
 */
@Composable
fun DetailScreen(
    vm: MarktimeViewModel,
    photoId: Long,
    onBack: () -> Unit,
    onEdit: (String, PhotoRecipe, SceneMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    val context = LocalContext.current
    val photo = vm.photos.firstOrNull { it.id == photoId }

    var rendered by remember(photoId) { mutableStateOf<Bitmap?>(null) }
    var rendering by remember(photoId) { mutableStateOf(true) }
    var error by remember(photoId) { mutableStateOf<String?>(null) }
    var busy by remember(photoId) { mutableStateOf(false) }
    var notice by remember(photoId) { mutableStateOf<String?>(null) }
    var exportedUri by remember(photoId) { mutableStateOf<String?>(null) }

    LaunchedEffect(photo) {
        val p = photo ?: return@LaunchedEffect
        rendering = true
        error = null
        val out = runCatching {
            val src = withContext(Dispatchers.IO) {
                ImagePipeline.decodeForDisplay(context, Uri.parse(p.uri), 1440)
            }
            ImagePipeline.renderPhoto(
                context,
                src,
                p.recipe,
                RenderContext(nowMillis = p.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()),
            )
        }.getOrNull()
        if (out != null) rendered = out else error = "这张成片的源图已不可读取"
        rendering = false
    }

    Column(
        modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarktimeIconButton(Icons.Rounded.ArrowBack, "返回", onBack)
            Spacer(Modifier.width(2.dp))
            Text("成片", style = HeadlineSerif, color = c.onSurface, modifier = Modifier.weight(1f))
            if (photo != null) {
                Text(
                    if (photo.sceneMode == SceneMode.WORK) "WORK · 工作" else "LIFE · 生活",
                    style = Overline,
                    color = c.accent,
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                photo == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = c.accent, strokeWidth = 1.5.dp, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("正在读取成片…", style = MonoSmall, color = c.onSurfaceVariant)
                }
                error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("无法显影", style = HeadlineSerif.copy(fontSize = 19.sp), color = c.onSurface)
                    Spacer(Modifier.height(6.dp))
                    Text(error ?: "", style = LabelMedium, color = c.onSurfaceVariant)
                }
                rendered != null -> Image(
                    bitmap = rendered!!.asImageBitmap(),
                    contentDescription = "成片预览",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = c.accent, strokeWidth = 1.5.dp, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(if (rendering) "正在显影…" else "准备中…", style = MonoSmall, color = c.onSurfaceVariant)
                }
            }
        }

        if (photo != null) {
            FilmInfo(photo = photo)

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MarktimeButton(
                    text = "调整配方重出",
                    onClick = { onEdit(photo.uri, photo.recipe, photo.sceneMode) },
                    modifier = Modifier.weight(1f),
                )
                MarktimeButton(
                    text = if (busy) "导出中…" else "导出并分享",
                    onClick = {
                        if (busy) return@MarktimeButton
                        val cached = if (vm.lastExportPhotoId == photo.id) vm.lastExportUri else exportedUri
                        if (!cached.isNullOrBlank()) {
                            if (!shareImage(context, cached)) notice = "分享面板未能打开，请重试导出"
                        } else {
                            busy = true
                            notice = null
                            vm.exportEdited(Uri.parse(photo.uri), photo.recipe, photo.sceneMode, "detail") { id, out ->
                                busy = false
                                if (id > 0) {
                                    exportedUri = out
                                    notice = "已存入相册 · Pictures/Marktime"
                                    if (!shareImage(context, out)) notice = "已存入相册，但分享面板未能打开"
                                } else {
                                    notice = "导出失败，请检查存储权限后重试"
                                }
                            }
                        }
                    },
                    style = MarktimeButtonStyle.OUTLINED,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                "Pictures/Marktime" + if (exportedUri != null) " · 已导出" else " · 原图从未改动",
                style = MonoSmall.copy(fontSize = 10.sp),
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            AnimatedVisibility(visible = notice != null) {
                Text(
                    notice ?: "",
                    style = LabelMedium,
                    color = c.accent,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun FilmInfo(photo: PhotoItem) {
    val c = Marktime.colors
    val preset = remember(photo.recipe.filterId) {
        runCatching { BuiltinFilters.find(photo.recipe.filterId) }.getOrNull()
    }
    val intensity = photo.recipe.filterIntensity ?: preset?.lutIntensity ?: 0f
    val wm = photo.recipe.watermark
    val wmName = when {
        wm == null -> "未添加水印"
        !wm.enabled -> "已关闭"
        wm.name.isBlank() -> "自定义水印"
        else -> wm.name
    }
    val time = remember(photo.createdAt) {
        if (photo.createdAt > 0L) {
            SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault()).format(Date(photo.createdAt))
        } else "—"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        MarktimeDivider()
        Spacer(Modifier.height(8.dp))
        FilmRow("FILTER", "${preset?.name ?: photo.recipe.filterId} · ${(intensity * 100).roundToInt()}%")
        FilmRow("WATERMARK", wmName)
        FilmRow("TIME", time)
        Spacer(Modifier.height(4.dp))
        MarktimeDivider()
    }
}

@Composable
private fun FilmRow(label: String, value: String) {
    val c = Marktime.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = Overline, color = c.onSurfaceVariant, modifier = Modifier.width(86.dp))
        Text(value, style = MonoReadout.copy(fontSize = 12.sp, lineHeight = 17.sp), color = c.onSurface, modifier = Modifier.weight(1f))
    }
}


private fun shareImage(context: Context, uriString: String): Boolean {
    val uri = Uri.parse(uriString)
    // file:// 通过 Intent 外发会触发 FileUriExposedException，只分享相册里的 content:// 成片。
    if (uri.scheme == "file") return false
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = context.contentResolver.getType(uri) ?: "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        // EXTRA_STREAM 之外再给 ClipData：接收方才能从授予的读权限里解析 MediaStore uri。
        clipData = ClipData.newUri(context.contentResolver, "成片", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return runCatching {
        context.startActivity(
            Intent.createChooser(intent, "分享成片").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }.isSuccess
}

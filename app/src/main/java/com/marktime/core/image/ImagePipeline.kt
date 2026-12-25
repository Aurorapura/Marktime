package com.marktime.core.image

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.marktime.core.engine.OffscreenLutRenderer
import com.marktime.core.filter.BuiltinFilters
import com.marktime.core.model.PhotoRecipe
import com.marktime.core.model.RenderContext
import com.marktime.core.watermark.FontResolver
import com.marktime.core.watermark.WatermarkRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 图像编解码 / 渲染 / EXIF / MediaStore 保存管线。
 *
 * - ImageDecoder 统一用 SOFTWARE + sRGB，自动按 EXIF Orientation 转正（显示图与成片都转正）。
 * - 成片保存后以 ExifInterface 保留拍摄时间、相机、曝光等 EXIF（Orientation 重置为 NORMAL）。
 * - 时间水印：成片优先使用源图 EXIF 拍摄时间（DATETIME_ORIGINAL，其次 DATETIME）；
 *   没有 EXIF 时才使用调用方传入的 RenderContext.nowMillis。
 */
object ImagePipeline {

    private const val TAG = "ImagePipeline"
    private const val EXPORTS_DIR = "exports"
    private const val MAX_PROCESS_SIDE = 8192

    /**
     * A single offscreen renderer (EGL context + GL program + LUT texture cache + reusable
     * FBO/textures/readback buffers) shared by every renderPhoto caller. Previously renderPhoto
     * did `OffscreenLutRenderer(context).use { ... }` per photo, so a batch of N photos performed
     * N EGL initialisations, N shader compiles and N cold LUT parses/uploads on the export path.
     * render() is @Synchronized and the mutex also guarantees one render at a time, so the single
     * EGL context is never current on two threads at once. The context is kept for the app
     * process lifetime (one small pbuffer); on a render failure it is dropped and rebuilt.
     */
    private val rendererMutex = Mutex()
    private var sharedRenderer: OffscreenLutRenderer? = null

    private suspend fun withSharedRenderer(
        context: Context,
        block: (OffscreenLutRenderer) -> Bitmap
    ): Bitmap = rendererMutex.withLock {
        val appContext = context.applicationContext ?: context
        val renderer = sharedRenderer ?: OffscreenLutRenderer(appContext).also { sharedRenderer = it }
        try {
            block(renderer)
        } catch (t: Throwable) {
            try {
                renderer.close()
            } catch (_: Throwable) {
            }
            sharedRenderer = null
            throw t
        }
    }

    private val EXIF_DATE_TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT)
    private val DISPLAY_NAME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    /** 每个 EXIF 标签用 "yyyy:MM:dd HH:mm:ss" 时区用的是设备当前时区（EXIF 本身不带时区）。 */
    private val PRESERVED_EXIF_TAGS = arrayOf(
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_SCENE_CAPTURE_TYPE,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP
    )

    /**
     * 预览解码：最长边 <= maxSide，软件 ARGB_8888、可绘制、强制 sRGB（防 P3 色偏）。
     * ImageDecoder 默认应用 EXIF Orientation，无需再手动 rotate。
     */
    fun decodeForDisplay(context: Context, uri: Uri, maxSide: Int = 1440): Bitmap {
        return decodeSoftwareBitmap(context, uri, maxSide.coerceAtLeast(1))
    }

    private fun decodeSoftwareBitmap(context: Context, uri: Uri, maxSide: Int): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
            val width = info.size.width
            val height = info.size.height
            val longest = max(width, height)
            if (longest > maxSide) {
                val scale = maxSide.toFloat() / longest.toFloat()
                decoder.setTargetSize(
                    max(1, (width * scale).roundToInt()),
                    max(1, (height * scale).roundToInt())
                )
            }
        }
    }

    /**
     * 用一次 OffscreenLutRenderer（EGL 上下文只开一次、用完 use 关闭）完成滤镜，再叠加矢量水印。
     * 不回收调用方传入的 source；只回收自己创建的中间 Bitmap。返回值是新 Bitmap（调用方负责 recycle）。
     */
    suspend fun renderPhoto(
        context: Context,
        source: Bitmap,
        recipe: PhotoRecipe,
        contextData: RenderContext
    ): Bitmap = withContext(Dispatchers.Default) {
        currentCoroutineContext().ensureActive()

        var hardwareCopy: Bitmap? = null
        val input: Bitmap = if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false)?.also { hardwareCopy = it }
                ?: throw IOException("无法将硬件 Bitmap 转为软件 ARGB_8888")
        } else {
            source
        }

        var filtered: Bitmap? = null
        var result: Bitmap? = null
        try {
            val preset = try {
                BuiltinFilters.find(recipe.filterId)
            } catch (e: Exception) {
                BuiltinFilters.find("original")
            }
            val intensity = recipe.filterIntensity ?: preset.lutIntensity

            val rendered: Bitmap = withSharedRenderer(context) { renderer ->
                renderer.render(input, preset, intensity)
            }
            filtered = rendered

            var work = rendered
            // 硬性别名防线：水印只能画在全新副本上。即使滤镜/离屏回退将来返回了输入实例，
            // 或返回了可变的原图引用，也必须再 copy 一次，绝不在调用方的 source 上落笔。
            val aliasesInput = work === input || work === source
            if (aliasesInput || work.config != Bitmap.Config.ARGB_8888 || !work.isMutable) {
                val copy = work.copy(Bitmap.Config.ARGB_8888, true)
                    ?: throw IOException("无法创建可绘制的 ARGB_8888 Bitmap")
                if (work !== input && work !== source) work.recycle()
                work = copy
                filtered = copy
            }

            currentCoroutineContext().ensureActive()
            val watermark = recipe.watermark
            if (watermark != null && watermark.enabled) {
                val logo = FontResolver.loadLogo(context, watermark.logoPath)
                try {
                    WatermarkRenderer.draw(
                        canvas = Canvas(work),
                        imageWidth = work.width,
                        imageHeight = work.height,
                        spec = watermark,
                        contextData = contextData,
                        logoBitmap = logo,
                        appContext = context
                    )
                } finally {
                    logo?.recycle()
                }
            }

            result = work
            work
        } finally {
            if (result == null) {
                val intermediate = filtered
                if (intermediate != null && intermediate !== source && intermediate !== hardwareCopy) {
                    try {
                        intermediate.recycle()
                    } catch (_: Throwable) {
                    }
                }
            }
            val hardware = hardwareCopy
            if (hardware != null && hardware !== result) {
                try {
                    hardware.recycle()
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * 保存到系统相册（writeToGallery=true，API 29+ MediaStore, IS_PENDING 清理半成品）或
     * filesDir/exports（writeToGallery=false，返回 Uri.fromFile 的 file:// 字符串）。
     * 返回可直接回读的 uri 字符串。
     */
    fun saveBitmapToGallery(context: Context, bitmap: Bitmap, displayName: String, recipe: PhotoRecipe): String {
        val isPng = recipe.output.format.trim().uppercase().startsWith("PNG")
        val format = if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val mimeType = if (isPng) "image/png" else "image/jpeg"
        val quality = if (isPng) 100 else recipe.output.jpegQuality.coerceIn(70, 100)
        val extension = if (isPng) "png" else "jpg"
        val fileName = normalizedFileName(displayName, extension)
        return if (recipe.output.writeToGallery) {
            saveToMediaStore(context, bitmap, fileName, mimeType, format, quality)
        } else {
            saveToExports(context, bitmap, fileName, format, quality)
        }
    }

    private fun normalizedFileName(displayName: String, extension: String): String {
        val raw = displayName.trim()
        val withoutExtension = raw.replace(Regex("(?i)\\.(?:jpe?g|png)$"), "")
        var stem = withoutExtension
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
            .trim()
            .trimEnd('.')
        if (stem.isEmpty()) {
            stem = "Marktime_" + DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").format(LocalDateTime.now())
        }
        if (stem.length > 100) stem = stem.substring(0, 100)
        return "$stem.$extension"
    }

    private fun saveToMediaStore(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        mimeType: String,
        format: Bitmap.CompressFormat,
        quality: Int
    ): String {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Marktime")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val target = resolver.insert(collection, values)
            ?: throw IOException("无法在系统相册创建目标文件")
        try {
            val stream = resolver.openOutputStream(target)
                ?: throw IOException("无法打开系统相册输出流")
            stream.use { out ->
                if (!bitmap.compress(format, quality, out)) throw IOException("Bitmap 压缩失败")
            }
            val pendingDone = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(target, pendingDone, null, null)
            return target.toString()
        } catch (t: Throwable) {
            try {
                resolver.delete(target, null, null)
            } catch (_: Throwable) {
            }
            throw t
        }
    }

    private fun saveToExports(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        format: Bitmap.CompressFormat,
        quality: Int
    ): String {
        val dir = File(context.filesDir, EXPORTS_DIR)
        if (!dir.exists() && !dir.mkdirs()) throw IOException("无法创建导出目录")
        var target = File(dir, fileName)
        if (target.exists()) {
            val dot = fileName.lastIndexOf('.')
            val stem = if (dot > 0) fileName.substring(0, dot) else fileName
            val suffix = if (dot >= 0) fileName.substring(dot) else ""
            var index = 1
            while (target.exists() && index < 10_000) {
                target = File(dir, stem + "_" + index + suffix)
                index++
            }
            if (target.exists()) throw IOException("导出文件重名过多")
        }
        try {
            FileOutputStream(target).use { out ->
                if (!bitmap.compress(format, quality, out)) throw IOException("Bitmap 压缩失败")
            }
        } catch (t: Throwable) {
            try {
                if (target.exists()) target.delete()
            } catch (_: Throwable) {
            }
            throw t
        }
        return Uri.fromFile(target).toString()
    }

    /**
     * 读源图拍摄时间（EXIF DATETIME_ORIGINAL -> DATETIME，考虑 OffsetTimeOriginal，缺省设备时区）。
     * 读不到/格式非法返回 null。
     */
    fun readCaptureTimeMillis(context: Context, uri: Uri): Long? {
        return try {
            readExif(context, uri)?.let { captureTimeOf(it) }
        } catch (t: Exception) {
            null
        }
    }

    private fun readExif(context: Context, uri: Uri): ExifInterface? {
        return context.contentResolver.openInputStream(uri)?.use { stream -> ExifInterface(stream) }
    }

    private fun captureTimeOf(exif: ExifInterface): Long? {
        val original = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.sanitizeExifText()
        val fallback = exif.getAttribute(ExifInterface.TAG_DATETIME)?.sanitizeExifText()
        val raw: String
        val offsetText: String?
        if (!original.isNullOrEmpty()) {
            raw = original
            offsetText = exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)?.sanitizeExifText()
        } else if (!fallback.isNullOrEmpty()) {
            raw = fallback
            offsetText = exif.getAttribute(ExifInterface.TAG_OFFSET_TIME)?.sanitizeExifText()
        } else {
            return null
        }
        return try {
            val local = LocalDateTime.parse(raw, EXIF_DATE_TIME)
            val offset = offsetText?.let { text -> runCatching { ZoneOffset.of(text) }.getOrNull() }
            val instant = if (offset != null) {
                OffsetDateTime.of(local, offset).toInstant()
            } else {
                local.atZone(ZoneId.systemDefault()).toInstant()
            }
            instant.toEpochMilli()
        } catch (t: Exception) {
            null
        }
    }

    private fun String.sanitizeExifText(): String = trim().trim('\u0000').trim()

    /**
     * 高层一步接口：全尺寸解码（>8192 长边按 targetSize 缩到 8192，50MP 可保持原尺寸）
     * -> 用该照片的 EXIF 拍摄时间填 RenderContext.nowMillis -> renderPhoto -> 保存 -> 写 EXIF -> 回收。
     *
     * 返回保存后的 uri 字符串（相册 content:// 或本地 file://）。
     */
    suspend fun processUriToGallery(
        context: Context,
        sourceUri: Uri,
        recipe: PhotoRecipe,
        contextData: RenderContext,
        nameSuffix: String = ""
    ): String = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()

        var sourceExif: ExifInterface? = null
        var captureTime: Long? = null
        try {
            sourceExif = readExif(context, sourceUri)
            captureTime = sourceExif?.let { captureTimeOf(it) }
        } catch (t: Exception) {
            sourceExif = null
        }

        // 工作水印必须用拍摄时间：有 EXIF 就优先 EXIF，其次才是调用方传入的时间/当前时间。
        val effectiveNow = captureTime
            ?: contextData.nowMillis.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val renderContext = RenderContext(
            nowMillis = effectiveNow,
            locationText = contextData.locationText,
            latitude = contextData.latitude,
            longitude = contextData.longitude,
            projectName = contextData.projectName,
            note = contextData.note,
            weatherText = contextData.weatherText,
            customValues = contextData.customValues
        )

        val decoded = decodeSoftwareBitmap(context, sourceUri, MAX_PROCESS_SIDE)
        val rendered: Bitmap = try {
            currentCoroutineContext().ensureActive()
            renderPhoto(context, decoded, recipe, renderContext)
        } catch (t: Throwable) {
            if (!decoded.isRecycled) decoded.recycle()
            throw t
        }
        if (rendered !== decoded && !decoded.isRecycled) decoded.recycle()

        // 批量任务里多张照片的 EXIF 拍摄时间常落在同一秒；仅用时间戳会让 displayName 冲突。
        // 调用方（BatchProcessor）传入带 itemId 的 suffix，保证同批输出文件名唯一。
        val displayName = "Marktime_" + DISPLAY_NAME_FORMATTER.format(
            Instant.ofEpochMilli(effectiveNow).atZone(ZoneId.systemDefault())
        ) + nameSuffix
        try {
            val saved = saveBitmapToGallery(context, rendered, displayName, recipe)
            if (recipe.output.preserveExif) {
                applyExifSafely(context, Uri.parse(saved), sourceExif, rendered.width, rendered.height)
            }
            currentCoroutineContext().ensureActive()
            saved
        } finally {
            if (!rendered.isRecycled) rendered.recycle()
        }
    }

    private fun applyExifSafely(
        context: Context,
        outputUri: Uri,
        sourceExif: ExifInterface?,
        width: Int,
        height: Int
    ) {
        try {
            if (outputUri.scheme?.lowercase() == "file") {
                val path = outputUri.path ?: return
                val out = ExifInterface(path)
                writeExif(out, sourceExif, width, height)
                out.saveAttributes()
            } else {
                val descriptor = context.contentResolver.openFileDescriptor(outputUri, "rw") ?: return
                descriptor.use { pfd ->
                    val out = ExifInterface(pfd.fileDescriptor)
                    writeExif(out, sourceExif, width, height)
                    out.saveAttributes()
                }
            }
        } catch (t: Throwable) {
            // EXIF 失败不影响已经保存的图像文件。
            Log.w(TAG, "写入 EXIF 失败，保留已保存的图像", t)
        }
    }

    private fun writeExif(out: ExifInterface, sourceExif: ExifInterface?, width: Int, height: Int) {
        if (sourceExif != null) {
            for (tag in PRESERVED_EXIF_TAGS) {
                try {
                    val value = sourceExif.getAttribute(tag)
                    if (!value.isNullOrEmpty()) out.setAttribute(tag, value)
                } catch (_: Exception) {
                    // 单个标签不受支持时不影响其他标签和图像保存。
                }
            }
        }
        out.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        out.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
        out.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
    }
}

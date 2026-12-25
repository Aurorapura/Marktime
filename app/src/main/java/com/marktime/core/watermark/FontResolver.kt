package com.marktime.core.watermark

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * 字体与 Logo 资源解析。
 *
 * 字体支持：系统族名（sans_serif/serif/monospace 等）、`assets:fonts/xxx.ttf` 内置字体、
 * 以 `/` 或 `file:` 开头的本地字体文件路径；加载失败一律回退到系统 sans-serif，不抛异常。
 * Logo 支持绝对文件路径、`file:` / `content:` URI、`assets:` 内置资源；用 inSampleSize
 * 将最长边压到不超过 512px，避免超大 Logo 解码爆内存。
 */
object FontResolver {

    @Volatile
    private var appContext: Context? = null

    /** 提供给没有 Context 入参的 WatermarkRenderer.draw 作为兜底。 */
    fun cachedContext(): Context? = appContext

    internal fun rememberContext(context: Context) {
        appContext = context.applicationContext
    }

    /** 解析字体；context 仅用于 assets 字体，系统族名不依赖它。 */
    fun resolve(context: Context, fontFamily: String, bold: Boolean): Typeface {
        rememberContext(context)
        return resolveInternal(context, fontFamily, bold)
    }

    /** 没有 Context 可用时（WatermarkRenderer.draw 的旧签名）走这份缓存上下文。 */
    fun resolveWithCachedContext(fontFamily: String, bold: Boolean): Typeface {
        return resolveInternal(appContext, fontFamily, bold)
    }

    private fun resolveInternal(context: Context?, fontFamily: String, bold: Boolean): Typeface {
        val style = if (bold) Typeface.BOLD else Typeface.NORMAL
        val family = fontFamily.trim()
        return try {
            when {
                family.isEmpty() || family.equals("default", ignoreCase = true) ->
                    Typeface.create(Typeface.SANS_SERIF, style)

                family.startsWith("assets:", ignoreCase = true) -> {
                    val path = family.substring("assets:".length).trimStart('/')
                        .let { if (it.startsWith("assets/")) it.removePrefix("assets/") else it }
                    if (context != null && path.isNotEmpty()) {
                        Typeface.createFromAsset(context.assets, path)
                    } else {
                        Typeface.create(Typeface.SANS_SERIF, style)
                    }
                }

                family.startsWith("/") || family.startsWith("file:") -> {
                    val path = if (family.startsWith("file:")) Uri.parse(family).path else family
                    val file = path?.let { File(it) }
                    if (file != null && file.isFile) {
                        Typeface.createFromFile(file)
                    } else {
                        Typeface.create(Typeface.SANS_SERIF, style)
                    }
                }

                else -> Typeface.create(normalizeSystemFamily(family), style)
            }
        } catch (t: Throwable) {
            try {
                Typeface.create(Typeface.SANS_SERIF, style)
            } catch (t2: Throwable) {
                Typeface.DEFAULT
            }
        }
    }

    private fun normalizeSystemFamily(family: String): String = when (family.lowercase()) {
        "sans_serif", "sans-serif", "sans" -> "sans-serif"
        "serif" -> "serif"
        "monospace", "mono" -> "monospace"
        else -> family
    }

    /** 解码本地 Logo；路径无效或解码失败返回 null。 */
    fun loadLogo(context: Context, logoPath: String?): Bitmap? {
        val raw = logoPath?.trim().orEmpty()
        if (raw.isEmpty()) return null
        rememberContext(context)
        return try {
            val isAsset = raw.startsWith("assets:", ignoreCase = true)
            val isContent = raw.startsWith("content:", ignoreCase = true)
            val assetPath = if (isAsset) {
                raw.substring("assets:".length).trimStart('/')
                    .let { if (it.startsWith("assets/")) it.removePrefix("assets/") else it }
            } else {
                ""
            }
            val file: File? = when {
                isAsset || isContent -> null
                raw.startsWith("file:", ignoreCase = true) -> Uri.parse(raw).path?.let { File(it) }
                else -> File(raw)
            }
            if (!isAsset && !isContent && (file == null || !file.isFile)) return null
            if (isAsset && assetPath.isEmpty()) return null

            val open: () -> InputStream? = {
                when {
                    isAsset -> context.assets.open(assetPath)
                    isContent -> context.contentResolver.openInputStream(Uri.parse(raw))
                    else -> FileInputStream(file!!)
                }
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return null

            var sampleSize = 1
            while (maxOf(width, height) / sampleSize > 512) sampleSize *= 2

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            }
            open()?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (t: Throwable) {
            null
        }
    }
}

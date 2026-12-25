package com.marktime.ui.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

private fun extensionOf(context: Context, uri: Uri): String {
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
    return when {
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("heic") -> "heic"
        mime.contains("font/otf") || mime.contains("opentype") -> "otf"
        mime.contains("font/ttf") || mime.contains("truetype") -> "ttf"
        else -> "jpg"
    }
}

/**
 * Copies a picker URI into filesDir/imports. The photo picker's grant can expire with the
 * process, so Library records must point at a private copy we can always read back.
 * Returns a file:// URI string, or null when the stream cannot be read.
 */
suspend fun importIntoPrivate(context: Context, uri: Uri, prefix: String = "imp"): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "imports").apply { mkdirs() }
            val target = File(
                dir,
                "${prefix}_${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}.${extensionOf(context, uri)}",
            )
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            }
            if (target.length() > 0L) Uri.fromFile(target).toString() else {
                target.delete()
                null
            }
        }.getOrNull()
    }

/**
 * Copies a picker URI into a named sub-folder of filesDir (logo / fonts) under a caller-supplied
 * file name. Returns the absolute file path — FontResolver accepts leading "/" paths.
 */
suspend fun copyIntoAppFiles(
    context: Context,
    uri: Uri,
    subdir: String,
    fileName: String,
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.filesDir, subdir).apply { mkdirs() }
        val target = File(dir, fileName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { out -> input.copyTo(out) }
        }
        if (target.length() > 0L) target.absolutePath else {
            target.delete()
            null
        }
    }.getOrNull()
}

/** Guesses the on-disk extension for a picked font file (ttf fallback). */
fun fontFileExtension(context: Context, uri: Uri): String =
    extensionOf(context, uri).let { if (it == "otf" || it == "ttf") it else "ttf" }

/** Guesses the on-disk extension for a picked logo image (png/webp/jpg). */
fun imageFileExtension(context: Context, uri: Uri): String =
    extensionOf(context, uri).let { if (it == "png" || it == "webp") it else "jpg" }

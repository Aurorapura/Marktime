package com.marktime.core.engine

import android.content.Context
import android.opengl.GLES20
import android.util.LruCache
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/** Small platform bridge kept testable: LUT text never needs Android in the parser. */
fun interface LutTextSource {
    fun read(path: String): String

    companion object {
        fun fromContext(context: Context): LutTextSource {
            val appContext = context.applicationContext ?: context
            val assets = appContext.assets
            return LutTextSource { path ->
                assets.open(path).bufferedReader(Charset.forName("UTF-8")).use { it.readText() }
            }
        }
    }
}

/** The texture id to bind on unit 1 plus the mix actually applied for this frame. */
data class LutTextureBinding(
    val textureId: Int,
    val lutMix: Float,
    val lutSize: Int
)

/**
 * Asset-path LRU cache of parsed 3D LUTs and their 2D atlas textures.
 *
 * Atlas layout (must stay in lockstep with LutProgram's `marktime_lutColor`):
 *   width = N * N, height = N
 *   x = b * N + r, y = g
 *   pixelIndex = y * (N * N) + b * N + r
 * Every atlas pixel is four bytes RGBA_8888; row 0 is G=0.
 *
 * All texture methods require the EGL context that owns the textures to be current on the
 * calling thread. The cache is synchronized, but GL contexts are still per-thread state.
 */
class LutTextureCache(
    private val source: LutTextSource,
    // Must hold every bundled preset: the catalog has 8 entries, so an LRU of 6 evicted and
    // re-parsed/re-uploaded a 33^3 LUT on the GL thread every time the user looped through the
    // strip. 16 leaves headroom for imported presets while staying a few MB of texture memory.
    maxEntries: Int = 16
) : AutoCloseable {
    constructor(context: Context, maxEntries: Int = 16) :
        this(LutTextSource.fromContext(context), maxEntries)

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    private class Entry(val lut: Lut3D, val textureId: Int)

    private val cache = object : LruCache<String, Entry>(maxEntries) {
        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Entry, newValue: Entry?) {
            // Called from get/put/evictAll while the owning GL context is current.
            GLES20.glDeleteTextures(1, intArrayOf(oldValue.textureId), 0)
        }
    }

    private var placeholderTexture: Int = 0
    private var closed: Boolean = false

    /**
     * Returns the LUT texture to bind. A null path or zero intensity returns the 1x1 placeholder
     * with mix 0, letting the shader skip LUT sampling without an incomplete texture unit.
     */
    @Synchronized
    fun bind(assetPath: String?, intensity: Float): LutTextureBinding {
        check(!closed) { "LutTextureCache is closed" }
        val mix = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 0f
        if (assetPath.isNullOrBlank() || mix <= 0.0001f) {
            return LutTextureBinding(ensurePlaceholder(), 0f, DEFAULT_LUT_SIZE)
        }
        val entry = getOrLoad(assetPath)
        return LutTextureBinding(entry.textureId, mix, entry.lut.size)
    }

    /** Accessible for callers that want to bind a neutral texture explicitly. */
    @Synchronized
    fun placeholderTextureId(): Int {
        check(!closed) { "LutTextureCache is closed" }
        return ensurePlaceholder()
    }

    private fun getOrLoad(assetPath: String): Entry {
        val cached = cache.get(assetPath)
        if (cached != null) return cached

        val lut = LutParser.parse(source.read(assetPath))
        val textureId = uploadAtlas(lut)
        val entry = Entry(lut, textureId)
        cache.put(assetPath, entry)
        return entry
    }

    private fun uploadAtlas(lut: Lut3D): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        if (ids[0] == 0) throw IllegalStateException("glGenTextures failed for LUT atlas")
        val textureId = ids[0]
        try {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE
            )
            val buffer = packAtlasRgba(lut)
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
            try {
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
                    lut.size * lut.size, lut.size, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer
                )
            } finally {
                GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
            }
            requireGlOk("Uploading LUT atlas")
            return textureId
        } catch (t: Throwable) {
            GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            throw t
        }
    }

    private fun packAtlasRgba(lut: Lut3D): ByteBuffer {
        val n = lut.size
        val width = n * n
        val height = n
        val buffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        val floats = lut.floats
        for (g in 0 until n) {
            for (b in 0 until n) {
                for (r in 0 until n) {
                    val i = ((b * n + g) * n + r) * 3
                    buffer.put(byteFromUnit(floats[i]))
                    buffer.put(byteFromUnit(floats[i + 1]))
                    buffer.put(byteFromUnit(floats[i + 2]))
                    buffer.put(0xFF.toByte())
                }
            }
        }
        buffer.flip()
        return buffer
    }

    private fun ensurePlaceholder(): Int {
        if (placeholderTexture != 0) return placeholderTexture
        val id = createPlaceholderGlTexture()
        placeholderTexture = id
        return id
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        cache.evictAll()
        val placeholder = placeholderTexture
        placeholderTexture = 0
        if (placeholder != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(placeholder), 0)
        }
    }

    private fun byteFromUnit(value: Float): Byte {
        val clamped = when {
            value.isNaN() -> 0f
            value <= 0f -> 0f
            value >= 1f -> 1f
            else -> value
        }
        return (clamped * 255f + 0.5f).toInt().toByte()
    }

    companion object {
        const val DEFAULT_LUT_SIZE = 33
    }
}

/** One-pixel white RGBA texture used whenever no LUT is active. */
internal fun createPlaceholderGlTexture(): Int {
    val ids = IntArray(1)
    GLES20.glGenTextures(1, ids, 0)
    if (ids[0] == 0) throw IllegalStateException("glGenTextures failed for placeholder texture")
    val id = ids[0]
    try {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE
        )
        val bytes = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        bytes.put(0xFF.toByte())
        bytes.put(0xFF.toByte())
        bytes.put(0xFF.toByte())
        bytes.put(0xFF.toByte())
        bytes.flip()
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bytes
        )
        requireGlOk("Uploading placeholder texture")
        return id
    } catch (t: Throwable) {
        GLES20.glDeleteTextures(1, intArrayOf(id), 0)
        throw t
    }
}

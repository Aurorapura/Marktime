package com.marktime.core.engine

/**
 * 3D LUT in the standard Adobe .cube row order: R fastest, then G, then B.
 *
 * `floats[((b * size + g) * size + r) * 3 + c]` is channel `c` at grid point `(r, g, b)`.
 * The grid coordinates are normalized fractions of the LUT input domain, so even a file with
 * DOMAIN_MIN/DOMAIN_MAX other than 0..1 is sampled over [0, 1] without losing the full table.
 */
data class Lut3D(val size: Int, val floats: FloatArray) {
    init {
        require(size >= 2) { "Lut3D size must be at least 2, got $size" }
        val expected = size * size * size * 3
        require(floats.size == expected) {
            "Lut3D size $size needs $expected floats, got ${floats.size}"
        }
    }

    /** Trilinear lookup. Inputs outside [0, 1] are clamped to the table edge. */
    fun sample(r: Float, g: Float, b: Float): FloatArray =
        sampleInto(r, g, b, FloatArray(3))

    /** Allocation-free trilinear lookup into a caller supplied three-element array. */
    fun sampleInto(r: Float, g: Float, b: Float, out: FloatArray): FloatArray {
        require(out.size >= 3) { "out must have at least 3 elements" }
        val n = size
        val maxIndex = n - 1
        val rScaled = clampUnit(r) * maxIndex
        val gScaled = clampUnit(g) * maxIndex
        val bScaled = clampUnit(b) * maxIndex

        val r0 = rScaled.toInt().coerceAtMost(maxIndex)
        val g0 = gScaled.toInt().coerceAtMost(maxIndex)
        val b0 = bScaled.toInt().coerceAtMost(maxIndex)
        val r1 = if (r0 < maxIndex) r0 + 1 else maxIndex
        val g1 = if (g0 < maxIndex) g0 + 1 else maxIndex
        val b1 = if (b0 < maxIndex) b0 + 1 else maxIndex
        val fr = rScaled - r0
        val fg = gScaled - g0
        val fb = bScaled - b0

        val w000 = (1f - fr) * (1f - fg) * (1f - fb)
        val w100 = fr * (1f - fg) * (1f - fb)
        val w010 = (1f - fr) * fg * (1f - fb)
        val w110 = fr * fg * (1f - fb)
        val w001 = (1f - fr) * (1f - fg) * fb
        val w101 = fr * (1f - fg) * fb
        val w011 = (1f - fr) * fg * fb
        val w111 = fr * fg * fb

        val i000 = ((b0 * n + g0) * n + r0) * 3
        val i100 = ((b0 * n + g0) * n + r1) * 3
        val i010 = ((b0 * n + g1) * n + r0) * 3
        val i110 = ((b0 * n + g1) * n + r1) * 3
        val i001 = ((b1 * n + g0) * n + r0) * 3
        val i101 = ((b1 * n + g0) * n + r1) * 3
        val i011 = ((b1 * n + g1) * n + r0) * 3
        val i111 = ((b1 * n + g1) * n + r1) * 3

        for (c in 0..2) {
            out[c] = floats[i000 + c] * w000 +
                floats[i100 + c] * w100 +
                floats[i010 + c] * w010 +
                floats[i110 + c] * w110 +
                floats[i001 + c] * w001 +
                floats[i101 + c] * w101 +
                floats[i011 + c] * w011 +
                floats[i111 + c] * w111
        }
        return out
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Lut3D) return false
        return size == other.size && floats.contentEquals(other.floats)
    }

    override fun hashCode(): Int = 31 * size + floats.contentHashCode()

    private fun clampUnit(value: Float): Float = when {
        value.isNaN() -> 0f
        value <= 0f -> 0f
        value >= 1f -> 1f
        else -> value
    }
}

/** Pure Kotlin Adobe .cube parser. It never touches Android classes. */
object LutParser {
    private val WHITESPACE = Regex("\\s+")

    fun parse(text: String): Lut3D {
        var size = 0
        var sawSize = false
        var data: ArrayList<Float>? = null
        var domainMin: FloatArray? = null
        var domainMax: FloatArray? = null

        // Remove a UTF-8 BOM if the text was read verbatim from disk.
        val body = text.removePrefix("\uFEFF")
        for (rawLine in body.lineSequence()) {
            // .cube files use '#' for whole-line comments; tolerate trailing comments too.
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val tokens = line.split(WHITESPACE)
            val keyword = tokens[0].uppercase()
            when (keyword) {
                "TITLE" -> Unit
                "LUT_3D_SIZE" -> {
                    require(!sawSize) { "Duplicate LUT_3D_SIZE" }
                    require(tokens.size >= 2) { "LUT_3D_SIZE needs a size" }
                    val parsed = tokens[1].toIntOrNull()
                        ?: throw IllegalArgumentException("Invalid LUT_3D_SIZE: ${tokens[1]}")
                    require(parsed >= 2) { "LUT_3D_SIZE must be at least 2, got $parsed" }
                    size = parsed
                    sawSize = true
                }
                "LUT_1D_SIZE", "LUT_1D_INPUT_RANGE" -> {
                    throw IllegalArgumentException("1D LUTs are not supported")
                }
                "LUT_3D_INPUT_RANGE" -> {
                    require(tokens.size >= 3) { "LUT_3D_INPUT_RANGE needs two values" }
                    parseFinite(tokens[1], "LUT_3D_INPUT_RANGE")
                    parseFinite(tokens[2], "LUT_3D_INPUT_RANGE")
                }
                "DOMAIN_MIN" -> domainMin = parseTriple(tokens, "DOMAIN_MIN")
                "DOMAIN_MAX" -> domainMax = parseTriple(tokens, "DOMAIN_MAX")
                else -> {
                    val r = tokens[0].toFloatOrNull()
                        ?: throw IllegalArgumentException("Unsupported .cube directive: ${tokens[0]}")
                    require(tokens.size == 3) {
                        "Expected three floats per LUT row, got '${line}'"
                    }
                    val g = tokens[1].toFloatOrNull()
                        ?: throw IllegalArgumentException("Invalid float '${tokens[1]}' in row '$line'")
                    val b = tokens[2].toFloatOrNull()
                        ?: throw IllegalArgumentException("Invalid float '${tokens[2]}' in row '$line'")
                    require(r.isFinite() && g.isFinite() && b.isFinite()) {
                        "Non-finite LUT value in row '$line'"
                    }
                    require(sawSize) { "LUT data appeared before LUT_3D_SIZE" }
                    val list = data ?: ArrayList<Float>(size * size * size * 3).also { data = it }
                    list.add(r)
                    list.add(g)
                    list.add(b)
                }
            }
        }

        require(sawSize) { "Missing LUT_3D_SIZE" }
        // DOMAIN_MIN/MAX describe the input domain represented by the table rows. Because rows
        // are uniformly spaced over that domain, sampling with normalized [0, 1] coordinates is
        // already the domain normalization. Validate the pair but do not rescale the outputs.
        val min = domainMin ?: floatArrayOf(0f, 0f, 0f)
        val max = domainMax ?: floatArrayOf(1f, 1f, 1f)
        for (c in 0..2) {
            require(max[c] > min[c]) {
                "DOMAIN_MAX must be greater than DOMAIN_MIN on channel $c"
            }
        }

        val values = data ?: throw IllegalArgumentException("LUT_3D_SIZE given but no LUT rows found")
        val expected = size * size * size * 3
        require(values.size == expected) {
            "Expected $expected LUT floats for size $size, got ${values.size}"
        }
        return Lut3D(size, values.toFloatArray())
    }

    /** Alias that makes call sites read naturally next to Lut3D. */
    fun parseCube(text: String): Lut3D = parse(text)

    private fun parseTriple(tokens: List<String>, directive: String): FloatArray {
        require(tokens.size >= 4) { "$directive needs three values" }
        return floatArrayOf(
            parseFinite(tokens[1], directive),
            parseFinite(tokens[2], directive),
            parseFinite(tokens[3], directive)
        )
    }

    private fun parseFinite(token: String, directive: String): Float {
        val value = token.toFloatOrNull()
            ?: throw IllegalArgumentException("Invalid float '$token' in $directive")
        require(value.isFinite()) { "Non-finite value in $directive" }
        return value
    }
}

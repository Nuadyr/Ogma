package io.github.nuadyr.ogma
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/** The adjustments chosen for a print. All off leaves the pixels exactly as rendered. */
data class Look(
    val sharpen: Boolean = false,
    val deblur: Boolean = false,
    val denoise: Boolean = false,
    val lighter: Boolean = false,
    val richer: Boolean = false,
) {
    val isPlain get() = this == Look()
}

/** Filters on ARGB pixels. Radii are in pixels at the printer's 360 dpi. */
object Enhance {
    /** How many rows around a strip the filters can read: noise 2, deblur 9, sharpen 1. */
    const val MARGIN = 12

    private const val NOISE_RADIUS = 2
    private const val NOISE_LIMIT = 28
    private const val DEBLUR_RADIUS = 3
    private const val DEBLUR_SIGMA = 1.2f
    private const val DEBLUR_PASSES = 3
    private const val DEBLUR_LIMIT = 48f
    private const val SHARPEN_AMOUNT = 1.2f
    private const val SHARPEN_THRESHOLD = 2
    private const val GAMMA = 0.85f
    private const val SATURATION = 1.15f
    private const val CONTRAST = 1.08f

    private val kernel =
        FloatArray(2 * DEBLUR_RADIUS + 1) {
            val d = (it - DEBLUR_RADIUS) / DEBLUR_SIGMA
            exp(-d * d / 2)
        }.let { k ->
            val sum = k.sum()
            FloatArray(k.size) { k[it] / sum }
        }

    private val gamma = IntArray(256) { (255 * (it / 255f).pow(GAMMA)).roundToInt() }

    fun apply(
        pixels: IntArray,
        width: Int,
        height: Int,
        look: Look,
    ) {
        if (look.denoise) denoise(pixels, width, height)
        if (look.deblur) deblur(pixels, width, height)
        if (look.sharpen) sharpen(pixels, width, height)
        if (look.lighter || look.richer) tone(pixels, width * height, look)
    }

    private fun luma(c: Int) = ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8

    private fun rgb(
        r: Int,
        g: Int,
        b: Int,
    ) = (255 shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun shift(
        c: Int,
        d: Int,
    ) = rgb((c shr 16 and 255) + d, (c shr 8 and 255) + d, (c and 255) + d)

    /** Averages each pixel with nearby pixels of similar brightness, so that edges survive. */
    private fun denoise(
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        val source = pixels.copyOf(width * height)
        val light = IntArray(width * height) { luma(source[it]) }
        for (y in 0 until height) {
            for (x in 0 until width) {
                val at = y * width + x
                val centre = light[at]
                var r = 0
                var g = 0
                var b = 0
                var n = 0
                for (j in maxOf(0, y - NOISE_RADIUS)..minOf(height - 1, y + NOISE_RADIUS)) {
                    for (i in maxOf(0, x - NOISE_RADIUS)..minOf(width - 1, x + NOISE_RADIUS)) {
                        val k = j * width + i
                        if (abs(light[k] - centre) < NOISE_LIMIT) {
                            val c = source[k]
                            r += c shr 16 and 255
                            g += c shr 8 and 255
                            b += c and 255
                            n++
                        }
                    }
                }
                pixels[at] = rgb((r + n / 2) / n, (g + n / 2) / n, (b + n / 2) / n)
            }
        }
    }

    /** Van Cittert deconvolution of a slight, even blur. It cannot recover a badly blurred picture. */
    private fun deblur(
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        val size = width * height
        val seen = FloatArray(size) { luma(pixels[it]).toFloat() }
        val guess = seen.copyOf()
        val across = FloatArray(size)
        repeat(DEBLUR_PASSES) {
            for (y in 0 until height) {
                val row = y * width
                for (x in 0 until width) {
                    var sum = 0f
                    for (k in kernel.indices) {
                        sum += kernel[k] * guess[row + (x + k - DEBLUR_RADIUS).coerceIn(0, width - 1)]
                    }
                    across[row + x] = sum
                }
            }
            for (y in 0 until height) {
                for (x in 0 until width) {
                    var sum = 0f
                    for (k in kernel.indices) {
                        sum += kernel[k] * across[(y + k - DEBLUR_RADIUS).coerceIn(0, height - 1) * width + x]
                    }
                    val at = y * width + x
                    guess[at] = (guess[at] + seen[at] - sum).coerceIn(0f, 255f)
                }
            }
        }
        for (i in 0 until size) {
            val d = (guess[i] - seen[i]).coerceIn(-DEBLUR_LIMIT, DEBLUR_LIMIT).roundToInt()
            if (d != 0) pixels[i] = shift(pixels[i], d)
        }
    }

    /** Unsharp mask on brightness only. Very small differences are left alone, to avoid adding grain. */
    private fun sharpen(
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        val light = IntArray(width * height) { luma(pixels[it]) }
        for (y in 0 until height) {
            val up = maxOf(0, y - 1) * width
            val row = y * width
            val down = minOf(height - 1, y + 1) * width
            for (x in 0 until width) {
                val l = maxOf(0, x - 1)
                val r = minOf(width - 1, x + 1)
                val soft =
                    (
                        light[up + l] + 2 * light[up + x] + light[up + r] +
                            2 * light[row + l] + 4 * light[row + x] + 2 * light[row + r] +
                            light[down + l] + 2 * light[down + x] + light[down + r] + 8
                    ) / 16
                val d = light[row + x] - soft
                if (abs(d) > SHARPEN_THRESHOLD) {
                    pixels[row + x] = shift(pixels[row + x], (d * SHARPEN_AMOUNT).roundToInt())
                }
            }
        }
    }

    private fun tone(
        pixels: IntArray,
        size: Int,
        look: Look,
    ) {
        for (i in 0 until size) {
            var c = pixels[i]
            if (look.lighter) c = rgb(gamma[c shr 16 and 255], gamma[c shr 8 and 255], gamma[c and 255])
            if (look.richer) {
                val y = luma(c)

                fun boost(v: Int) = ((y + (v - y) * SATURATION - 128) * CONTRAST + 128).roundToInt()
                c = rgb(boost(c shr 16 and 255), boost(c shr 8 and 255), boost(c and 255))
            }
            pixels[i] = c
        }
    }
}

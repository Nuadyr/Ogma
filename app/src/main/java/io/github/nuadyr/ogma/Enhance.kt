package io.github.nuadyr.ogma
import kotlin.math.abs
import kotlin.math.roundToInt

/** The adjustment chosen for a print. [DEFAULT] leaves the pixels exactly as rendered. */
enum class Look {
    DEFAULT,
    RICHER,
    SHARPEN,
}

/** Filters on ARGB pixels. */
object Enhance {
    /** How many rows around a strip the filters can read: sharpen reads 1. */
    const val MARGIN = 1

    private const val SHARPEN_AMOUNT = 1.2f
    private const val SHARPEN_THRESHOLD = 2
    private const val SATURATION = 1.15f
    private const val CONTRAST = 1.08f
    private const val PAPER_WHITE = 224

    fun apply(
        pixels: IntArray,
        width: Int,
        height: Int,
        look: Look,
    ) {
        when (look) {
            Look.DEFAULT -> Unit
            Look.RICHER -> richer(pixels, width * height)
            Look.SHARPEN -> sharpen(pixels, width, height)
        }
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

    /**
     * Unsharp mask on brightness only. Very small differences are left alone, to avoid adding grain.
     * Nearly white pixels become pure white, so that faint specks beside lines do not print as dots.
     */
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
                val c = pixels[row + x]
                if (minOf(c shr 16 and 255, c shr 8 and 255, c and 255) >= PAPER_WHITE) {
                    pixels[row + x] = rgb(255, 255, 255)
                    continue
                }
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

    private fun richer(
        pixels: IntArray,
        size: Int,
    ) {
        for (i in 0 until size) {
            val c = pixels[i]
            val y = luma(c)

            fun boost(v: Int) = ((y + (v - y) * SATURATION - 128) * CONTRAST + 128).roundToInt()
            pixels[i] = rgb(boost(c shr 16 and 255), boost(c shr 8 and 255), boost(c and 255))
        }
    }
}

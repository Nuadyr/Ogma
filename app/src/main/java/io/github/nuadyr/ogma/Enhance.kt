package io.github.nuadyr.ogma
import kotlin.math.abs
import kotlin.math.roundToInt

/** The adjustment chosen for a print. [DEFAULT] leaves the pixels exactly as rendered. */
enum class Look {
    DEFAULT,
    RICHER,
    SHARPEN,
}

/**
 * Filters on opaque ARGB pixels, stored row by row with no padding between rows.
 *
 * Rules that callers and future changes depend on:
 * - Pixels change in place. Only the first width x height entries are used, so a larger buffer is allowed.
 * - The same input always gives the same output. Changing a constant, a rounding step or the order of the
 *   arithmetic changes what prints.
 * - A pixel that a filter rewrites becomes fully opaque.
 */
object Enhance {
    /** Rows of context a strip needs above and below, so that it matches filtering the whole page. */
    const val MARGIN = 1

    /** Strength of the unsharp mask. */
    private const val SHARPEN_AMOUNT = 1.2f

    /** Brightness differences up to this are treated as grain and left alone. */
    private const val SHARPEN_THRESHOLD = 2

    /** Each channel's distance from the pixel's brightness is multiplied by this. */
    private const val SATURATION = 1.15f

    /** Distance from mid grey is multiplied by this, after saturation. */
    private const val CONTRAST = 1.08f
    private const val MID_GREY = 128

    /** [Look.SHARPEN] makes a pixel pure white when red, green and blue are all at least this. */
    private const val PAPER_WHITE = 224

    /**
     * Applies [look] to the [width] x [height] image at the start of [pixels].
     *
     * @throws IllegalArgumentException if a side is not positive, or [pixels] is too small for the image.
     */
    fun apply(
        pixels: IntArray,
        width: Int,
        height: Int,
        look: Look,
    ) {
        require(width > 0 && height > 0) { "Invalid image size: $width x $height" }
        // Multiply as Long: an Int product can wrap round to a small number and pass the check.
        val area = width.toLong() * height
        require(area <= pixels.size) { "$width x $height needs $area pixels, but got ${pixels.size}" }
        when (look) {
            Look.DEFAULT -> Unit
            Look.RICHER -> richer(pixels, area.toInt())
            Look.SHARPEN -> sharpen(pixels, width, height)
        }
    }

    private fun red(c: Int) = c shr 16 and 255

    private fun green(c: Int) = c shr 8 and 255

    private fun blue(c: Int) = c and 255

    /** Brightness from 0 to 255. The weights add up to 256. */
    private fun luma(c: Int) = (red(c) * 77 + green(c) * 150 + blue(c) * 29) shr 8

    /** An opaque pixel, with each channel limited to 0 to 255. */
    private fun rgb(
        r: Int,
        g: Int,
        b: Int,
    ) = (255 shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun shift(
        c: Int,
        d: Int,
    ) = rgb(red(c) + d, green(c) + d, blue(c) + d)

    private fun isPaperWhite(c: Int) = minOf(red(c), green(c), blue(c)) >= PAPER_WHITE

    /**
     * Unsharp mask on brightness only, with a 3 x 3 blur that repeats the edge pixels.
     * Nearly white pixels become pure white, so that faint specks beside lines do not print as dots.
     */
    private fun sharpen(
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        // Brightness is copied before any pixel changes, so no result feeds into its neighbours.
        val light = IntArray(width * height) { luma(pixels[it]) }
        for (y in 0 until height) {
            val up = maxOf(0, y - 1) * width
            val row = y * width
            val down = minOf(height - 1, y + 1) * width
            for (x in 0 until width) {
                val c = pixels[row + x]
                if (isPaperWhite(c)) {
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
                    pixels[row + x] = shift(c, (d * SHARPEN_AMOUNT).roundToInt())
                }
            }
        }
    }

    /** Stronger saturation, then contrast. Rounding happens once, at the end. */
    private fun richer(
        pixels: IntArray,
        size: Int,
    ) {
        for (i in 0 until size) {
            val c = pixels[i]
            val y = luma(c)

            fun boost(v: Int) = ((y + (v - y) * SATURATION - MID_GREY) * CONTRAST + MID_GREY).roundToInt()
            pixels[i] = rgb(boost(red(c)), boost(green(c)), boost(blue(c)))
        }
    }
}

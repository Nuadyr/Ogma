package io.github.nuadyr.ogma
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.File

/** Close-up regions of a page, and the printed sheet that compares the adjustments. */
object Comparison {
    private const val TILE_WIDTH = Printer.SHEET_WIDTH
    private const val TILE_HEIGHT = 1240
    private const val LABEL_HEIGHT = 110

    private val choices =
        listOf(
            "1  Default" to Look.DEFAULT,
            "2  Richer colour" to Look.RICHER,
            "3  Sharpen" to Look.SHARPEN,
        )

    /**
     * The part of the printed sheet around [at], pixel for pixel, with [look] applied.
     * The filter also sees the real page around that part, so its edges match the full print.
     */
    fun region(
        file: File,
        index: Int,
        at: Pair<Float, Float>,
        width: Int,
        height: Int,
        look: Look,
    ): Bitmap {
        val left = (at.first * Printer.SHEET_WIDTH - width / 2).toInt().coerceIn(0, Printer.SHEET_WIDTH - width)
        val top = (at.second * Printer.SHEET_HEIGHT - height / 2).toInt().coerceIn(0, Printer.SHEET_HEIGHT - height)
        // The margin stops at the page edges, where the filter repeats the edge pixels as it does in print.
        val margin = Enhance.MARGIN
        val fromX = maxOf(0, left - margin)
        val fromY = maxOf(0, top - margin)
        val wide = minOf(Printer.SHEET_WIDTH, left + width + margin) - fromX
        val tall = minOf(Printer.SHEET_HEIGHT, top + height + margin) - fromY
        val context = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888)
        Printer.open(file).use {
            Printer.drawSheet(it, index, context, Printer.SHEET_WIDTH, Printer.SHEET_HEIGHT, fromX, fromY)
        }
        val pixels = IntArray(wide * tall)
        context.getPixels(pixels, 0, wide, 0, 0, wide, tall)
        context.recycle()
        Enhance.apply(pixels, wide, tall, look)
        val shown = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        shown.setPixels(pixels, (top - fromY) * wide + left - fromX, wide, 0, 0, width, height)
        return shown
    }

    /** Fills [sheet] with three labelled tiles, one under another. */
    fun draw(
        file: File,
        index: Int,
        at: Pair<Float, Float>,
        sheet: Bitmap,
    ) {
        sheet.eraseColor(Color.WHITE)
        val canvas = Canvas(sheet)
        val text =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 64f
            }
        choices.forEachIndexed { i, (label, look) ->
            val y = i * (TILE_HEIGHT + LABEL_HEIGHT)
            val tile = region(file, index, at, TILE_WIDTH, TILE_HEIGHT, look)
            canvas.drawText(label, 0f, y + 80f, text)
            canvas.drawBitmap(tile, 0f, (y + LABEL_HEIGHT).toFloat(), null)
            tile.recycle()
        }
    }
}

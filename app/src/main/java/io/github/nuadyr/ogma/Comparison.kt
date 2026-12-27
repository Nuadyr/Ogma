package io.github.nuadyr.ogma
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.File

/** Close-up regions of a page, and the printed sheet that compares the adjustments. */
object Comparison {
    private const val TILE_WIDTH = 1380
    private const val TILE_HEIGHT = 1240
    private const val LABEL_HEIGHT = 110
    private const val GAP = 100

    private val choices =
        listOf(
            "1  Default" to Look(),
            "2  Sharpen" to Look(sharpen = true),
            "3  Deblur" to Look(deblur = true),
            "4  Noise removal" to Look(denoise = true),
            "5  Lighter" to Look(lighter = true),
            "6  Richer colour" to Look(richer = true),
        )

    /** The part of the printed sheet around [at], pixel for pixel. */
    fun region(
        file: File,
        index: Int,
        at: Pair<Float, Float>,
        width: Int,
        height: Int,
    ): Bitmap {
        val left = (at.first * Printer.SHEET_WIDTH - width / 2).toInt().coerceIn(0, Printer.SHEET_WIDTH - width)
        val top = (at.second * Printer.SHEET_HEIGHT - height / 2).toInt().coerceIn(0, Printer.SHEET_HEIGHT - height)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Printer.open(file).use {
            Printer.drawSheet(it, index, bmp, Printer.SHEET_WIDTH, Printer.SHEET_HEIGHT, left, top)
        }
        return bmp
    }

    fun filter(
        bmp: Bitmap,
        look: Look,
    ) {
        if (look.isPlain) return
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        Enhance.apply(pixels, bmp.width, bmp.height, look)
        bmp.setPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    }

    /** Fills [sheet] with two columns of three labelled tiles. */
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
            val x = (i % 2) * (TILE_WIDTH + GAP)
            val y = (i / 2) * (TILE_HEIGHT + LABEL_HEIGHT)
            val tile = region(file, index, at, TILE_WIDTH, TILE_HEIGHT)
            filter(tile, look)
            canvas.drawText(label, x.toFloat(), y + 80f, text)
            canvas.drawBitmap(tile, x.toFloat(), (y + LABEL_HEIGHT).toFloat(), null)
            tile.recycle()
        }
    }
}

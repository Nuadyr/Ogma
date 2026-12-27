package io.github.nuadyr.ogma
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File

/** Renders a PDF for the printer and sends it. Used by the app screen and the print service. */
object Printer {
    const val DEFAULT_IP = "192.168.10.166"

    /** Printable area of an A4 sheet at 360 dpi. */
    const val SHEET_WIDTH = 2892
    const val SHEET_HEIGHT = 4125

    fun open(pdf: File) = PdfRenderer(ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY))

    private const val STRIP = 256

    /**
     * Draws one page on a white sheet, scaled to fit and centred.
     * A [target] smaller than the sheet receives the region that starts at [left], [top].
     */
    fun drawSheet(
        doc: PdfRenderer,
        index: Int,
        target: Bitmap,
        sheetWidth: Int = target.width,
        sheetHeight: Int = target.height,
        left: Int = 0,
        top: Int = 0,
    ) {
        target.eraseColor(Color.WHITE)
        doc.openPage(index).use { p ->
            val s = minOf(sheetWidth.toFloat() / p.width, sheetHeight.toFloat() / p.height)
            val m =
                Matrix().apply {
                    setScale(s, s)
                    postTranslate((sheetWidth - p.width * s) / 2 - left, (sheetHeight - p.height * s) / 2 - top)
                }
            p.render(target, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        }
    }

    /**
     * Blocks until the job is sent. The native library keeps global state, so one job runs at a time.
     * [draw] fills a sheet-sized bitmap with the page of the given number.
     */
    @Synchronized
    fun print(
        context: Context,
        ip: String,
        mono: Boolean,
        copies: Int,
        pages: Int,
        look: Look = Look.DEFAULT,
        draw: (Int, Bitmap) -> Unit,
    ) {
        val prn = File.createTempFile("job", ".prn", context.cacheDir)
        try {
            render(prn, mono, copies, pages, look, draw)
            Net.send(ip, prn, context.getSharedPreferences("cfg", Context.MODE_PRIVATE))
        } finally {
            prn.delete()
        }
    }

    fun printPdf(
        context: Context,
        pdf: File,
        ip: String,
        mono: Boolean,
        copies: Int,
        look: Look = Look.DEFAULT,
    ) = open(pdf).use { doc ->
        print(context, ip, mono, copies, doc.pageCount, look) { n, bmp -> drawSheet(doc, n, bmp) }
    }

    private fun check(code: Int) {
        if (code != 0) error("ESC/P-R error $code")
    }

    private fun render(
        prn: File,
        mono: Boolean,
        copies: Int,
        pages: Int,
        look: Look,
        draw: (Int, Bitmap) -> Unit,
    ) {
        val (err, w, h) = Escpr.start(prn.path, mono)
        check(err)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // Filters read neighbouring rows, so each strip is loaded with a margin that is not sent.
        val margin = if (look == Look.DEFAULT) 0 else Enhance.MARGIN
        val pixels = IntArray(w * (STRIP + 2 * margin))
        val row = ByteArray((w * 3 + 3) / 4 * 4)
        // All copies go in one job, so the printer cannot turn a later copy away as busy.
        for (sheet in 0 until pages * copies) {
            draw(sheet % pages, bmp)
            check(Escpr.page(sheet + 1))
            for (top in 0 until h step STRIP) {
                val rows = minOf(STRIP, h - top)
                val above = minOf(margin, top)
                val loaded = above + rows + minOf(margin, h - top - rows)
                bmp.getPixels(pixels, 0, w, 0, top - above, w, loaded)
                Enhance.apply(pixels, w, loaded, look)
                for (y in above until above + rows) {
                    for (x in 0 until w) {
                        val c = pixels[y * w + x]
                        val grey = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100
                        row[x * 3] = (if (mono) grey else Color.red(c)).toByte()
                        row[x * 3 + 1] = (if (mono) grey else Color.green(c)).toByte()
                        row[x * 3 + 2] = (if (mono) grey else Color.blue(c)).toByte()
                    }
                    check(Escpr.row(row, w))
                }
            }
            check(Escpr.endPage())
        }
        bmp.recycle()
        check(Escpr.end())
    }
}

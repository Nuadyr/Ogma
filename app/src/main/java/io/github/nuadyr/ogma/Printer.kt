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

    /** Draws one page on a white sheet, scaled to fit and centred. */
    fun drawSheet(
        doc: PdfRenderer,
        index: Int,
        sheet: Bitmap,
    ) {
        sheet.eraseColor(Color.WHITE)
        doc.openPage(index).use { p ->
            val s = minOf(sheet.width.toFloat() / p.width, sheet.height.toFloat() / p.height)
            val m =
                Matrix().apply {
                    setScale(s, s)
                    postTranslate((sheet.width - p.width * s) / 2, (sheet.height - p.height * s) / 2)
                }
            p.render(sheet, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        }
    }

    /** Blocks until the job is sent. The native library keeps global state, so one job runs at a time. */
    @Synchronized
    fun print(
        context: Context,
        pdf: File,
        ip: String,
        mono: Boolean,
        copies: Int,
    ) {
        val prn = File.createTempFile("job", ".prn", context.cacheDir)
        try {
            render(pdf, prn, mono, copies)
            Net.send(ip, prn, context.getSharedPreferences("cfg", Context.MODE_PRIVATE))
        } finally {
            prn.delete()
        }
    }

    private fun check(code: Int) {
        if (code != 0) error("ESC/P-R error $code")
    }

    private fun render(
        pdf: File,
        prn: File,
        mono: Boolean,
        copies: Int,
    ) {
        val (err, w, h) = Escpr.start(prn.path, mono)
        check(err)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w)
        val row = ByteArray((w * 3 + 3) / 4 * 4)
        open(pdf).use { doc ->
            // All copies go in one job, so the printer cannot turn a later copy away as busy.
            for (sheet in 0 until doc.pageCount * copies) {
                drawSheet(doc, sheet % doc.pageCount, bmp)
                check(Escpr.page(sheet + 1))
                for (y in 0 until h) {
                    bmp.getPixels(pixels, 0, w, 0, y, w, 1)
                    for (x in 0 until w) {
                        val c = pixels[x]
                        val grey = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100
                        row[x * 3] = (if (mono) grey else Color.red(c)).toByte()
                        row[x * 3 + 1] = (if (mono) grey else Color.green(c)).toByte()
                        row[x * 3 + 2] = (if (mono) grey else Color.blue(c)).toByte()
                    }
                    check(Escpr.row(row, w))
                }
                check(Escpr.endPage())
            }
        }
        bmp.recycle()
        check(Escpr.end())
    }
}

package io.github.nuadyr.ogma
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import java.io.File
import java.util.concurrent.Executors

class OgmaPrintService : PrintService() {
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreatePrinterDiscoverySession() =
        object : PrinterDiscoverySession() {
            override fun onStartPrinterDiscovery(priorityList: List<PrinterId>) {
                val id = generatePrinterId("xp2205")
                val caps =
                    PrinterCapabilitiesInfo
                        .Builder(id)
                        .addMediaSize(PrintAttributes.MediaSize.ISO_A4, true)
                        .addResolution(PrintAttributes.Resolution("n", "Normal", 360, 360), true)
                        .setColorModes(
                            PrintAttributes.COLOR_MODE_COLOR or PrintAttributes.COLOR_MODE_MONOCHROME,
                            PrintAttributes.COLOR_MODE_COLOR,
                        ).setMinMargins(PrintAttributes.Margins(118, 118, 118, 118))
                        .build()
                addPrinters(
                    listOf(
                        PrinterInfo
                            .Builder(id, "Epson XP-2205", PrinterInfo.STATUS_IDLE)
                            .setCapabilities(caps)
                            .build(),
                    ),
                )
            }

            override fun onStopPrinterDiscovery() {}

            override fun onValidatePrinters(printerIds: List<PrinterId>) {}

            override fun onStartPrinterStateTracking(printerId: PrinterId) {}

            override fun onStopPrinterStateTracking(printerId: PrinterId) {}

            override fun onDestroy() {}
        }

    override fun onRequestCancelPrintJob(printJob: PrintJob) {
        printJob.cancel()
    }

    override fun onPrintJobQueued(printJob: PrintJob) {
        val fd =
            printJob.document.data ?: run {
                printJob.fail("No document")
                return
            }
        val mono = printJob.info.attributes.colorMode == PrintAttributes.COLOR_MODE_MONOCHROME
        val copies = printJob.info.copies
        val ip = getSharedPreferences("cfg", MODE_PRIVATE).getString("ip", "192.168.10.50")!!
        printJob.start()
        worker.execute {
            val pdf = File(cacheDir, "job.pdf")
            val prn = File(cacheDir, "job.prn")
            val result =
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(fd).use { i -> pdf.outputStream().use { i.copyTo(it) } }
                    render(pdf, prn, mono)
                    repeat(copies) { Net.send(ip, prn) }
                }
            pdf.delete()
            prn.delete()
            mainExecutor.execute {
                if (!printJob.isCancelled) {
                    result
                        .fold({ printJob.complete() }, { printJob.fail(getString(R.string.ogma_print_failed)) })
                }
            }
        }
    }

    private fun check(code: Int) {
        if (code != 0) error("ESC/P-R error $code")
    }

    private fun render(
        pdf: File,
        prn: File,
        mono: Boolean,
    ) {
        val (err, w, h) = Escpr.start(prn.path, mono)
        check(err)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w)
        val row = ByteArray((w * 3 + 3) / 4 * 4)
        PdfRenderer(ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY)).use { doc ->
            for (n in 0 until doc.pageCount) {
                bmp.eraseColor(Color.WHITE)
                doc.openPage(n).use { p ->
                    val s = minOf(w.toFloat() / p.width, h.toFloat() / p.height)
                    val m =
                        Matrix().apply {
                            setScale(s, s)
                            postTranslate((w - p.width * s) / 2, (h - p.height * s) / 2)
                        }
                    p.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                }
                check(Escpr.page(n + 1))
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

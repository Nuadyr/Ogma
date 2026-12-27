package io.github.nuadyr.ogma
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
        val ip = getSharedPreferences("cfg", MODE_PRIVATE).getString("ip", Printer.DEFAULT_IP)!!
        printJob.start()
        worker.execute {
            val pdf = File.createTempFile("job", ".pdf", cacheDir)
            val result =
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(fd).use { i -> pdf.outputStream().use { i.copyTo(it) } }
                    Printer.printPdf(this, pdf, ip, mono, copies)
                }
            pdf.delete()
            mainExecutor.execute {
                if (!printJob.isCancelled) {
                    result.fold(
                        { printJob.complete() },
                        { printJob.fail("${getString(R.string.ogma_print_failed)} (${it.message})") },
                    )
                }
            }
        }
    }
}

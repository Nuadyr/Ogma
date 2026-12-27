package io.github.nuadyr.ogma
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.text.StaticLayout
import android.text.TextPaint
import android.webkit.MimeTypeMap
import java.io.File
import java.io.InputStream

class UnsupportedFileException : Exception()

class FileTooLargeException : Exception()

/** Turns a chosen file into a PDF, so that preview and print handle one format. */
object Documents {
    val PICKER_TYPES = arrayOf("application/pdf", "image/*", "text/*", "application/json", "application/xml")

    // A4 in PDF points.
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val IMAGE_MARGIN = 18f
    private const val TEXT_MARGIN = 36f
    private const val MAX_IMAGE_EDGE = 4000
    private const val MAX_TEXT_BYTES = 500_000

    // These are markup, which would print as source code.
    private val markup = setOf("image/svg+xml", "text/html", "text/rtf")
    private val textTypes = setOf("application/json", "application/xml")
    private val textExtensions = setOf("txt", "md", "log", "csv", "ini", "json", "xml")

    fun name(
        resolver: ContentResolver,
        uri: Uri,
    ): String =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()

    fun toPdf(
        resolver: ContentResolver,
        uri: Uri,
        name: String,
        out: File,
    ) {
        val type = type(resolver, uri, name)
        when {
            type in markup -> throw UnsupportedFileException()
            type == "application/pdf" -> input(resolver, uri).use { i -> out.outputStream().use { i.copyTo(it) } }
            type.startsWith("image/") -> imageToPdf(resolver, uri, out)
            type.startsWith("text/") || type in textTypes -> textToPdf(resolver, uri, out)
            else -> throw UnsupportedFileException()
        }
    }

    private fun type(
        resolver: ContentResolver,
        uri: Uri,
        name: String,
    ): String {
        val declared = resolver.getType(uri)
        if (declared != null && declared != "application/octet-stream") return declared
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension in textExtensions) return "text/plain"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension).orEmpty()
    }

    private fun input(
        resolver: ContentResolver,
        uri: Uri,
    ): InputStream = resolver.openInputStream(uri) ?: error("The file could not be read")

    private fun imageToPdf(
        resolver: ContentResolver,
        uri: Uri,
        out: File,
    ) {
        // ImageDecoder applies the photo's rotation tag for us.
        val image =
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val edge = maxOf(info.size.width, info.size.height)
                if (edge > MAX_IMAGE_EDGE) {
                    val s = MAX_IMAGE_EDGE.toFloat() / edge
                    decoder.setTargetSize(
                        (info.size.width * s).toInt().coerceAtLeast(1),
                        (info.size.height * s).toInt().coerceAtLeast(1),
                    )
                }
            }
        writePdf(out) { pdf -> drawImagePage(pdf, image) }
        image.recycle()
    }

    private fun drawImagePage(
        pdf: PdfDocument,
        image: Bitmap,
    ) = page(pdf, 1) { canvas ->
        // Turn wide pictures sideways so they fill the sheet.
        val turn = image.width > image.height
        val width = if (turn) image.height else image.width
        val height = if (turn) image.width else image.height
        val s = minOf((PAGE_WIDTH - 2 * IMAGE_MARGIN) / width, (PAGE_HEIGHT - 2 * IMAGE_MARGIN) / height)
        canvas.translate(PAGE_WIDTH / 2f, PAGE_HEIGHT / 2f)
        if (turn) canvas.rotate(90f)
        canvas.scale(s, s)
        canvas.drawBitmap(image, -image.width / 2f, -image.height / 2f, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun textToPdf(
        resolver: ContentResolver,
        uri: Uri,
        out: File,
    ) {
        val bytes = input(resolver, uri).use { it.readNBytes(MAX_TEXT_BYTES + 1) }
        if (bytes.size > MAX_TEXT_BYTES) throw FileTooLargeException()
        val text =
            bytes
                .decodeToString()
                .removePrefix("\uFEFF")
                .replace("\r\n", "\n")
                .replace("\t", "    ")
        val paint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 10f
                typeface = Typeface.MONOSPACE
                color = Color.BLACK
            }
        val width = (PAGE_WIDTH - 2 * TEXT_MARGIN).toInt()
        val height = (PAGE_HEIGHT - 2 * TEXT_MARGIN).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).build()
        writePdf(out) { pdf ->
            var first = 0
            var number = 1
            do {
                val top = layout.getLineTop(first)
                var next = first + 1
                while (next < layout.lineCount && layout.getLineBottom(next) - top <= height) next++
                val used = layout.getLineBottom(next - 1) - top
                page(pdf, number++) { canvas ->
                    canvas.translate(TEXT_MARGIN, TEXT_MARGIN)
                    canvas.clipRect(0, 0, width, used)
                    canvas.translate(0f, -top.toFloat())
                    layout.draw(canvas)
                }
                first = next
            } while (first < layout.lineCount)
        }
    }

    private fun writePdf(
        out: File,
        draw: (PdfDocument) -> Unit,
    ) {
        val pdf = PdfDocument()
        try {
            draw(pdf)
            out.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
    }

    private fun page(
        pdf: PdfDocument,
        number: Int,
        draw: (Canvas) -> Unit,
    ) {
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number).create())
        draw(page.canvas)
        pdf.finishPage(page)
    }
}

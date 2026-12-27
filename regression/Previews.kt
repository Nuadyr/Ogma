import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import io.github.nuadyr.ogma.Comparison
import io.github.nuadyr.ogma.Enhance
import io.github.nuadyr.ogma.Escpr
import io.github.nuadyr.ogma.Look
import io.github.nuadyr.ogma.Printer
import java.io.File
import kotlin.random.Random

/** Checks that the close-up and comparison tiles equal the same area of the full print. */
fun main() {
    val w = Printer.SHEET_WIDTH
    val h = Printer.SHEET_HEIGHT
    val rnd = Random(3)
    PdfRenderer.source = IntArray(w * h) { rnd.nextInt() or (255 shl 24) }
    Escpr.w = w
    Escpr.h = h
    val file = File.createTempFile("page", ".pdf").apply { deleteOnExit() }
    val spots = listOf(0f, 0.001f, 0.25f, 0.5f, 0.999f, 1f)
    var checked = 0
    var bad = 0

    fun compare(
        shown: Bitmap,
        ox: Int,
        oy: Int,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
    ) {
        for (y in 0 until height) {
            val sent = Escpr.rows[top + y]
            for (x in 0 until width) {
                val c = shown.data[(oy + y) * shown.width + ox + x]
                val i = (left + x) * 3
                val same =
                    sent[i] == (c shr 16).toByte() && sent[i + 1] == (c shr 8).toByte() && sent[i + 2] == c.toByte()
                checked++
                if (!same) bad++
            }
        }
    }
    val sheet = Bitmap(w, h)
    for (look in Look.entries) {
        Escpr.rows.clear()
        Printer.printPdf(Context(), file, "x", false, 1, look)
        for ((cw, ch) in listOf(964 to 1375, 2892 to 1240)) {
            for (at in spots.flatMap { a -> spots.map { a to it } }) {
                val left = (at.first * w - cw / 2).toInt().coerceIn(0, w - cw)
                val top = (at.second * h - ch / 2).toInt().coerceIn(0, h - ch)
                compare(Comparison.region(file, 0, at, cw, ch, look), 0, 0, left, top, cw, ch)
            }
        }
        // Tile order on the comparison sheet matches the order of Look.
        Comparison.draw(file, 0, 0.5f to 0.5f, sheet)
        compare(sheet, 0, look.ordinal * 1350 + 110, 0, (0.5f * h - 620).toInt(), w, 1240)
    }
    println("preview pixels checked: $checked, pixels that differ: $bad")
    check(bad == 0)
}

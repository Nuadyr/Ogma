import android.content.Context
import io.github.nuadyr.ogma.Enhance
import io.github.nuadyr.ogma.Escpr
import io.github.nuadyr.ogma.Look
import io.github.nuadyr.ogma.Printer
import kotlin.random.Random

fun main() {
    val rnd = Random(2)
    val sizes = listOf(1, 2, 255, 256, 257, 258, 511, 512, 513, 1000).map { 64 to it } + (2892 to 4125)
    var bad = 0
    var checked = 0
    for ((w, h) in sizes) {
        Escpr.w = w
        Escpr.h = h
        val page = IntArray(w * h) { rnd.nextInt() or (255 shl 24) }
        for (y in listOf(0, 254, 255, 256, 257, 511, 512, h - 1)) {
            if (y in 0 until h) page.fill(0xFF000000.toInt(), y * w, (y + 1) * w)
        }
        for (look in Look.entries) {
            Escpr.rows.clear()
            Printer.print(Context(), "x", false, 1, 1, look) { _, bmp -> page.copyInto(bmp.data) }
            check(Escpr.rows.size == h) { "sent ${Escpr.rows.size} rows for height $h" }
            // Reference: repeat the first and last rows, filter in one pass, keep only the real rows.
            val padded = IntArray(w * (h + 2))
            page.copyInto(padded, 0, 0, w)
            page.copyInto(padded, w)
            page.copyInto(padded, w * (h + 1), w * (h - 1), w * h)
            Enhance.apply(padded, w, h + 2, look)
            for (y in 0 until h) {
                val want =
                    ByteArray(w * 3) {
                        (padded[(y + 1) * w + it / 3] shr (16 - 8 * (it % 3))).toByte()
                    }
                checked++
                if (!want.contentEquals(Escpr.rows[y])) bad++
            }
        }
    }
    println("rows checked: $checked, rows that differ: $bad")
    check(bad == 0)
}

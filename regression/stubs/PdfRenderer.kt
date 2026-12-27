package android.graphics.pdf

/** Stands in for Android's renderer: one page, the size of the sheet, copied at the requested offset. */
class PdfRenderer(
    fd: android.os.ParcelFileDescriptor,
) : java.io.Closeable {
    val pageCount = 1

    class Page : java.io.Closeable {
        val width = 2892
        val height = 4125

        fun render(
            to: android.graphics.Bitmap,
            clip: Any?,
            m: android.graphics.Matrix,
            mode: Int,
        ) {
            val left = -m.dx.toInt()
            val top = -m.dy.toInt()
            for (y in 0 until to.height) {
                val from = (top + y) * width + left
                source.copyInto(to.data, y * to.width, from, from + to.width)
            }
        }

        override fun close() {}

        companion object {
            const val RENDER_MODE_FOR_PRINT = 2
        }
    }

    fun openPage(i: Int) = Page()

    override fun close() {}

    companion object {
        var source = IntArray(0)
    }
}

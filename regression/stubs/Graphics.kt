package android.graphics

class Bitmap(
    val width: Int,
    val height: Int,
) {
    enum class Config { ARGB_8888 }

    val data = IntArray(width * height)

    fun eraseColor(c: Int) = data.fill(c)

    fun recycle() {}

    fun getPixels(
        out: IntArray,
        offset: Int,
        stride: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
    ) {
        require(x >= 0 && y >= 0 && x + w <= width && y + h <= height)
        for (j in 0 until h) data.copyInto(out, offset + j * stride, (y + j) * width + x, (y + j) * width + x + w)
    }

    fun setPixels(
        source: IntArray,
        offset: Int,
        stride: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
    ) {
        require(x >= 0 && y >= 0 && x + w <= width && y + h <= height)
        for (j in 0 until h) source.copyInto(data, (y + j) * width + x, offset + j * stride, offset + j * stride + w)
    }

    companion object {
        fun createBitmap(
            w: Int,
            h: Int,
            c: Config,
        ) = Bitmap(w, h)
    }
}

object Color {
    const val WHITE = -1
    const val BLACK = -16777216

    fun red(c: Int) = c shr 16 and 255

    fun green(c: Int) = c shr 8 and 255

    fun blue(c: Int) = c and 255
}

class Matrix {
    var dx = 0f
    var dy = 0f

    fun setScale(
        x: Float,
        y: Float,
    ) {}

    fun postTranslate(
        x: Float,
        y: Float,
    ) {
        dx = x
        dy = y
    }
}

class Paint(
    flags: Int,
) {
    var color = 0
    var textSize = 0f

    companion object {
        const val ANTI_ALIAS_FLAG = 1
    }
}

class Canvas(
    private val to: Bitmap,
) {
    fun drawText(
        text: String,
        x: Float,
        y: Float,
        paint: Paint,
    ) {}

    fun drawBitmap(
        from: Bitmap,
        x: Float,
        y: Float,
        paint: Paint?,
    ) = to.setPixels(from.data, 0, from.width, x.toInt(), y.toInt(), from.width, from.height)
}

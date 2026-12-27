package io.github.nuadyr.ogma

object Escpr {
    var w = 0
    var h = 0
    val rows = ArrayList<ByteArray>()

    fun start(
        path: String,
        mono: Boolean,
    ) = intArrayOf(0, w, h)

    fun page(n: Int) = 0

    fun row(
        rgb: ByteArray,
        width: Int,
    ): Int {
        rows.add(rgb.copyOf(width * 3))
        return 0
    }

    fun endPage() = 0

    fun end() = 0
}

object Net {
    fun send(
        ip: String,
        data: java.io.File,
        prefs: android.content.SharedPreferences,
    ) {}
}

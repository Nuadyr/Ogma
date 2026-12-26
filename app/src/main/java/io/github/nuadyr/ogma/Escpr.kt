package io.github.nuadyr.ogma

object Escpr {
    init {
        System.loadLibrary("ogmaescpr")
    }

    external fun start(
        path: String,
        mono: Boolean,
    ): IntArray

    external fun page(n: Int): Int

    external fun row(
        rgb: ByteArray,
        width: Int,
    ): Int

    external fun endPage(): Int

    external fun end(): Int
}

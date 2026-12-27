package android.os

class ParcelFileDescriptor {
    companion object {
        const val MODE_READ_ONLY = 0

        fun open(
            f: java.io.File,
            mode: Int,
        ) = ParcelFileDescriptor()
    }
}

package android.content

class Context {
    val cacheDir = java.io.File("/tmp")

    fun getSharedPreferences(
        name: String,
        mode: Int,
    ) = object : SharedPreferences {}

    companion object {
        const val MODE_PRIVATE = 0
    }
}

interface SharedPreferences

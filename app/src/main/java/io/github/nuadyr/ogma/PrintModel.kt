package io.github.nuadyr.ogma
import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class Doc(
    val file: File,
    val name: String,
    val pages: Int,
)

class Status(
    val text: Int,
    val detail: String? = null,
    val isError: Boolean = false,
)

/** Holds the chosen file and the print job, so that both survive screen rotation. */
class PrintModel(
    app: Application,
) : AndroidViewModel(app) {
    var doc by mutableStateOf<Doc?>(null)
        private set
    var page by mutableIntStateOf(0)
        private set
    var preview by mutableStateOf<Bitmap?>(null)
        private set
    var status by mutableStateOf<Status?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var mono by mutableStateOf(false)
    var copies by mutableIntStateOf(1)

    private var previewJob: Job? = null
    private val dir = File(app.cacheDir, "docs")

    init {
        dir.mkdirs()
        val yesterday = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        dir.listFiles()?.filter { it.lastModified() < yesterday }?.forEach { it.delete() }
    }

    fun open(uri: Uri) {
        if (busy) return
        busy = true
        status = Status(R.string.ogma_opening)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { load(uri) } }
                .onSuccess { (loaded, sheet) ->
                    previewJob?.cancel()
                    doc?.file?.delete()
                    doc = loaded
                    page = 0
                    preview = sheet
                    copies = 1
                    status = null
                }.onFailure {
                    val text =
                        when (it) {
                            is UnsupportedFileException -> R.string.ogma_unsupported
                            is FileTooLargeException -> R.string.ogma_too_large
                            else -> R.string.ogma_open_failed
                        }
                    status = Status(text, isError = true)
                }
            busy = false
        }
    }

    fun show(index: Int) {
        val current = doc ?: return
        if (index !in 0 until current.pages) return
        page = index
        previewJob?.cancel()
        previewJob =
            viewModelScope.launch {
                preview = withContext(Dispatchers.IO) { runCatching { sheet(current.file, index) }.getOrNull() }
            }
    }

    fun send(ip: String) {
        val current = doc ?: return
        if (busy) return
        busy = true
        status = Status(R.string.ogma_sending)
        val grey = mono
        val count = copies
        val cache = getApplication<Application>().cacheDir
        viewModelScope.launch {
            val result =
                withContext(Dispatchers.IO) { runCatching { Printer.print(current.file, cache, ip, grey, count) } }
            status =
                result.fold(
                    { Status(R.string.ogma_sent) },
                    { Status(R.string.ogma_print_failed, it.message, isError = true) },
                )
            busy = false
        }
    }

    private fun load(uri: Uri): Pair<Doc, Bitmap> {
        val resolver = getApplication<Application>().contentResolver
        val name = Documents.name(resolver, uri)
        val file = File.createTempFile("doc", ".pdf", dir)
        return runCatching {
            Documents.toPdf(resolver, uri, name, file)
            val pages = Printer.open(file).use { it.pageCount }
            Doc(file, name, pages) to sheet(file, 0)
        }.onFailure { file.delete() }.getOrThrow()
    }

    private fun sheet(
        file: File,
        index: Int,
    ): Bitmap {
        val width = 1000
        val height = width * Printer.SHEET_HEIGHT / Printer.SHEET_WIDTH
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Printer.open(file).use { Printer.drawSheet(it, index, bmp) }
        return bmp
    }
}

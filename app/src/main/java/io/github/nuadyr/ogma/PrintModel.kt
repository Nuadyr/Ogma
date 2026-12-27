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
    var look by mutableStateOf(Look.DEFAULT)
        private set

    /** Centre of the close-up, as fractions of the sheet. Null shows the whole page. */
    var focus by mutableStateOf<Pair<Float, Float>?>(null)
        private set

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
                    look = Look.DEFAULT
                    focus = null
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
        refresh()
    }

    /** The filters only show at print size, so turning one on opens the close-up. */
    fun choose(chosen: Look) {
        look = chosen
        if (chosen != Look.DEFAULT && focus == null) focus = 0.5f to 0.5f
        refresh()
    }

    fun zoom(at: Pair<Float, Float>?) {
        focus = at
        refresh()
    }

    fun send(ip: String) {
        val current = doc ?: return
        val grey = mono
        val count = copies
        val chosen = look
        job { app -> Printer.printPdf(app, current.file, ip, grey, count, chosen) }
    }

    /** One sheet showing the close-up area with each adjustment, to choose between them on paper. */
    fun compare(ip: String) {
        val current = doc ?: return
        val grey = mono
        val index = page
        val at = focus ?: (0.5f to 0.5f)
        job { app ->
            Printer.print(app, ip, grey, 1, 1) { _, sheet -> Comparison.draw(current.file, index, at, sheet) }
        }
    }

    private fun job(work: (Application) -> Unit) {
        if (busy) return
        busy = true
        status = Status(R.string.ogma_sending)
        val app = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { work(app) } }
            status =
                result.fold(
                    { Status(R.string.ogma_sent) },
                    { Status(R.string.ogma_print_failed, it.message, isError = true) },
                )
            busy = false
        }
    }

    private fun refresh() {
        val current = doc ?: return
        val index = page
        val at = focus
        val chosen = look
        previewJob?.cancel()
        previewJob =
            viewModelScope.launch {
                preview =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            if (at == null) sheet(current.file, index) else closeUp(current.file, index, at, chosen)
                        }.getOrNull()
                    }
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

    /** Part of the page at the size it prints, with the chosen adjustments. */
    private fun closeUp(
        file: File,
        index: Int,
        at: Pair<Float, Float>,
        chosen: Look,
    ): Bitmap {
        val bmp = Comparison.region(file, index, at, CLOSE_WIDTH, CLOSE_HEIGHT)
        Comparison.filter(bmp, chosen)
        return bmp
    }

    private companion object {
        // The same shape as the sheet.
        const val CLOSE_WIDTH = 964
        const val CLOSE_HEIGHT = 1375
    }
}

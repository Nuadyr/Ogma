package io.github.nuadyr.ogma
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private const val MAX_COPIES = 20

/** The chosen file as it will come out of the printer, with its print options. */
@Composable
fun Preview(
    model: PrintModel,
    onCompare: () -> Unit,
) {
    val doc = model.doc ?: return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(doc.name, style = MaterialTheme.typography.titleMedium)
        val sheet = Modifier.fillMaxWidth().aspectRatio(Printer.SHEET_WIDTH.toFloat() / Printer.SHEET_HEIGHT)
        val bmp = model.preview
        // Tap the page to look closely at that spot, and tap again to go back.
        val tap =
            Modifier.pointerInput(Unit) {
                detectTapGestures {
                    val spot = it.x / size.width to it.y / size.height
                    model.zoom(if (model.focus == null) spot else null)
                }
            }
        Box(sheet.border(1.dp, MaterialTheme.colorScheme.outlineVariant).then(tap)) {
            if (bmp != null) {
                Image(
                    bmp.asImageBitmap(),
                    stringResource(R.string.ogma_preview, model.page + 1),
                    Modifier.fillMaxWidth(),
                    colorFilter =
                        if (model.mono) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
                )
            }
        }
        Text(stringResource(R.string.ogma_tap), style = MaterialTheme.typography.bodySmall)
        FilterChip(
            model.focus != null,
            { model.zoom(if (model.focus == null) 0.5f to 0.5f else null) },
            { Text(stringResource(R.string.ogma_close_up)) },
        )
        if (doc.pages > 1) {
            Stepper(
                label = stringResource(R.string.ogma_page, model.page + 1, doc.pages),
                less = stringResource(R.string.ogma_previous),
                more = stringResource(R.string.ogma_next),
                canLess = model.page > 0,
                canMore = model.page < doc.pages - 1,
                onLess = { model.show(model.page - 1) },
                onMore = { model.show(model.page + 1) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!model.mono, { model.mono = false }, { Text(stringResource(R.string.ogma_colour)) })
            FilterChip(model.mono, { model.mono = true }, { Text(stringResource(R.string.ogma_mono)) })
        }
        Stepper(
            label = stringResource(R.string.ogma_copies, model.copies),
            less = "−",
            more = "+",
            canLess = model.copies > 1,
            canMore = model.copies < MAX_COPIES,
            onLess = { model.copies-- },
            onMore = { model.copies++ },
            lessDescription = stringResource(R.string.ogma_fewer),
            moreDescription = stringResource(R.string.ogma_more),
        )
        Column(Modifier.selectableGroup()) {
            Choice(R.string.ogma_default, model.look == Look.DEFAULT) { model.choose(Look.DEFAULT) }
            Choice(R.string.ogma_richer, model.look == Look.RICHER) { model.choose(Look.RICHER) }
            Choice(R.string.ogma_sharpen, model.look == Look.SHARPEN) { model.choose(Look.SHARPEN) }
        }
        Text(stringResource(R.string.ogma_compare_help))
        FocusRing {
            OutlinedButton(onCompare, Modifier.fillMaxWidth(), enabled = !model.busy) {
                Text(stringResource(R.string.ogma_compare))
            }
        }
    }
}

@Composable
private fun Choice(
    label: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FocusRing {
        Row(
            Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(label))
            RadioButton(selected, onClick = null)
        }
    }
}

@Composable
private fun Stepper(
    label: String,
    less: String,
    more: String,
    canLess: Boolean,
    canMore: Boolean,
    onLess: () -> Unit,
    onMore: () -> Unit,
    lessDescription: String = less,
    moreDescription: String = more,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FocusRing {
            OutlinedButton(onLess, Modifier.semantics { contentDescription = lessDescription }, enabled = canLess) {
                Text(less)
            }
        }
        Text(label)
        FocusRing {
            OutlinedButton(onMore, Modifier.semantics { contentDescription = moreDescription }, enabled = canMore) {
                Text(more)
            }
        }
    }
}

/** Stays at the bottom of the screen, so that Print and the job status are always in view. */
@Composable
fun PrintBar(
    model: PrintModel,
    onPrint: () -> Unit,
) {
    val status = model.status
    if (model.doc == null && status == null) return
    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (status != null) {
                val detail = status.detail?.let { "\n($it)" }.orEmpty()
                Text(
                    stringResource(status.text) + detail,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color =
                        if (status.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (model.doc != null) {
                FocusRing {
                    Button(onPrint, Modifier.fillMaxWidth(), enabled = !model.busy) {
                        Text(stringResource(R.string.ogma_print))
                    }
                }
            }
        }
    }
}

@Composable
fun FocusRing(content: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent
    Box(Modifier.onFocusChanged { focused = it.hasFocus }.border(2.dp, ring, CircleShape).padding(4.dp)) {
        content()
    }
}

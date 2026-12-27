package io.github.nuadyr.ogma
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: PrintModel by viewModels()

    override fun onCreate(state: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(state)
        setContent { OgmaTheme { Screen() } }
        if (Build.VERSION.SDK_INT >= 37) {
            requestPermissions(arrayOf("android.permission.ACCESS_LOCAL_NETWORK"), 1)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Screen() {
        val prefs = remember { getSharedPreferences("cfg", MODE_PRIVATE) }
        var ip by rememberSaveable { mutableStateOf(prefs.getString("ip", Printer.DEFAULT_IP)!!) }
        var bad by rememberSaveable { mutableStateOf(false) }
        val snack = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val saved = stringResource(R.string.ogma_saved)
        val invalid = stringResource(R.string.ogma_ip_error)
        val extras = LocalOgmaColors.current

        val picker =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::open) }

        fun store(): Boolean {
            val parts = ip.trim().split(".")
            bad = parts.size != 4 || parts.any { it.toIntOrNull() !in 0..255 }
            if (!bad) prefs.edit().putString("ip", ip.trim()).apply()
            return !bad
        }

        fun save() {
            if (!store()) return
            // Saving also forgets the printer's certificate, so that a changed one can be trusted again.
            prefs.edit().remove(Net.pinKey(ip.trim())).apply()
            scope.launch { snack.showSnackbar(saved) }
        }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    colors =
                        TopAppBarDefaults
                            .topAppBarColors(containerColor = extras.brand, titleContentColor = extras.onBrand),
                )
            },
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                PrintBar(model) {
                    if (store()) {
                        model.send(ip.trim())
                    } else {
                        scope.launch { snack.showSnackbar(invalid) }
                    }
                }
            },
        ) { pad ->
            Column(
                Modifier
                    .padding(pad)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(R.string.ogma_print_heading),
                    Modifier.semantics { heading() },
                    color = extras.heading,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(stringResource(R.string.ogma_types))
                FocusRing {
                    Button({ picker.launch(Documents.PICKER_TYPES) }, Modifier.fillMaxWidth(), enabled = !model.busy) {
                        val label = if (model.doc == null) R.string.ogma_choose else R.string.ogma_choose_other
                        Text(stringResource(label))
                    }
                }
                Preview(model)
                HorizontalDivider()
                Text(
                    stringResource(R.string.ogma_heading),
                    Modifier.semantics { heading() },
                    color = extras.heading,
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedTextField(
                    ip,
                    {
                        ip = it
                        bad = false
                    },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ogma_ip_label)) },
                    supportingText = { Text(if (bad) "! $invalid" else stringResource(R.string.ogma_ip_help)) },
                    isError = bad,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
                FocusRing {
                    OutlinedButton(::save, Modifier.fillMaxWidth()) { Text(stringResource(R.string.ogma_save)) }
                }
                Text(stringResource(R.string.ogma_other_apps))
                FocusRing {
                    OutlinedButton({ startActivity(Intent(Settings.ACTION_PRINT_SETTINGS)) }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.ogma_open_settings))
                    }
                }
            }
        }
    }
}

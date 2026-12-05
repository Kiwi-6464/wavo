package app.geluidsbibliotheek.ui.importing

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.ui.Notice
import app.geluidsbibliotheek.ui.RecordViewModel
import app.geluidsbibliotheek.ui.MAX_RECORDING_MS
import app.geluidsbibliotheek.ui.formatDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val viewModel: RecordViewModel = viewModel(
        factory = viewModelFactory { initializer { RecordViewModel(container.recorder, container.sounds) } },
    )
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The microphone is asked for only here, on the first press of record, after the explanation on screen.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.start()
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                title = { Text(stringResource(R.string.record_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.record_explain_mic), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.record_limit, MAX_RECORDING_MS / 1000),
                style = MaterialTheme.typography.bodySmall,
            )

            when {
                ui.saved -> {
                    Text(stringResource(R.string.record_saved), style = MaterialTheme.typography.titleMedium)
                    Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(stringResource(R.string.import_back_to_library))
                    }
                }
                ui.saving -> {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.record_saving))
                }
                ui.recording -> {
                    Text(
                        stringResource(R.string.record_elapsed, formatDuration(ui.elapsedMs)),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    OutlinedButton(
                        onClick = { viewModel.stopAndSave() },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(stringResource(R.string.record_stop)) }
                }
                else -> {
                    if (ui.failed) {
                        app.geluidsbibliotheek.ui.Notice(stringResource(R.string.record_failed))
                    }
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) viewModel.start() else permission.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(stringResource(R.string.record_start)) }
                }
            }
        }
    }
}

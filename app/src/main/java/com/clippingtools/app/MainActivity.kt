package com.clippingtools.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import com.clippingtools.app.ui.MainScreen
import com.clippingtools.app.ui.theme.ClippingToolsTheme

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ClippingToolsTheme {
                App()
            }
        }
    }

    @Composable
    private fun App() {
        val viewModel: MainViewModel = viewModel()
        val uiState by viewModel.uiState.collectAsState()
        val exportState by viewModel.exportState.collectAsState()
        val captionStyle by viewModel.captionStyle.collectAsState()

        val picker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            if (uri != null) {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                viewModel.onVideoPicked(uri, queryDisplayName(uri))
            }
        }

        MainScreen(
            uiState = uiState,
            exportState = exportState,
            captionStyle = captionStyle,
            onPickVideo = { picker.launch(arrayOf("video/*")) },
            onSelectStyle = viewModel::selectStyle,
            onExport = viewModel::exportClip,
            onCancelExport = viewModel::cancelExport,
            onDismissExportResult = viewModel::dismissExportResult,
            onReset = viewModel::reset,
        )
    }

    private fun queryDisplayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) return c.getString(0)
        }
        return "video"
    }
}

package com.clippingtools.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.clippingtools.app.analysis.AnalysisPipeline
import com.clippingtools.app.captions.CaptionStyle
import com.clippingtools.app.domain.AnalysisResult
import com.clippingtools.app.domain.HighlightClip
import com.clippingtools.app.export.ShortsExporter
import com.clippingtools.app.transcription.VoskModelProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface UiState {
    data object Idle : UiState

    data class Working(val stage: String, val progress: Float?) : UiState

    data class Ready(
        val videoUri: Uri,
        val videoName: String,
        val result: AnalysisResult,
    ) : UiState

    data class Error(val message: String) : UiState
}

sealed interface ExportState {
    data object None : ExportState
    data class Running(val clip: HighlightClip, val progress: Float) : ExportState
    data class Done(val clip: HighlightClip, val fileName: String) : ExportState
    data class Failed(val message: String) : ExportState
}

@UnstableApi
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<UiState>(UiState.Idle)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _exportState = MutableStateFlow<ExportState>(ExportState.None)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    private val _captionStyle = MutableStateFlow(CaptionStyle.BOLD_POP)
    val captionStyle: StateFlow<CaptionStyle> = _captionStyle.asStateFlow()

    private var exportJob: Job? = null

    fun selectStyle(style: CaptionStyle) {
        _captionStyle.value = style
    }

    fun onVideoPicked(uri: Uri, name: String) {
        _exportState.value = ExportState.None
        _uiState.value = UiState.Working("Preparing…", null)
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val context = getApplication<Application>()
                val modelDir = VoskModelProvider.ensure(context) { p ->
                    _uiState.value = UiState.Working("Downloading speech model (one time)", p)
                }
                val result = AnalysisPipeline(context).analyze(uri, modelDir) { stage ->
                    _uiState.value = when (stage) {
                        is AnalysisPipeline.Stage.Transcribing ->
                            UiState.Working("Transcribing & scanning for viral moments", stage.progress)
                        AnalysisPipeline.Stage.Detecting ->
                            UiState.Working("Ranking the best moments", null)
                    }
                }
                _uiState.value = UiState.Ready(uri, name, result)
            } catch (e: Exception) {
                _uiState.value = UiState.Error(e.message ?: "Analysis failed")
            }
        }
    }

    fun exportClip(clip: HighlightClip) {
        val ready = _uiState.value as? UiState.Ready ?: return
        exportJob?.cancel()
        _exportState.value = ExportState.Running(clip, 0f)
        exportJob = viewModelScope.launch {
            try {
                val result = ShortsExporter(getApplication()).export(
                    sourceUri = ready.videoUri,
                    clip = clip,
                    allCaptions = ready.result.captions,
                    style = _captionStyle.value,
                ) { p -> _exportState.value = ExportState.Running(clip, p) }
                _exportState.value = ExportState.Done(clip, result.displayName)
            } catch (e: Exception) {
                _exportState.value = ExportState.Failed(e.message ?: "Export failed")
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        _exportState.value = ExportState.None
    }

    fun dismissExportResult() {
        _exportState.value = ExportState.None
    }

    fun reset() {
        exportJob?.cancel()
        _exportState.value = ExportState.None
        _uiState.value = UiState.Idle
    }
}

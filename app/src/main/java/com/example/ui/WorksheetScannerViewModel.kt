package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AiRepository
import com.example.data.FirebaseWorksheetCleanerRepository
import com.example.data.ScannedPage
import com.example.util.ImageUtils
import com.example.util.PdfAndPrintManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private const val TAG = "WorksheetScannerVM"

data class ScannerUiState(
    val pages: List<ScannedPage> = emptyList(),
    val isProcessing: Boolean = false,
    val processedCount: Int = 0,
    val totalToProcess: Int = 0,
    val statusMessage: String? = null,
    val isStatusSuccess: Boolean = false,
    val isGeneratingPdf: Boolean = false,
    val readyPdfFile: File? = null,
    val previewPageId: String? = null,
) {
    val previewPage: ScannedPage?
        get() = previewPageId?.let { id -> pages.firstOrNull { it.id == id } }

    val progressFraction: Float
        get() = if (totalToProcess <= 0) 0f else (processedCount.toFloat() / totalToProcess.toFloat()).coerceIn(0f, 1f)
}

class WorksheetScannerViewModel(
    private val aiRepository: AiRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    fun processImageUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty() || _uiState.value.isProcessing) return
        val appContext = context.applicationContext

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    processedCount = 0,
                    totalToProcess = uris.size,
                    statusMessage = null,
                    isStatusSuccess = false,
                )
            }

            var successCount = 0
            val errors = mutableListOf<String>()

            try {
                uris.forEachIndexed { index, uri ->
                    try {
                        val decoded = ImageUtils.decodeNormalizedBitmap(appContext, uri)
                        val cleanedBitmap = try {
                            aiRepository.cleanWorksheetImage(decoded)
                        } finally {
                            if (!decoded.isRecycled) {
                                decoded.recycle()
                            }
                        }

                        val newPage = ScannedPage(
                            id = UUID.randomUUID().toString(),
                            bitmap = cleanedBitmap,
                            width = cleanedBitmap.width,
                            height = cleanedBitmap.height,
                        )
                        _uiState.update { current ->
                            current.copy(
                                pages = current.pages + newPage,
                                processedCount = index + 1,
                            )
                        }
                        successCount++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed cleaning image ${index + 1}", e)
                        errors += "الصورة ${index + 1}: ${e.localizedMessage ?: "تعذرت المعالجة"}"
                        _uiState.update { current ->
                            current.copy(processedCount = index + 1)
                        }
                    }
                }
            } finally {
                val (msg, isSuccess) = when {
                    successCount > 0 && errors.isNotEmpty() -> {
                        "تم تنظيف $successCount صفحة، وتعذّر تنظيف ${errors.size}. ${errors.joinToString(" | ")}" to false
                    }
                    successCount > 0 -> {
                        "تم تنظيف $successCount صفحة بنجاح" to true
                    }
                    errors.isNotEmpty() -> {
                        "لم تنجح معالجة الصور: ${errors.joinToString(" | ")}" to false
                    }
                    else -> null to false
                }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = msg,
                        isStatusSuccess = isSuccess,
                    )
                }
            }
        }
    }

    fun deletePage(pageId: String) {
        _uiState.update { state ->
            val updated = state.pages.filterNot { it.id == pageId }
            val nextPreview = if (state.previewPageId == pageId) null else state.previewPageId
            state.copy(pages = updated, previewPageId = nextPreview)
        }
    }

    fun movePage(pageId: String, offset: Int) {
        _uiState.update { state ->
            val currentList = state.pages.toMutableList()
            val index = currentList.indexOfFirst { it.id == pageId }
            val targetIndex = index + offset
            if (index == -1 || targetIndex !in currentList.indices) return@update state
            val item = currentList.removeAt(index)
            currentList.add(targetIndex, item)
            state.copy(pages = currentList)
        }
    }

    fun clearAllPages() {
        _uiState.update { state ->
            state.copy(
                pages = emptyList(),
                previewPageId = null,
                statusMessage = "تم مسح جميع الصفحات.",
                isStatusSuccess = false,
            )
        }
    }

    fun openPreview(pageId: String) {
        _uiState.update { it.copy(previewPageId = pageId) }
    }

    fun closePreview() {
        _uiState.update { it.copy(previewPageId = null) }
    }

    fun createPdf(context: Context) {
        val currentPages = _uiState.value.pages
        if (currentPages.isEmpty() || _uiState.value.isGeneratingPdf) return
        val appContext = context.applicationContext

        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingPdf = true, statusMessage = null) }
            try {
                val pdfFile = PdfAndPrintManager.generateA4Pdf(appContext, currentPages)
                _uiState.update {
                    it.copy(
                        isGeneratingPdf = false,
                        readyPdfFile = pdfFile,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed generating PDF", e)
                _uiState.update {
                    it.copy(
                        isGeneratingPdf = false,
                        statusMessage = "تعذّر إنشاء PDF: ${e.localizedMessage ?: "خطأ غير متوقع"}",
                        isStatusSuccess = false,
                    )
                }
            }
        }
    }

    fun saveReadyPdfToUri(context: Context, destinationUri: Uri) {
        val pdfFile = _uiState.value.readyPdfFile ?: return
        val appContext = context.applicationContext
        viewModelScope.launch {
            try {
                PdfAndPrintManager.copyFileToUri(
                    contentResolver = appContext.contentResolver,
                    sourceFile = pdfFile,
                    destinationUri = destinationUri,
                )
                _uiState.update {
                    it.copy(
                        readyPdfFile = null,
                        statusMessage = "تم حفظ ملف PDF بنجاح.",
                        isStatusSuccess = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving PDF", e)
                _uiState.update {
                    it.copy(
                        readyPdfFile = null,
                        statusMessage = "تعذّر حفظ ملف PDF: ${e.localizedMessage ?: "خطأ غير متوقع"}",
                        isStatusSuccess = false,
                    )
                }
            }
        }
    }

    fun dismissPdfSheet() {
        _uiState.update { it.copy(readyPdfFile = null) }
    }

    fun showStatusMessage(message: String, isSuccess: Boolean = false) {
        _uiState.update {
            it.copy(statusMessage = message, isStatusSuccess = isSuccess)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                WorksheetScannerViewModel(
                    aiRepository = FirebaseWorksheetCleanerRepository(),
                )
            }
        }
    }
}

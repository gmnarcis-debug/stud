package red.line.studentsuite.feature.pdf.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.feature.pdf.domain.NormalizedCornerPoint
import red.line.studentsuite.feature.pdf.domain.PdfCompressOutcome
import red.line.studentsuite.feature.pdf.domain.PdfCompressionPreset
import red.line.studentsuite.feature.pdf.domain.PdfLibraryItem
import red.line.studentsuite.feature.pdf.domain.PdfOperationKind
import red.line.studentsuite.feature.pdf.domain.PdfRepository
import red.line.studentsuite.feature.pdf.domain.PdfSubTool
import red.line.studentsuite.feature.pdf.domain.PdfToolkitCapabilities
import red.line.studentsuite.feature.pdf.domain.ScanFilterMode
import red.line.studentsuite.feature.pdf.domain.ScannedPageDraft

data class PdfUiState(
  val capabilities: PdfToolkitCapabilities,
  val activeTab: PdfSubTool = PdfSubTool.VIEWER,
  val libraryPdfs: List<PdfLibraryItem> = emptyList(),
  // Viewer state
  val openedPdf: PdfLibraryItem? = null,
  val viewerPageIndex: Int = 0,
  val viewerZoomScale: Float = 1f,
  val viewerRotationDegrees: Int = 0,
  val isFullscreen: Boolean = false,
  val currentPageBitmap: Bitmap? = null,
  val isRenderingPage: Boolean = false,
  // Operations state
  val selectedOperation: PdfOperationKind = PdfOperationKind.MERGE,
  val targetPdfForOps: PdfLibraryItem? = null,
  val mergeQueuePaths: List<String> = emptyList(),
  val selectedImagePaths: List<String> = emptyList(),
  val compressionPreset: PdfCompressionPreset = PdfCompressionPreset.BALANCED,
  val compressRasterFallback: Boolean = false,
  val lastCompressOutcome: PdfCompressOutcome? = null,
  val lastOutputPdf: PdfLibraryItem? = null,
  // Scanner state
  val scanDrafts: List<ScannedPageDraft> = emptyList(),
  val activeScanIndex: Int = -1,
  val isBusy: Boolean = false,
  val statusMessage: LocalizedText? = null,
  val errorMessage: LocalizedText? = null,
) {
  val activeScanDraft: ScannedPageDraft?
    get() = scanDrafts.getOrNull(activeScanIndex)
}

class PdfViewModel(
  private val repository: PdfRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(PdfUiState(capabilities = repository.getCapabilities()))
  val uiState: StateFlow<PdfUiState> = _uiState.asStateFlow()

  init {
    refreshLibrary()
  }

  fun refreshLibrary() {
    viewModelScope.launch {
      val list = repository.listWorkspacePdfs()
      _uiState.update { state ->
        val defaultTarget = state.targetPdfForOps
          ?.let { current -> list.firstOrNull { it.path == current.path } }
          ?: list.firstOrNull()
        state.copy(
          libraryPdfs = list,
          targetPdfForOps = defaultTarget,
        )
      }
    }
  }

  fun selectTab(tab: PdfSubTool) {
    _uiState.update { it.copy(activeTab = tab) }
  }

  fun selectOperation(op: PdfOperationKind) {
    _uiState.update { it.copy(selectedOperation = op, lastCompressOutcome = null) }
  }

  fun selectTargetPdfForOps(item: PdfLibraryItem) {
    _uiState.update { it.copy(targetPdfForOps = item, lastCompressOutcome = null) }
  }

  fun importPdfFromUri(uri: Uri, openInViewer: Boolean = true) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.importPdfFromUri(uri)) {
        is AppResult.Success -> {
          refreshLibrary()
          _uiState.update {
            it.copy(
              isBusy = false,
              targetPdfForOps = res.data,
              statusMessage = LocalizedText("فایل PDF وارد شد: ${res.data.name}", "Imported PDF: ${res.data.name}"),
            )
          }
          if (openInViewer) {
            openPdfInViewer(res.data)
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun openPdfFilePath(path: String) {
    val file = File(path)
    if (!file.exists() || !file.isFile) return
    viewModelScope.launch {
      when (val res = repository.inspectPdf(file)) {
        is AppResult.Success -> openPdfInViewer(
          PdfLibraryItem(
            name = file.name,
            path = file.absolutePath,
            sizeBytes = file.length(),
            pageCount = res.data.pageCount,
            modifiedAtMillis = file.lastModified(),
          ),
        )
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun openPdfInViewer(item: PdfLibraryItem) {
    _uiState.update {
      it.copy(
        activeTab = PdfSubTool.VIEWER,
        openedPdf = item,
        viewerPageIndex = 0,
        viewerZoomScale = 1f,
        viewerRotationDegrees = 0,
        errorMessage = null,
      )
    }
    loadCurrentViewerPage()
  }

  fun goToViewerPage(zeroBasedIndex: Int) {
    val opened = _uiState.value.openedPdf ?: return
    val clamped = zeroBasedIndex.coerceIn(0, (opened.pageCount - 1).coerceAtLeast(0))
    _uiState.update { it.copy(viewerPageIndex = clamped) }
    loadCurrentViewerPage()
  }

  fun changeViewerZoom(delta: Float) {
    _uiState.update { it.copy(viewerZoomScale = (it.viewerZoomScale + delta).coerceIn(0.6f, 3.5f)) }
  }

  fun rotateViewerClockwise() {
    _uiState.update { it.copy(viewerRotationDegrees = (it.viewerRotationDegrees + 90) % 360) }
  }

  fun setFullscreen(fullscreen: Boolean) {
    _uiState.update { it.copy(isFullscreen = fullscreen) }
  }

  private fun loadCurrentViewerPage() {
    val state = _uiState.value
    val opened = state.openedPdf ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isRenderingPage = true, errorMessage = null) }
      when (val res = repository.renderViewerPage(File(opened.path), state.viewerPageIndex, 1080)) {
        is AppResult.Success -> _uiState.update {
          it.copy(currentPageBitmap = res.data, isRenderingPage = false)
        }
        is AppResult.Error -> _uiState.update {
          it.copy(isRenderingPage = false, currentPageBitmap = null, errorMessage = res.error.message)
        }
        AppResult.Loading -> Unit
      }
    }
  }

  fun addToMergeQueue(path: String) {
    _uiState.update { state ->
      if (state.mergeQueuePaths.contains(path)) state
      else state.copy(mergeQueuePaths = state.mergeQueuePaths + path)
    }
  }

  fun removeFromMergeQueue(index: Int) {
    _uiState.update { state ->
      if (index !in state.mergeQueuePaths.indices) state
      else state.copy(mergeQueuePaths = state.mergeQueuePaths.toMutableList().apply { removeAt(index) })
    }
  }

  fun moveInMergeQueue(index: Int, delta: Int) {
    _uiState.update { state ->
      val target = index + delta
      if (index !in state.mergeQueuePaths.indices || target !in state.mergeQueuePaths.indices) return@update state
      val list = state.mergeQueuePaths.toMutableList()
      val item = list.removeAt(index)
      list.add(target, item)
      state.copy(mergeQueuePaths = list)
    }
  }

  fun executeMerge(outputName: String) {
    if (_uiState.value.isBusy) return
    val paths = _uiState.value.mergeQueuePaths
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.mergePdfs(paths, outputName)) {
        is AppResult.Success -> onOperationOutputReady(res.data, LocalizedText("فایل‌ها ادغام شدند", "PDFs merged successfully"))
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun executeSplitRange(startPage: Int, endPage: Int, outputName: String) {
    if (_uiState.value.isBusy) return
    val target = _uiState.value.targetPdfForOps ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.splitPdfByRange(target.path, startPage, endPage, outputName)) {
        is AppResult.Success -> onOperationOutputReady(res.data, LocalizedText("تقسیم بازه انجام شد", "Split PDF created"))
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun executeExtractPages(pagesOneBased: List<Int>, outputName: String) {
    if (_uiState.value.isBusy) return
    val target = _uiState.value.targetPdfForOps ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.extractPages(target.path, pagesOneBased, outputName)) {
        is AppResult.Success -> onOperationOutputReady(res.data, LocalizedText("صفحات استخراج شدند", "Pages extracted"))
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun executeDeletePages(pagesToDelete: Set<Int>, outputName: String) {
    if (_uiState.value.isBusy) return
    val target = _uiState.value.targetPdfForOps ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.deletePages(target.path, pagesToDelete, outputName)) {
        is AppResult.Success -> onOperationOutputReady(res.data, LocalizedText("صفحات انتخابی حذف شدند", "Selected pages removed"))
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun executeReorderPages(newOrderOneBased: List<Int>, outputName: String) {
    if (_uiState.value.isBusy) return
    val target = _uiState.value.targetPdfForOps ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.reorderPages(target.path, newOrderOneBased, outputName)) {
        is AppResult.Success -> onOperationOutputReady(res.data, LocalizedText("ترتیب صفحات ذخیره شد", "Reordered PDF saved"))
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun executeRotatePages(targetPages: Set<Int>, deltaDegrees: Int, outputName: String) {
    if (_uiState.value.isBusy) return
    val target = _uiState.value.targetPdfForOps ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.rotatePages(target.path, targetPages, deltaDegrees, outputName)) {
        is AppResult.Success -> onOperationOutputReady(res.data, LocalizedText("چرخش صفحات اعمال شد", "Pages rotated"))
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun importImagesForPdf(uris: List<Uri>) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      val imported = mutableListOf<String>()
      for (uri in uris) {
        when (val res = repository.importImageUriToScanCache(uri)) {
          is AppResult.Success -> imported.add(res.data.absolutePath)
          is AppResult.Error -> {
            _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
            return@launch
          }
          AppResult.Loading -> Unit
        }
      }
      _uiState.update {
        it.copy(
          isBusy = false,
          selectedImagePaths = it.selectedImagePaths + imported,
        )
      }
    }
  }

  fun clearSelectedImagesForPdf() {
    _uiState.update { it.copy(selectedImagePaths = emptyList()) }
  }

  fun executeImagesToPdf(outputName: String, fitToA4: Boolean = true) {
    if (_uiState.value.isBusy) return
    val paths = _uiState.value.selectedImagePaths
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.imagesToPdf(paths, outputName, fitToA4)) {
        is AppResult.Success -> onOperationOutputReady(res.data, LocalizedText("PDF از تصاویر ساخته شد", "Created PDF from images"))
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun setCompressionPreset(preset: PdfCompressionPreset) {
    _uiState.update { it.copy(compressionPreset = preset) }
  }

  fun setCompressRasterFallback(enabled: Boolean) {
    _uiState.update { it.copy(compressRasterFallback = enabled) }
  }

  fun executeCompress(outputName: String) {
    if (_uiState.value.isBusy) return
    val target = _uiState.value.targetPdfForOps ?: return
    val preset = _uiState.value.compressionPreset
    val rasterFallback = _uiState.value.compressRasterFallback
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.compressPdf(target.path, preset, rasterFallback, outputName)) {
        is AppResult.Success -> {
          refreshLibrary()
          _uiState.update {
            it.copy(
              isBusy = false,
              lastCompressOutcome = res.data,
              lastOutputPdf = res.data.outputItem,
              statusMessage = LocalizedText("فشرده‌سازی انجام شد: ${res.data.outputItem.name}", "Compressed: ${res.data.outputItem.name}"),
            )
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  // Document Scanner pipeline
  fun addScannedImageFile(sourceFile: File) {
    val draft = ScannedPageDraft(
      id = UUID.randomUUID().toString().take(8),
      sourceImagePath = sourceFile.absolutePath,
      processedImagePath = sourceFile.absolutePath,
    )
    _uiState.update { state ->
      val next = state.scanDrafts + draft
      state.copy(
        scanDrafts = next,
        activeScanIndex = next.lastIndex,
      )
    }
    reprocessActiveScan()
  }

  fun importScanImagesFromUris(uris: List<Uri>) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      for (uri in uris) {
        when (val res = repository.importImageUriToScanCache(uri)) {
          is AppResult.Success -> addScannedImageFile(res.data)
          is AppResult.Error -> {
            _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
            return@launch
          }
          AppResult.Loading -> Unit
        }
      }
      _uiState.update { it.copy(isBusy = false) }
    }
  }

  fun selectScanDraft(index: Int) {
    _uiState.update { it.copy(activeScanIndex = index.coerceIn(-1, it.scanDrafts.lastIndex)) }
  }

  fun removeScanDraft(index: Int) {
    _uiState.update { state ->
      if (index !in state.scanDrafts.indices) return@update state
      val next = state.scanDrafts.toMutableList().apply { removeAt(index) }
      val nextIdx = if (next.isEmpty()) -1 else state.activeScanIndex.coerceIn(0, next.lastIndex)
      state.copy(scanDrafts = next, activeScanIndex = nextIdx)
    }
  }

  fun updateActiveScanDraft(transform: (ScannedPageDraft) -> ScannedPageDraft) {
    _uiState.update { state ->
      val idx = state.activeScanIndex
      if (idx !in state.scanDrafts.indices) return@update state
      val next = state.scanDrafts.toMutableList()
      next[idx] = transform(next[idx])
      state.copy(scanDrafts = next)
    }
  }

  fun updateActiveScanCorner(cornerIdx: Int, newPoint: NormalizedCornerPoint) {
    updateActiveScanDraft { draft ->
      val nextCorners = draft.corners.toMutableList()
      if (cornerIdx in nextCorners.indices) {
        nextCorners[cornerIdx] = NormalizedCornerPoint(
          x = newPoint.x.coerceIn(0.02f, 0.98f),
          y = newPoint.y.coerceIn(0.02f, 0.98f),
        )
      }
      draft.copy(corners = nextCorners)
    }
  }

  fun reprocessActiveScan() {
    val state = _uiState.value
    val idx = state.activeScanIndex
    val draft = state.scanDrafts.getOrNull(idx) ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.processScannedPage(draft)) {
        is AppResult.Success -> {
          _uiState.update { curr ->
            val list = curr.scanDrafts.toMutableList()
            if (idx in list.indices) {
              list[idx] = list[idx].copy(processedImagePath = res.data)
            }
            curr.copy(scanDrafts = list, isBusy = false)
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun setScanFilterMode(mode: ScanFilterMode) {
    updateActiveScanDraft { it.copy(filterMode = mode) }
    reprocessActiveScan()
  }

  fun rotateActiveScan90() {
    updateActiveScanDraft { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    reprocessActiveScan()
  }

  fun compileScansToPdf(outputName: String) {
    if (_uiState.value.isBusy) return
    val drafts = _uiState.value.scanDrafts
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      when (val res = repository.compileScansToPdf(drafts, outputName)) {
        is AppResult.Success -> {
          _uiState.update { it.copy(scanDrafts = emptyList(), activeScanIndex = -1) }
          onOperationOutputReady(res.data, LocalizedText("اسکن چندصفحه‌ای به PDF تبدیل شد", "Scanned pages saved as PDF"))
        }
        is AppResult.Error -> _uiState.update { it.copy(isBusy = false, errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun exportPdfToSafUri(sourcePath: String, destUri: Uri) {
    viewModelScope.launch {
      when (val res = repository.exportPdfToSafUri(sourcePath, destUri)) {
        is AppResult.Success -> _uiState.update {
          it.copy(statusMessage = LocalizedText("فایل در مسیر انتخابی ذخیره شد", "Saved to chosen location"))
        }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun createShareIntent(path: String): Intent = repository.createShareIntent(path)

  fun createOpenExternalIntent(path: String): Intent = repository.createOpenExternalIntent(path)

  fun printPdf(context: Context, path: String) {
    val ok = repository.printPdf(context, path)
    if (!ok) {
      _uiState.update {
        it.copy(errorMessage = LocalizedText("سرویس چاپ در دسترس نیست.", "Print service unavailable."))
      }
    }
  }

  fun dismissNotice() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  private fun onOperationOutputReady(item: PdfLibraryItem, msg: LocalizedText) {
    refreshLibrary()
    _uiState.update {
      it.copy(
        isBusy = false,
        lastOutputPdf = item,
        statusMessage = msg,
      )
    }
  }

  override fun onCleared() {
    super.onCleared()
    viewModelScope.launch { repository.clearViewerCache() }
  }

  class Factory(
    private val repository: PdfRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      PdfViewModel(repository) as T
  }
}

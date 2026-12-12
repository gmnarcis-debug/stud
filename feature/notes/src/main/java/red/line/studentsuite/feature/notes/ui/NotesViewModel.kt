package red.line.studentsuite.feature.notes.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.feature.notes.domain.CalloutKind
import red.line.studentsuite.feature.notes.domain.NoteBlock
import red.line.studentsuite.feature.notes.domain.NoteSearchHit
import red.line.studentsuite.feature.notes.domain.NotebookFolderFilter
import red.line.studentsuite.feature.notes.domain.NotebookItem
import red.line.studentsuite.feature.notes.domain.NotebookPageItem
import red.line.studentsuite.feature.notes.domain.NotebookSortOption
import red.line.studentsuite.feature.notes.domain.NotesRepository
import red.line.studentsuite.feature.notes.domain.NotesSnapshot

enum class SaveStatus(val label: LocalizedText) {
  IDLE(LocalizedText("آماده", "Ready")),
  SAVING(LocalizedText("در حال ذخیره...", "Saving...")),
  SAVED(LocalizedText("ذخیره شد", "Saved")),
  ERROR(LocalizedText("خطا در ذخیره", "Save error")),
}

data class NotesUiState(
  val snapshot: NotesSnapshot = NotesSnapshot(),
  val folderFilter: NotebookFolderFilter = NotebookFolderFilter.ACTIVE,
  val sortOption: NotebookSortOption = NotebookSortOption.CUSTOM_ORDER,
  val selectedCourseId: Long? = null,
  val searchQuery: String = "",
  val searchHits: List<NoteSearchHit> = emptyList(),
  val visibleNotebooks: List<NotebookItem> = emptyList(),
  // Active Editor State
  val openNotebook: NotebookItem? = null,
  val openNotebookPages: List<NotebookPageItem> = emptyList(),
  val activePage: NotebookPageItem? = null,
  val draftBlocks: List<NoteBlock> = emptyList(),
  val selectedBlockId: String? = null,
  val editorSearchQuery: String = "",
  val saveStatus: SaveStatus = SaveStatus.IDLE,
  val isExportingPdf: Boolean = false,
  val exportedPdfPath: String? = null,
  val exportNotice: LocalizedText? = null,
  val pendingShareText: String? = null,
  val errorMessage: LocalizedText? = null,
)

private data class NotesControlState(
  val folderFilter: NotebookFolderFilter = NotebookFolderFilter.ACTIVE,
  val sortOption: NotebookSortOption = NotebookSortOption.CUSTOM_ORDER,
  val selectedCourseId: Long? = null,
  val searchQuery: String = "",
  val searchHits: List<NoteSearchHit> = emptyList(),
  val openNotebookId: Long? = null,
  val activePageId: Long? = null,
  val draftBlocks: List<NoteBlock>? = null,
  val draftPageId: Long? = null,
  val selectedBlockId: String? = null,
  val editorSearchQuery: String = "",
  val saveStatus: SaveStatus = SaveStatus.IDLE,
  val isExportingPdf: Boolean = false,
  val exportedPdfPath: String? = null,
  val exportNotice: LocalizedText? = null,
  val pendingShareText: String? = null,
  val errorMessage: LocalizedText? = null,
)

class NotesViewModel(
  private val repository: NotesRepository,
) : ViewModel() {

  private val controlState = MutableStateFlow(NotesControlState())
  private var autoSaveJob: Job? = null

  val uiState: StateFlow<NotesUiState> = combine(
    repository.observeNotesSnapshot(),
    controlState,
  ) { snapshot, control ->
    val filteredNotebooks = snapshot.notebooks.filter { nb ->
      val folderMatch = when (control.folderFilter) {
        NotebookFolderFilter.ACTIVE -> !nb.isDeleted && !nb.isArchived
        NotebookFolderFilter.ARCHIVED -> !nb.isDeleted && nb.isArchived
        NotebookFolderFilter.TRASH -> nb.isDeleted
      }
      val courseMatch = control.selectedCourseId == null || nb.courseId == control.selectedCourseId
      folderMatch && courseMatch
    }

    val sortedNotebooks = when (control.sortOption) {
      NotebookSortOption.CUSTOM_ORDER -> filteredNotebooks.sortedWith(
        compareBy<NotebookItem> { it.sortOrder }.thenByDescending { it.updatedAtMillis },
      )
      NotebookSortOption.UPDATED_DESC -> filteredNotebooks.sortedByDescending { it.updatedAtMillis }
      NotebookSortOption.CREATED_DESC -> filteredNotebooks.sortedByDescending { it.createdAtMillis }
      NotebookSortOption.NAME_ASC -> filteredNotebooks.sortedBy { it.title.lowercase() }
    }

    val openNotebook = control.openNotebookId?.let { id ->
      snapshot.notebooks.firstOrNull { it.id == id && !it.isDeleted }
    }
    val openPages = if (openNotebook != null) {
      snapshot.pagesByNotebookId[openNotebook.id].orEmpty().sortedBy { it.pageOrder }
    } else {
      emptyList()
    }
    val activePage = if (openPages.isNotEmpty()) {
      openPages.firstOrNull { it.id == control.activePageId } ?: openPages.first()
    } else {
      null
    }
    val effectiveBlocks = when {
      activePage == null -> emptyList()
      control.draftPageId == activePage.id && control.draftBlocks != null -> control.draftBlocks
      else -> activePage.blocks
    }

    NotesUiState(
      snapshot = snapshot,
      folderFilter = control.folderFilter,
      sortOption = control.sortOption,
      selectedCourseId = control.selectedCourseId,
      searchQuery = control.searchQuery,
      searchHits = control.searchHits,
      visibleNotebooks = sortedNotebooks,
      openNotebook = openNotebook,
      openNotebookPages = openPages,
      activePage = activePage,
      draftBlocks = effectiveBlocks,
      selectedBlockId = control.selectedBlockId ?: effectiveBlocks.firstOrNull()?.id,
      editorSearchQuery = control.editorSearchQuery,
      saveStatus = control.saveStatus,
      isExportingPdf = control.isExportingPdf,
      exportedPdfPath = control.exportedPdfPath,
      exportNotice = control.exportNotice,
      pendingShareText = control.pendingShareText,
      errorMessage = control.errorMessage,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = NotesUiState(),
  )

  fun setFolderFilter(filter: NotebookFolderFilter) {
    controlState.update { it.copy(folderFilter = filter) }
  }

  fun setSortOption(option: NotebookSortOption) {
    controlState.update { it.copy(sortOption = option) }
  }

  fun setCourseFilter(courseId: Long?) {
    controlState.update { it.copy(selectedCourseId = courseId) }
  }

  fun onSearchQueryChanged(query: String) {
    controlState.update { it.copy(searchQuery = query) }
    viewModelScope.launch {
      val hits = if (query.isBlank()) emptyList() else repository.searchNotes(query)
      controlState.update { it.copy(searchHits = hits) }
    }
  }

  fun saveNotebook(notebook: NotebookItem, openAfterSave: Boolean = false) {
    viewModelScope.launch {
      val id = repository.saveNotebook(notebook)
      if (openAfterSave) {
        openNotebook(id)
      }
    }
  }

  fun setNotebookArchived(notebookId: Long, archived: Boolean) {
    viewModelScope.launch { repository.setNotebookArchived(notebookId, archived) }
  }

  fun softDeleteNotebook(notebookId: Long) {
    viewModelScope.launch {
      if (controlState.value.openNotebookId == notebookId) {
        closeNotebookEditor()
      }
      repository.softDeleteNotebook(notebookId)
    }
  }

  fun restoreNotebook(notebookId: Long) {
    viewModelScope.launch { repository.restoreNotebook(notebookId) }
  }

  fun permanentlyDeleteNotebook(notebookId: Long) {
    viewModelScope.launch { repository.permanentlyDeleteNotebook(notebookId) }
  }

  fun moveNotebook(notebook: NotebookItem, delta: Int) {
    val list = uiState.value.visibleNotebooks
    val idx = list.indexOfFirst { it.id == notebook.id }
    val targetIdx = idx + delta
    if (idx < 0 || targetIdx !in list.indices) return
    val other = list[targetIdx]
    viewModelScope.launch {
      repository.swapNotebookOrder(notebook, other)
    }
  }

  fun openNotebook(notebookId: Long, targetPageId: Long? = null) {
    flushAutoSaveNow()
    controlState.update {
      it.copy(
        openNotebookId = notebookId,
        activePageId = targetPageId,
        draftBlocks = null,
        draftPageId = null,
        selectedBlockId = null,
        editorSearchQuery = "",
        saveStatus = SaveStatus.IDLE,
      )
    }
  }

  fun closeNotebookEditor() {
    flushAutoSaveNow()
    controlState.update {
      it.copy(
        openNotebookId = null,
        activePageId = null,
        draftBlocks = null,
        draftPageId = null,
        selectedBlockId = null,
        editorSearchQuery = "",
      )
    }
  }

  fun selectPage(page: NotebookPageItem) {
    flushAutoSaveNow()
    controlState.update {
      it.copy(
        activePageId = page.id,
        draftBlocks = page.blocks,
        draftPageId = page.id,
        selectedBlockId = page.blocks.firstOrNull()?.id,
        saveStatus = SaveStatus.IDLE,
      )
    }
  }

  fun createPage(title: String) {
    val nbId = uiState.value.openNotebook?.id ?: return
    flushAutoSaveNow()
    viewModelScope.launch {
      val newPageId = repository.createPage(nbId, title)
      controlState.update {
        it.copy(
          activePageId = newPageId,
          draftBlocks = null,
          draftPageId = null,
          saveStatus = SaveStatus.SAVED,
        )
      }
    }
  }

  fun renamePage(pageId: Long, newTitle: String) {
    viewModelScope.launch {
      repository.renamePage(pageId, newTitle)
    }
  }

  fun deletePage(pageId: Long) {
    val nbId = uiState.value.openNotebook?.id ?: return
    autoSaveJob?.cancel()
    viewModelScope.launch {
      repository.deletePage(nbId, pageId)
      controlState.update {
        it.copy(
          activePageId = null,
          draftBlocks = null,
          draftPageId = null,
        )
      }
    }
  }

  fun movePage(page: NotebookPageItem, delta: Int) {
    val pages = uiState.value.openNotebookPages
    val idx = pages.indexOfFirst { it.id == page.id }
    val targetIdx = idx + delta
    if (idx < 0 || targetIdx !in pages.indices) return
    val other = pages[targetIdx]
    viewModelScope.launch {
      repository.swapPageOrder(page, other)
    }
  }

  fun selectBlock(blockId: String) {
    controlState.update { it.copy(selectedBlockId = blockId) }
  }

  fun onEditorSearchChanged(query: String) {
    controlState.update { it.copy(editorSearchQuery = query) }
  }

  fun updateBlocks(newBlocks: List<NoteBlock>) {
    val pageId = uiState.value.activePage?.id ?: return
    controlState.update {
      it.copy(
        draftPageId = pageId,
        draftBlocks = newBlocks,
        saveStatus = SaveStatus.SAVING,
      )
    }
    autoSaveJob?.cancel()
    autoSaveJob = viewModelScope.launch {
      delay(450L)
      persistDraft(pageId, newBlocks)
    }
  }

  fun updateSelectedTextBlock(transform: (NoteBlock.TextBlock) -> NoteBlock.TextBlock) {
    val currentBlocks = uiState.value.draftBlocks
    val targetId = uiState.value.selectedBlockId
    val idx = currentBlocks.indexOfFirst { it.id == targetId && it is NoteBlock.TextBlock }
      .takeIf { it >= 0 }
      ?: currentBlocks.indexOfLast { it is NoteBlock.TextBlock }
    if (idx < 0) return
    val block = currentBlocks[idx] as NoteBlock.TextBlock
    val updated = currentBlocks.toMutableList()
    updated[idx] = transform(block)
    updateBlocks(updated)
  }

  fun appendTextBlock() {
    val newBlock = NoteBlock.TextBlock()
    updateBlocks(uiState.value.draftBlocks + newBlock)
    controlState.update { it.copy(selectedBlockId = newBlock.id) }
  }

  fun appendTableBlock() {
    val newBlock = NoteBlock.TableBlock()
    updateBlocks(uiState.value.draftBlocks + newBlock)
    controlState.update { it.copy(selectedBlockId = newBlock.id) }
  }

  fun appendFormulaBlock(expression: String = "") {
    val newBlock = NoteBlock.FormulaBlock(expression = expression)
    updateBlocks(uiState.value.draftBlocks + newBlock)
    controlState.update { it.copy(selectedBlockId = newBlock.id) }
  }

  fun appendCalloutBlock(kind: CalloutKind = CalloutKind.TIP) {
    val newBlock = NoteBlock.CalloutBlock(kind = kind, text = "")
    updateBlocks(uiState.value.draftBlocks + newBlock)
    controlState.update { it.copy(selectedBlockId = newBlock.id) }
  }

  fun appendDatePageStamp() {
    val pageIndex = (uiState.value.openNotebookPages.indexOfFirst { it.id == uiState.value.activePage?.id } + 1)
      .coerceAtLeast(1)
    val today = LocalDate.now().toString()
    val stamp = NoteBlock.DateStampBlock(label = "صفحه $pageIndex • $today")
    updateBlocks(uiState.value.draftBlocks + stamp)
    controlState.update { it.copy(selectedBlockId = stamp.id) }
  }

  fun insertImageFromUri(uri: Uri) {
    viewModelScope.launch {
      when (val res = repository.importImageFromUri(uri)) {
        is AppResult.Success -> {
          val imgBlock = NoteBlock.ImageBlock(localPath = res.data)
          updateBlocks(uiState.value.draftBlocks + imgBlock)
          controlState.update { it.copy(selectedBlockId = imgBlock.id) }
        }
        is AppResult.Error -> {
          controlState.update { it.copy(errorMessage = res.error.message) }
        }
        AppResult.Loading -> Unit
      }
    }
  }

  suspend fun importCoverImageFromUri(uri: Uri): String? {
    return when (val res = repository.importImageFromUri(uri)) {
      is AppResult.Success -> res.data
      is AppResult.Error -> {
        controlState.update { it.copy(errorMessage = res.error.message) }
        null
      }
      AppResult.Loading -> null
    }
  }

  fun moveBlock(blockId: String, delta: Int) {
    val list = uiState.value.draftBlocks.toMutableList()
    val idx = list.indexOfFirst { it.id == blockId }
    val targetIdx = idx + delta
    if (idx < 0 || targetIdx !in list.indices) return
    val item = list.removeAt(idx)
    list.add(targetIdx, item)
    updateBlocks(list)
  }

  fun deleteBlock(blockId: String) {
    val list = uiState.value.draftBlocks.filterNot { it.id == blockId }
    updateBlocks(list.ifEmpty { listOf(NoteBlock.TextBlock()) })
  }

  fun flushAutoSaveNow() {
    autoSaveJob?.cancel()
    val pageId = controlState.value.draftPageId ?: return
    val blocks = controlState.value.draftBlocks ?: return
    viewModelScope.launch {
      persistDraft(pageId, blocks)
    }
  }

  private suspend fun persistDraft(pageId: Long, blocks: List<NoteBlock>) {
    runCatching {
      repository.savePageBlocks(pageId, blocks)
    }.onSuccess {
      controlState.update { it.copy(saveStatus = SaveStatus.SAVED) }
    }.onFailure {
      controlState.update { it.copy(saveStatus = SaveStatus.ERROR) }
    }
  }

  fun preparePlainTextShare() {
    val nbId = uiState.value.openNotebook?.id ?: return
    flushAutoSaveNow()
    viewModelScope.launch {
      val doc = repository.buildExportDocument(nbId) ?: return@launch
      controlState.update { it.copy(pendingShareText = doc.toPlainText()) }
    }
  }

  fun consumePendingShare() {
    controlState.update { it.copy(pendingShareText = null) }
  }

  fun requestExport(
    format: ExportFormat,
    pdfOptions: PdfExportOptions = PdfExportOptions(),
  ) {
    if (controlState.value.isExportingPdf) return
    val nbId = uiState.value.openNotebook?.id ?: return
    flushAutoSaveNow()
    viewModelScope.launch {
      controlState.update { it.copy(isExportingPdf = true, exportedPdfPath = null) }
      when (val status = repository.requestExport(nbId, format, pdfOptions)) {
        is ExportStatus.EngineScheduled -> controlState.update {
          it.copy(isExportingPdf = false, exportNotice = status.notice)
        }
        is ExportStatus.Failed -> controlState.update {
          it.copy(isExportingPdf = false, exportNotice = status.error.message)
        }
        is ExportStatus.Completed -> {
          val isDocx = format == ExportFormat.DOCX || status.outputPath.endsWith(".docx", ignoreCase = true)
          controlState.update {
            it.copy(
              isExportingPdf = false,
              exportedPdfPath = status.outputPath,
              exportNotice = if (isDocx) {
                LocalizedText("فایل Word (DOCX) با موفقیت ساخته شد.", "Word DOCX generated successfully.")
              } else {
                LocalizedText("فایل PDF با موفقیت ساخته شد.", "PDF generated successfully.")
              },
            )
          }
        }
        else -> controlState.update { it.copy(isExportingPdf = false) }
      }
    }
  }

  fun copyExportedPdfToUri(localPath: String, destinationUri: Uri) {
    viewModelScope.launch {
      when (val res = repository.copyExportedFileToUri(localPath, destinationUri)) {
        is AppResult.Success -> controlState.update {
          it.copy(exportNotice = LocalizedText("نسخه کپی در مسیر انتخابی ذخیره شد.", "Saved copy to selected folder."))
        }
        is AppResult.Error -> controlState.update {
          it.copy(errorMessage = res.error.message)
        }
        AppResult.Loading -> Unit
      }
    }
  }

  fun buildExportShareIntent(localPath: String): Intent? =
    when (val res = repository.createShareExportIntent(localPath)) {
      is AppResult.Success -> res.data
      is AppResult.Error -> {
        controlState.update { it.copy(errorMessage = res.error.message) }
        null
      }
      AppResult.Loading -> null
    }

  fun dismissExportNotice() {
    controlState.update { it.copy(exportNotice = null, exportedPdfPath = null) }
  }

  fun clearErrorMessage() {
    controlState.update { it.copy(errorMessage = null) }
  }

  class Factory(
    private val repository: NotesRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      NotesViewModel(repository) as T
  }
}

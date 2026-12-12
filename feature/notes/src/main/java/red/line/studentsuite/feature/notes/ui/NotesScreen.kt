package red.line.studentsuite.feature.notes.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.feature.notes.domain.NoteBlock
import red.line.studentsuite.feature.notes.domain.NotebookFolderFilter
import red.line.studentsuite.feature.notes.domain.NotebookItem
import red.line.studentsuite.feature.notes.domain.NotebookPageItem
import red.line.studentsuite.feature.notes.domain.NotebookSortOption

@Composable
fun NotesScreen(
  uiState: NotesUiState,
  onSetFolderFilter: (NotebookFolderFilter) -> Unit,
  onSetSortOption: (NotebookSortOption) -> Unit,
  onSetCourseFilter: (Long?) -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onOpenNotebook: (Long, Long?) -> Unit,
  onCloseEditor: () -> Unit,
  onFlushAutoSave: () -> Unit,
  onSaveNotebook: (NotebookItem, Boolean) -> Unit,
  onSetArchived: (Long, Boolean) -> Unit,
  onSoftDelete: (Long) -> Unit,
  onRestore: (Long) -> Unit,
  onPermanentDelete: (Long) -> Unit,
  onMoveNotebook: (NotebookItem, Int) -> Unit,
  onImportCoverUri: suspend (Uri) -> String?,
  onSelectPage: (NotebookPageItem) -> Unit,
  onCreatePage: (String) -> Unit,
  onRenamePage: (Long, String) -> Unit,
  onDeletePage: (Long) -> Unit,
  onMovePage: (NotebookPageItem, Int) -> Unit,
  onSelectBlock: (String) -> Unit,
  onUpdateBlocks: (List<NoteBlock>) -> Unit,
  onUpdateSelectedTextBlock: ((NoteBlock.TextBlock) -> NoteBlock.TextBlock) -> Unit,
  onAppendText: () -> Unit,
  onAppendTable: () -> Unit,
  onAppendFormula: () -> Unit,
  onAppendCallout: () -> Unit,
  onAppendDatePageStamp: () -> Unit,
  onInsertImageUri: (Uri) -> Unit,
  onMoveBlock: (String, Int) -> Unit,
  onDeleteBlock: (String) -> Unit,
  onEditorSearchChanged: (String) -> Unit,
  onPrepareSharePlainText: () -> Unit,
  onConsumePendingShare: () -> Unit,
  onRequestExport: (ExportFormat, PdfExportOptions) -> Unit,
  onCopyExportToUri: (String, Uri) -> Unit = { _, _ -> },
  onBuildExportShareIntent: (String) -> Intent? = { null },
  onOpenPdfInViewer: (String) -> Unit = {},
  onDismissExportNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("notes_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 880.dp)
        .testTag("notes_lazy_column"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        if (uiState.openNotebook == null) {
          NotesLibrarySection(
            uiState = uiState,
            onSetFolderFilter = onSetFolderFilter,
            onSetSortOption = onSetSortOption,
            onSetCourseFilter = onSetCourseFilter,
            onSearchQueryChanged = onSearchQueryChanged,
            onOpenNotebook = onOpenNotebook,
            onSaveNotebook = onSaveNotebook,
            onSetArchived = onSetArchived,
            onSoftDelete = onSoftDelete,
            onRestore = onRestore,
            onPermanentDelete = onPermanentDelete,
            onMoveNotebook = onMoveNotebook,
            onImportCoverUri = onImportCoverUri,
          )
        } else {
          RichNoteEditorSection(
            uiState = uiState,
            onCloseEditor = onCloseEditor,
            onFlushAutoSave = onFlushAutoSave,
            onSelectPage = onSelectPage,
            onCreatePage = onCreatePage,
            onRenamePage = onRenamePage,
            onDeletePage = onDeletePage,
            onMovePage = onMovePage,
            onSelectBlock = onSelectBlock,
            onUpdateBlocks = onUpdateBlocks,
            onUpdateSelectedTextBlock = onUpdateSelectedTextBlock,
            onAppendText = onAppendText,
            onAppendTable = onAppendTable,
            onAppendFormula = onAppendFormula,
            onAppendCallout = onAppendCallout,
            onAppendDatePageStamp = onAppendDatePageStamp,
            onInsertImageUri = onInsertImageUri,
            onMoveBlock = onMoveBlock,
            onDeleteBlock = onDeleteBlock,
            onEditorSearchChanged = onEditorSearchChanged,
            onPrepareSharePlainText = onPrepareSharePlainText,
            onConsumePendingShare = onConsumePendingShare,
            onRequestExport = onRequestExport,
            onCopyExportToUri = onCopyExportToUri,
            onBuildExportShareIntent = onBuildExportShareIntent,
            onOpenPdfInViewer = onOpenPdfInViewer,
            onDismissExportNotice = onDismissExportNotice,
          )
        }
      }
    }
  }
}

package red.line.studentsuite.feature.notes.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.export.domain.PdfOrientation
import red.line.studentsuite.core.export.domain.PdfPageSize
import red.line.studentsuite.core.export.pdf.PdfPrintHelper
import red.line.studentsuite.feature.notes.domain.NoteBlock
import red.line.studentsuite.feature.notes.domain.NoteFontChoice
import red.line.studentsuite.feature.notes.domain.NoteListStyle
import red.line.studentsuite.feature.notes.domain.NoteTextAlignment
import red.line.studentsuite.feature.notes.domain.NoteTextDirection
import red.line.studentsuite.feature.notes.domain.NoteTextStyle
import red.line.studentsuite.feature.notes.domain.NotebookPageItem
import java.io.File

private val NoteTextColorPalette = listOf(
  0L,
  0xFF4338CAL,
  0xFF7C3AEDL,
  0xFF10B981L,
  0xFFD97706L,
  0xFFE11D48L,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RichNoteEditorSection(
  uiState: NotesUiState,
  onCloseEditor: () -> Unit,
  onFlushAutoSave: () -> Unit,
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
  onInsertImageUri: (android.net.Uri) -> Unit,
  onMoveBlock: (String, Int) -> Unit,
  onDeleteBlock: (String) -> Unit,
  onEditorSearchChanged: (String) -> Unit,
  onPrepareSharePlainText: () -> Unit,
  onConsumePendingShare: () -> Unit,
  onRequestExport: (ExportFormat, PdfExportOptions) -> Unit,
  onCopyExportToUri: (String, android.net.Uri) -> Unit,
  onBuildExportShareIntent: (String) -> Intent?,
  onOpenPdfInViewer: (String) -> Unit,
  onDismissExportNotice: () -> Unit,
) {
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  var showSearchBar by remember { mutableStateOf(false) }
  var showNewPageDialog by remember { mutableStateOf(false) }
  var showPdfOptionsDialog by remember { mutableStateOf(false) }
  var renamingPage by remember { mutableStateOf<NotebookPageItem?>(null) }

  val savePdfCopyLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/pdf"),
  ) { destUri ->
    val path = uiState.exportedPdfPath
    if (destUri != null && !path.isNullOrBlank()) {
      onCopyExportToUri(path, destUri)
    }
  }

  val saveDocxCopyLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(ExportFormat.DOCX.mimeType),
  ) { destUri ->
    val path = uiState.exportedPdfPath
    if (destUri != null && !path.isNullOrBlank()) {
      onCopyExportToUri(path, destUri)
    }
  }

  BackHandler { onCloseEditor() }

  DisposableEffect(Unit) {
    onDispose { onFlushAutoSave() }
  }

  LaunchedEffect(uiState.pendingShareText) {
    val shareText = uiState.pendingShareText
    if (!shareText.isNullOrBlank()) {
      val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, uiState.openNotebook?.title.orEmpty())
        putExtra(Intent.EXTRA_TEXT, shareText)
      }
      runCatching {
        context.startActivity(Intent.createChooser(shareIntent, uiState.openNotebook?.title ?: "Share"))
      }
      onConsumePendingShare()
    }
  }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      onInsertImageUri(uri)
    }
  }

  val selectedTextBlock = (uiState.draftBlocks.firstOrNull { it.id == uiState.selectedBlockId } as? NoteBlock.TextBlock)
    ?: (uiState.draftBlocks.lastOrNull { it is NoteBlock.TextBlock } as? NoteBlock.TextBlock)

  Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("notes_editor_root")) {
    // 1. Editor Header
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onCloseEditor,
          modifier = Modifier.testTag("editor_back_button"),
        ) {
          Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = localized(LocalizedText("بازگشت به دفترچه‌ها", "Back to notebooks")),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = uiState.openNotebook?.title.orEmpty(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = localized(uiState.saveStatus.label),
            style = MaterialTheme.typography.labelSmall,
            color = when (uiState.saveStatus) {
              SaveStatus.SAVED -> MaterialTheme.colorScheme.primary
              SaveStatus.ERROR -> MaterialTheme.colorScheme.error
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.testTag("editor_save_status"),
          )
        }
        IconButton(onClick = { showSearchBar = !showSearchBar }, modifier = Modifier.testTag("editor_search_toggle")) {
          Icon(Icons.Rounded.Search, contentDescription = localized(LocalizedText("جست‌وجو", "Search")))
        }
        IconButton(onClick = onPrepareSharePlainText, modifier = Modifier.testTag("editor_share_button")) {
          Icon(Icons.Rounded.Share, contentDescription = localized(LocalizedText("اشتراک‌گذاری متن", "Share Plain Text")))
        }
        IconButton(onClick = { showPdfOptionsDialog = true }, modifier = Modifier.testTag("editor_export_pdf_button")) {
          Icon(Icons.Rounded.PictureAsPdf, contentDescription = localized(LocalizedText("خروجی PDF", "Export PDF")))
        }
      }

      if (showSearchBar) {
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
          value = uiState.editorSearchQuery,
          onValueChange = onEditorSearchChanged,
          label = { Text(localized(LocalizedText("جست‌وجو در متن این صفحه", "Search in current page"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("editor_search_input"),
        )
      }

      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = false,
          enabled = !uiState.isExportingPdf,
          onClick = { showPdfOptionsDialog = true },
          label = { Text("PDF") },
          modifier = Modifier.testTag("editor_pdf_chip"),
        )
        FilterChip(
          selected = false,
          enabled = !uiState.isExportingPdf,
          onClick = { onRequestExport(ExportFormat.DOCX, PdfExportOptions()) },
          label = { Text("DOCX") },
        )
        FilterChip(
          selected = false,
          onClick = onPrepareSharePlainText,
          label = { Text(localized(LocalizedText("اشتراک متن", "Share Text"))) },
        )
      }
    }

    // 2. Pages Bar
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        uiState.openNotebookPages.forEachIndexed { idx, page ->
          FilterChip(
            selected = page.id == uiState.activePage?.id,
            onClick = { onSelectPage(page) },
            label = { Text("${idx + 1}. ${page.title}") },
            modifier = Modifier.testTag("page_chip_${page.id}"),
          )
        }
        FilterChip(
          selected = false,
          onClick = { showNewPageDialog = true },
          leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(localized(LocalizedText("صفحه جدید", "New Page"))) },
          modifier = Modifier.testTag("add_page_button"),
        )
      }
      uiState.activePage?.let { currentPage ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(onClick = { renamingPage = currentPage }) {
            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(localized(LocalizedText("تغییر نام صفحه", "Rename")))
          }
          TextButton(onClick = { onMovePage(currentPage, -1) }) {
            Text(localized(LocalizedText("جلوتر", "Move Back")))
          }
          TextButton(onClick = { onMovePage(currentPage, 1) }) {
            Text(localized(LocalizedText("عقب‌تر", "Move Forward")))
          }
          if (uiState.openNotebookPages.size > 1) {
            TextButton(onClick = { onDeletePage(currentPage.id) }) {
              Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(2.dp))
              Text(localized(LocalizedText("حذف صفحه", "Delete")), color = MaterialTheme.colorScheme.error)
            }
          }
        }
      }
    }

    // 3. Formatting & Insert Toolbar
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        NoteTextStyle.entries.forEach { st ->
          FilterChip(
            selected = selectedTextBlock?.style == st,
            onClick = { onUpdateSelectedTextBlock { it.copy(style = st) } },
            label = { Text(localized(st.label)) },
          )
        }
        FilterChip(
          selected = selectedTextBlock?.bold == true,
          onClick = { onUpdateSelectedTextBlock { it.copy(bold = !it.bold) } },
          leadingIcon = { Icon(Icons.Rounded.FormatBold, contentDescription = "Bold", modifier = Modifier.size(16.dp)) },
          label = { Text("B") },
          modifier = Modifier.testTag("format_bold_chip"),
        )
        FilterChip(
          selected = selectedTextBlock?.italic == true,
          onClick = { onUpdateSelectedTextBlock { it.copy(italic = !it.italic) } },
          leadingIcon = { Icon(Icons.Rounded.FormatItalic, contentDescription = "Italic", modifier = Modifier.size(16.dp)) },
          label = { Text("I") },
        )
        FilterChip(
          selected = selectedTextBlock?.underline == true,
          onClick = { onUpdateSelectedTextBlock { it.copy(underline = !it.underline) } },
          leadingIcon = { Icon(Icons.Rounded.FormatUnderlined, contentDescription = "Underline", modifier = Modifier.size(16.dp)) },
          label = { Text("U") },
        )
        FilterChip(
          selected = selectedTextBlock?.strikethrough == true,
          onClick = { onUpdateSelectedTextBlock { it.copy(strikethrough = !it.strikethrough) } },
          leadingIcon = { Icon(Icons.Rounded.FormatStrikethrough, contentDescription = "Strike", modifier = Modifier.size(16.dp)) },
          label = { Text("S") },
        )
        FilterChip(
          selected = selectedTextBlock?.listStyle == NoteListStyle.BULLET,
          onClick = {
            onUpdateSelectedTextBlock {
              it.copy(listStyle = if (it.listStyle == NoteListStyle.BULLET) NoteListStyle.NONE else NoteListStyle.BULLET)
            }
          },
          label = { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Bullet list", modifier = Modifier.size(18.dp)) },
        )
        FilterChip(
          selected = selectedTextBlock?.listStyle == NoteListStyle.NUMBERED,
          onClick = {
            onUpdateSelectedTextBlock {
              it.copy(listStyle = if (it.listStyle == NoteListStyle.NUMBERED) NoteListStyle.NONE else NoteListStyle.NUMBERED)
            }
          },
          label = { Icon(Icons.Rounded.FormatListNumbered, contentDescription = "Numbered list", modifier = Modifier.size(18.dp)) },
        )
        IconButton(onClick = { onUpdateSelectedTextBlock { it.copy(indentLevel = (it.indentLevel + 1).coerceAtMost(3)) } }) {
          Icon(Icons.AutoMirrored.Rounded.FormatIndentIncrease, contentDescription = localized(LocalizedText("افزایش تورفتگی", "Indent +")))
        }
        IconButton(onClick = { onUpdateSelectedTextBlock { it.copy(indentLevel = (it.indentLevel - 1).coerceAtLeast(0)) } }) {
          Icon(Icons.AutoMirrored.Rounded.FormatIndentDecrease, contentDescription = localized(LocalizedText("کاهش تورفتگی", "Indent -")))
        }
        NoteTextDirection.entries.forEach { dir ->
          FilterChip(
            selected = selectedTextBlock?.direction == dir,
            onClick = { onUpdateSelectedTextBlock { it.copy(direction = dir) } },
            label = { Text(localized(dir.label)) },
          )
        }
        IconButton(onClick = { onUpdateSelectedTextBlock { it.copy(alignment = NoteTextAlignment.START) } }) {
          Icon(Icons.AutoMirrored.Rounded.FormatAlignRight, contentDescription = "Align Start")
        }
        IconButton(onClick = { onUpdateSelectedTextBlock { it.copy(alignment = NoteTextAlignment.CENTER) } }) {
          Icon(Icons.Rounded.FormatAlignCenter, contentDescription = "Align Center")
        }
        IconButton(onClick = { onUpdateSelectedTextBlock { it.copy(alignment = NoteTextAlignment.END) } }) {
          Icon(Icons.AutoMirrored.Rounded.FormatAlignLeft, contentDescription = "Align End")
        }
        FilterChip(
          selected = false,
          onClick = { onUpdateSelectedTextBlock { it.copy(fontSizeSp = (it.fontSizeSp + 2).coerceAtMost(28)) } },
          label = { Text("A+") },
        )
        FilterChip(
          selected = false,
          onClick = { onUpdateSelectedTextBlock { it.copy(fontSizeSp = (it.fontSizeSp - 2).coerceAtLeast(12)) } },
          label = { Text("A-") },
        )
        NoteFontChoice.entries.forEach { fc ->
          FilterChip(
            selected = selectedTextBlock?.fontChoice == fc,
            onClick = { onUpdateSelectedTextBlock { it.copy(fontChoice = fc) } },
            label = { Text(localized(fc.label)) },
          )
        }
        NoteTextColorPalette.forEach { hex ->
          val previewColor = if (hex == 0L) MaterialTheme.colorScheme.onSurface else Color(hex)
          Box(
            modifier = Modifier
              .size(24.dp)
              .clip(CircleShape)
              .background(previewColor)
              .border(
                width = if (selectedTextBlock?.textColorHex == hex) 2.5.dp else 0.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
              )
              .clickable { onUpdateSelectedTextBlock { it.copy(textColorHex = hex) } },
          )
        }
        IconButton(
          onClick = {
            selectedTextBlock?.text?.let { txt ->
              clipboardManager.setText(AnnotatedString(txt))
            }
          },
        ) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = localized(LocalizedText("کپی متن", "Copy")))
        }
        IconButton(
          onClick = {
            val clipText = clipboardManager.getText()?.text
            if (!clipText.isNullOrEmpty()) {
              onUpdateSelectedTextBlock { it.copy(text = if (it.text.isBlank()) clipText else "${it.text}\n$clipText") }
            }
          },
        ) {
          Icon(Icons.Rounded.ContentPaste, contentDescription = localized(LocalizedText("جای‌گذاری", "Paste")))
        }
      }

      Spacer(Modifier.height(6.dp))

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterChip(
          selected = false,
          onClick = onAppendText,
          leadingIcon = { Icon(Icons.Rounded.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(localized(LocalizedText("+ متن", "+ Text"))) },
          modifier = Modifier.testTag("insert_text_block_button"),
        )
        FilterChip(
          selected = false,
          onClick = onAppendTable,
          leadingIcon = { Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(localized(LocalizedText("+ جدول", "+ Table"))) },
          modifier = Modifier.testTag("insert_table_block_button"),
        )
        FilterChip(
          selected = false,
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
          leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(localized(LocalizedText("+ تصویر", "+ Image"))) },
          modifier = Modifier.testTag("insert_image_block_button"),
        )
        FilterChip(
          selected = false,
          onClick = onAppendFormula,
          leadingIcon = { Icon(Icons.Rounded.Functions, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(localized(LocalizedText("+ فرمول", "+ Formula"))) },
          modifier = Modifier.testTag("insert_formula_block_button"),
        )
        FilterChip(
          selected = false,
          onClick = onAppendCallout,
          leadingIcon = { Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(localized(LocalizedText("+ کادر نکته", "+ Callout"))) },
          modifier = Modifier.testTag("insert_callout_block_button"),
        )
        FilterChip(
          selected = false,
          onClick = onAppendDatePageStamp,
          leadingIcon = { Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(localized(LocalizedText("+ تاریخ/صفحه", "+ Date/Page"))) },
          modifier = Modifier.testTag("insert_stamp_block_button"),
        )
      }
    }

    // 4. Blocks Canvas
    var numberedCounter = 0
    uiState.draftBlocks.forEachIndexed { idx, block ->
      val numForBlock = if (block is NoteBlock.TextBlock && block.listStyle == NoteListStyle.NUMBERED) {
        numberedCounter += 1
        numberedCounter
      } else {
        numberedCounter = 0
        null
      }

      NoteBlockCard(
        block = block,
        indexInPage = idx,
        numberedIndex = numForBlock,
        isSelected = block.id == uiState.selectedBlockId,
        searchQuery = uiState.editorSearchQuery,
        onSelect = { onSelectBlock(block.id) },
        onUpdate = { updatedBlock ->
          val next = uiState.draftBlocks.toMutableList()
          next[idx] = updatedBlock
          onUpdateBlocks(next)
        },
        onMoveUp = { onMoveBlock(block.id, -1) },
        onMoveDown = { onMoveBlock(block.id, 1) },
        onDelete = { onDeleteBlock(block.id) },
      )
    }
  }

  if (showNewPageDialog) {
    PageTitleDialog(
      title = LocalizedText("افزودن صفحه جدید", "Add New Page"),
      initialTitle = "صفحه ${uiState.openNotebookPages.size + 1}",
      onDismiss = { showNewPageDialog = false },
      onConfirm = { name ->
        onCreatePage(name)
        showNewPageDialog = false
      },
    )
  }

  renamingPage?.let { target ->
    PageTitleDialog(
      title = LocalizedText("تغییر نام صفحه", "Rename Page"),
      initialTitle = target.title,
      onDismiss = { renamingPage = null },
      onConfirm = { newTitle ->
        onRenamePage(target.id, newTitle)
        renamingPage = null
      },
    )
  }

  if (showPdfOptionsDialog) {
    var selectedSize by remember { mutableStateOf(PdfPageSize.A4) }
    var selectedOrientation by remember { mutableStateOf(PdfOrientation.PORTRAIT) }
    AlertDialog(
      onDismissRequest = { showPdfOptionsDialog = false },
      title = { Text(localized(LocalizedText("تنظیمات خروجی PDF", "PDF Export Settings"))) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(localized(LocalizedText("اندازه صفحه", "Page Size")), style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PdfPageSize.entries.forEach { size ->
              FilterChip(
                selected = selectedSize == size,
                onClick = { selectedSize = size },
                label = { Text(size.name) },
              )
            }
          }
          Text(localized(LocalizedText("جهت صفحه", "Orientation")), style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PdfOrientation.entries.forEach { orientation ->
              FilterChip(
                selected = selectedOrientation == orientation,
                onClick = { selectedOrientation = orientation },
                label = { Text(localized(orientation.label)) },
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showPdfOptionsDialog = false
            onRequestExport(
              ExportFormat.PDF,
              PdfExportOptions(pageSize = selectedSize, orientation = selectedOrientation),
            )
          },
          modifier = Modifier.testTag("notes_confirm_pdf_export_button"),
        ) {
          Text(localized(LocalizedText("تولید PDF", "Generate PDF")))
        }
      },
      dismissButton = {
        TextButton(onClick = { showPdfOptionsDialog = false }) {
          Text(localized(LocalizedText("انصراف", "Cancel")))
        }
      },
    )
  }

  uiState.exportNotice?.let { notice ->
    val exportedPath = uiState.exportedPdfPath
    val isDocx = exportedPath?.endsWith(".docx", ignoreCase = true) == true
    AlertDialog(
      onDismissRequest = onDismissExportNotice,
      title = {
        Text(
          localized(
            when {
              exportedPath != null && isDocx -> LocalizedText("خروجی DOCX آماده شد", "DOCX Export Ready")
              exportedPath != null -> LocalizedText("خروجی PDF آماده شد", "PDF Export Ready")
              else -> LocalizedText("وضعیت خروجی", "Export Status")
            },
          ),
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(localized(notice))
          if (exportedPath != null) {
            val file = File(exportedPath)
            Text(
              text = file.name,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (!isDocx) {
                FilterChip(
                  selected = false,
                  onClick = {
                    onDismissExportNotice()
                    onOpenPdfInViewer(exportedPath)
                  },
                  label = { Text(localized(LocalizedText("مشاهده در برنامه", "Open Viewer"))) },
                )
              }
              FilterChip(
                selected = false,
                onClick = {
                  val base = uiState.openNotebook?.title ?: "notebook"
                  if (isDocx) {
                    saveDocxCopyLauncher.launch("$base.docx")
                  } else {
                    savePdfCopyLauncher.launch("$base.pdf")
                  }
                },
                label = { Text(localized(LocalizedText("ذخیره کپی (SAF)", "Save Copy (SAF)"))) },
              )
              FilterChip(
                selected = false,
                onClick = {
                  onBuildExportShareIntent(exportedPath)?.let { intent ->
                    runCatching { context.startActivity(intent) }
                  }
                },
                label = { Text(localized(LocalizedText("اشتراک", "Share"))) },
              )
              if (!isDocx) {
                FilterChip(
                  selected = false,
                  onClick = {
                    PdfPrintHelper.printPdfFile(context, file, uiState.openNotebook?.title ?: file.nameWithoutExtension)
                  },
                  label = { Text(localized(LocalizedText("چاپ", "Print"))) },
                )
              }
            }
          }
        }
      },
      confirmButton = {
        Button(onClick = onDismissExportNotice) {
          Text(localized(LocalizedText("بستن", "Done")))
        }
      },
    )
  }
}

@Composable
private fun PageTitleDialog(
  title: LocalizedText,
  initialTitle: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var text by remember { mutableStateOf(initialTitle) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(localized(title)) },
    text = {
      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(localized(LocalizedText("عنوان صفحه", "Page Title"))) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("page_title_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(text.trim()) },
        modifier = Modifier.testTag("confirm_page_title_button"),
      ) {
        Text(localized(LocalizedText("تأیید", "Confirm")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}

package red.line.studentsuite.feature.spreadsheet.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.SpreadsheetCellDataType
import red.line.studentsuite.core.export.xlsx.SpreadsheetFormulaEvaluator
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetTemplateKind
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetWorkbook

private val CellBgPalette = listOf(0L, 0xFFE0E7FFL, 0xFFD1FAE5L, 0xFFFEF3C7L, 0xFFFCE7F3L)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpreadsheetScreen(
  uiState: SpreadsheetUiState,
  viewModel: SpreadsheetViewModel? = null,
  modifier: Modifier = Modifier,
) {
  val workbook = uiState.activeWorkbook
  val sheet = uiState.activeSheet
  if (workbook == null || sheet == null || viewModel == null) {
    SpreadsheetLibraryView(uiState = uiState, viewModel = viewModel, modifier = modifier)
    return
  }

  val context = LocalContext.current
  var showSortFilterDialog by remember { mutableStateOf(false) }
  var showChartBuilder by remember { mutableStateOf(false) }
  var showMergeSizeDialog by remember { mutableStateOf(false) }
  var showRenameSheetDialog by remember { mutableStateOf(false) }
  var showSearchRow by remember { mutableStateOf(false) }

  BackHandler { viewModel.closeEditor() }

  val saveXlsxLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(ExportFormat.XLSX.mimeType),
  ) { uri: Uri? ->
    if (uri != null) viewModel.copyExportedToUri(uri)
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 12.dp, vertical = 8.dp)
      .testTag("spreadsheet_editor_screen"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (uiState.isExporting) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    // Top bar: Back, Title, Export XLSX
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      IconButton(onClick = viewModel::closeEditor, modifier = Modifier.testTag("sheet_back_button")) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = localized(LocalizedText("بازگشت", "Back")))
      }
      OutlinedTextField(
        value = workbook.title,
        onValueChange = viewModel::setWorkbookTitle,
        singleLine = true,
        label = { Text(localized(LocalizedText("نام کاربرگ", "Workbook Title"))) },
        modifier = Modifier
          .weight(1f)
          .testTag("sheet_workbook_title_input"),
      )
      IconButton(onClick = { showSearchRow = !showSearchRow }) {
        Icon(Icons.Rounded.Search, contentDescription = localized(LocalizedText("جست‌وجو", "Search")))
      }
      Button(
        onClick = viewModel::exportXlsx,
        enabled = !uiState.isExporting,
        modifier = Modifier.testTag("sheet_export_xlsx_button"),
      ) {
        Text("XLSX")
      }
    }

    if (showSearchRow) {
      OutlinedTextField(
        value = uiState.searchQuery,
        onValueChange = viewModel::searchAndJump,
        label = { Text(localized(LocalizedText("جست‌وجو در سلول‌ها (${uiState.searchMatches.size} نتیجه)", "Search cells (${uiState.searchMatches.size})"))) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    uiState.errorMessage?.let { err ->
      StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(localized(err), color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
          TextButton(onClick = viewModel::clearMessages) { Text(localized(LocalizedText("بستن", "Dismiss"))) }
        }
      }
    }

    uiState.statusMessage?.let { msg ->
      StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(localized(msg), color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            TextButton(onClick = viewModel::clearMessages) { Text(localized(LocalizedText("بستن", "Dismiss"))) }
          }
          if (uiState.exportedXlsxPath != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(onClick = { saveXlsxLauncher.launch("${workbook.title.ifBlank { "workbook" }}.xlsx") }) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(localized(LocalizedText("ذخیره با SAF", "Save Copy")))
              }
              OutlinedButton(onClick = { viewModel.buildShareIntent()?.let { runCatching { context.startActivity(it) } } }) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(localized(LocalizedText("اشتراک", "Share")))
              }
            }
          }
        }
      }
    }

    // Sheet Tabs Strip
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      workbook.sheets.forEachIndexed { idx, s ->
        FilterChip(
          selected = idx == uiState.activeSheetIndex,
          onClick = { viewModel.selectSheet(idx) },
          label = { Text(s.name) },
          modifier = Modifier.testTag("sheet_tab_$idx"),
        )
      }
      FilterChip(
        selected = false,
        onClick = viewModel::addSheet,
        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text(localized(LocalizedText("برگه+", "Sheet+"))) },
        modifier = Modifier.testTag("sheet_add_tab_button"),
      )
      TextButton(onClick = { showRenameSheetDialog = true }) {
        Text(localized(LocalizedText("تغییر نام", "Rename")))
      }
      TextButton(onClick = viewModel::duplicateActiveSheet) {
        Text(localized(LocalizedText("کپی برگه", "Dup")))
      }
      if (workbook.sheets.size > 1) {
        TextButton(onClick = viewModel::deleteActiveSheet) {
          Text(localized(LocalizedText("حذف برگه", "Del")), color = MaterialTheme.colorScheme.error)
        }
      }
    }

    // Formula Bar
    val cellRef = SpreadsheetFormulaEvaluator.formatCellRef(uiState.selectedRow, uiState.selectedCol)
    val evalDisplay = uiState.evaluatedMap[uiState.selectedRow to uiState.selectedCol]?.displayText.orEmpty()
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = cellRef,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.width(44.dp),
      )
      OutlinedTextField(
        value = uiState.formulaInput,
        onValueChange = viewModel::onFormulaInputChanged,
        label = {
          Text(
            if (uiState.formulaInput.startsWith("=") && evalDisplay.isNotEmpty()) "fx → $evalDisplay"
            else localized(LocalizedText("مقدار یا فرمول (=SUM...)", "Value or formula (=SUM...)")),
          )
        },
        singleLine = true,
        modifier = Modifier
          .weight(1f)
          .testTag("sheet_formula_input"),
      )
      IconButton(
        onClick = { viewModel.commitFormulaInput() },
        modifier = Modifier.testTag("sheet_commit_cell_button"),
      ) {
        Icon(Icons.Rounded.Check, contentDescription = localized(LocalizedText("ثبت سلول", "Apply Cell")))
      }
    }

    // Toolbar: formatting, types, row/col ops, sort/filter, chart, merge/size
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val selectedCell = uiState.selectedCell
      FilterChip(
        selected = selectedCell?.bold == true,
        onClick = viewModel::toggleSelectedCellBold,
        label = { Icon(Icons.Rounded.FormatBold, contentDescription = "Bold", modifier = Modifier.size(16.dp)) },
      )
      FilterChip(
        selected = selectedCell?.italic == true,
        onClick = viewModel::toggleSelectedCellItalic,
        label = { Icon(Icons.Rounded.FormatItalic, contentDescription = "Italic", modifier = Modifier.size(16.dp)) },
      )
      CellBgPalette.forEach { hex ->
        Box(
          modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (hex == 0L) MaterialTheme.colorScheme.surface else Color(hex))
            .border(1.dp, if (selectedCell?.backgroundColorHex == hex) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
            .clickable { viewModel.setSelectedCellBgColor(hex) },
        )
      }
      FilterChip(
        selected = selectedCell?.locked == true,
        onClick = viewModel::toggleSelectedCellLocked,
        label = { Icon(Icons.Rounded.Lock, contentDescription = "Lock cell", modifier = Modifier.size(16.dp)) },
      )
      FilterChip(
        selected = sheet.isProtected,
        onClick = viewModel::toggleSheetProtected,
        label = { Text(localized(LocalizedText(if (sheet.isProtected) "قفل برگه: روشن" else "قفل برگه", if (sheet.isProtected) "Protected" else "Protect"))) },
      )
      FilterChip(
        selected = sheet.isRtl,
        onClick = viewModel::toggleSheetRtl,
        label = { Text(if (sheet.isRtl) "RTL" else "LTR") },
      )
      FilterChip(
        selected = false,
        onClick = viewModel::addRowAtEnd,
        label = { Text(localized(LocalizedText("+ ردیف", "+ Row"))) },
        modifier = Modifier.testTag("sheet_add_row_button"),
      )
      FilterChip(
        selected = false,
        onClick = viewModel::addColumnAtEnd,
        label = { Text(localized(LocalizedText("+ ستون", "+ Col"))) },
        modifier = Modifier.testTag("sheet_add_col_button"),
      )
      FilterChip(
        selected = false,
        onClick = viewModel::deleteSelectedRow,
        label = { Text(localized(LocalizedText("- ردیف", "- Row"))) },
      )
      FilterChip(
        selected = false,
        onClick = { showSortFilterDialog = true },
        leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text(localized(LocalizedText("مرتب/فیلتر", "Sort/Filter"))) },
      )
      FilterChip(
        selected = false,
        onClick = { showMergeSizeDialog = true },
        leadingIcon = { Icon(Icons.Rounded.ViewColumn, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text(localized(LocalizedText("ادغام/اندازه", "Merge/Size"))) },
      )
      FilterChip(
        selected = false,
        onClick = { showChartBuilder = true },
        leadingIcon = { Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text(localized(LocalizedText("+ نمودار", "+ Chart"))) },
      )
      SpreadsheetCellDataType.entries.forEach { dtype ->
        FilterChip(
          selected = selectedCell?.dataType == dtype,
          onClick = { viewModel.setSelectedCellType(dtype) },
          label = { Text(dtype.name) },
        )
      }
    }

    // Virtualized Grid
    VirtualizedSpreadsheetGrid(
      sheet = sheet,
      visibleRows = uiState.visibleRowIndices,
      selectedRow = uiState.selectedRow,
      selectedCol = uiState.selectedCol,
      evaluatedMap = uiState.evaluatedMap,
      searchMatches = uiState.searchMatches,
      onSelectCell = viewModel::selectCell,
      modifier = Modifier.weight(1f),
    )

    if (sheet.charts.isNotEmpty()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        sheet.charts.forEach { chart ->
          Box(modifier = Modifier.width(290.dp)) {
            SheetChartPreviewCard(
              chart = chart,
              sheet = sheet,
              evalMap = uiState.evaluatedMap,
              onDelete = { viewModel.removeChart(chart.id) },
            )
          }
        }
      }
    }
  }

  if (showSortFilterDialog) {
    SortFilterDialog(
      colName = SpreadsheetFormulaEvaluator.colIndexToName(uiState.selectedCol),
      currentMode = uiState.filterMode,
      currentQuery = uiState.filterQuery,
      onSortAsc = { keepHeader -> viewModel.sortBySelectedColumn(ascending = true, keepHeaderRow = keepHeader) },
      onSortDesc = { keepHeader -> viewModel.sortBySelectedColumn(ascending = false, keepHeaderRow = keepHeader) },
      onApplyFilter = viewModel::applyFilter,
      onClearFilter = viewModel::clearFilter,
      onDismiss = { showSortFilterDialog = false },
    )
  }

  if (showChartBuilder) {
    ChartBuilderDialog(
      onAddChart = viewModel::addChart,
      onDismiss = { showChartBuilder = false },
    )
  }

  if (showMergeSizeDialog) {
    val curW = sheet.columnWidthsChars[uiState.selectedCol] ?: 13.0
    val curH = sheet.rowHeightsPt[uiState.selectedRow] ?: 26.0
    MergeAndSizeDialog(
      selectedColName = SpreadsheetFormulaEvaluator.colIndexToName(uiState.selectedCol),
      selectedRowOneBased = uiState.selectedRow + 1,
      initialWidthChars = curW,
      initialHeightPt = curH,
      onMergeRange = viewModel::mergeRange,
      onClearMerge = viewModel::clearMergesOnSelectedCell,
      onUpdateSize = { w, h ->
        viewModel.setActiveColumnWidth(w)
        viewModel.setActiveRowHeight(h)
      },
      onDismiss = { showMergeSizeDialog = false },
    )
  }

  if (showRenameSheetDialog) {
    var name by remember { mutableStateOf(sheet.name) }
    AlertDialog(
      onDismissRequest = { showRenameSheetDialog = false },
      title = { Text(localized(LocalizedText("تغییر نام برگه", "Rename Sheet"))) },
      text = {
        OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
      },
      confirmButton = {
        Button(onClick = { viewModel.renameActiveSheet(name); showRenameSheetDialog = false }) {
          Text(localized(LocalizedText("تأیید", "Confirm")))
        }
      },
      dismissButton = {
        TextButton(onClick = { showRenameSheetDialog = false }) {
          Text(localized(LocalizedText("انصراف", "Cancel")))
        }
      },
    )
  }
}

@Composable
private fun SpreadsheetLibraryView(
  uiState: SpreadsheetUiState,
  viewModel: SpreadsheetViewModel?,
  modifier: Modifier = Modifier,
) {
  var showTemplateDialog by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("spreadsheet_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 840.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        SectionHeader(
          title = LocalizedText("اکسل و کاربرگ محاسباتی", "Spreadsheets & Formulas"),
          subtitle = LocalizedText(
            "محاسبات فرمول، مرتب‌سازی، فیلتر، نمودار و خروجی واقعی XLSX",
            "Live formulas, sorting, filtering, charts & real XLSX workbook export",
          ),
        )
      }
      if (viewModel != null) {
        item {
          Button(
            onClick = { showTemplateDialog = true },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("sheet_new_workbook_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(localized(LocalizedText("کاربرگ جدید", "New Workbook")))
          }
        }
      }
      if (uiState.workbooks.isEmpty()) {
        item {
          EmptyStatePanel(
            icon = Icons.Rounded.TableChart,
            title = LocalizedText("هنوز کاربرگی ساخته نشده است", "No Workbooks Yet"),
            description = LocalizedText(
              "از کاربرگ خالی یا قالب کارنامه معدل و بودجه دانشجویی شروع کنید و فایل XLSX واقعی خروجی بگیرید.",
              "Create a blank sheet or academic gradebook/budget template and export real Excel (.xlsx) files.",
            ),
          )
        }
      } else {
        items(uiState.workbooks, key = { it.id }) { wb: SpreadsheetWorkbook ->
          StudentSuiteCard(
            modifier = Modifier
              .fillMaxWidth()
              .clickable(enabled = viewModel != null) { viewModel?.openWorkbook(wb) }
              .testTag("sheet_workbook_card_${wb.id}"),
          ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(wb.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                  text = "${wb.sheets.size} ${localized(LocalizedText("برگه", "sheets"))}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (viewModel != null) {
                IconButton(onClick = { viewModel.duplicateWorkbook(wb.id) }) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = localized(LocalizedText("کپی", "Duplicate")))
                }
                IconButton(onClick = { viewModel.deleteWorkbook(wb.id) }) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = localized(LocalizedText("حذف", "Delete")), tint = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showTemplateDialog && viewModel != null) {
    AlertDialog(
      onDismissRequest = { showTemplateDialog = false },
      title = { Text(localized(LocalizedText("انتخاب قالب کاربرگ", "Choose Workbook Template"))) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          SpreadsheetTemplateKind.entries.forEach { kind ->
            OutlinedButton(
              onClick = {
                showTemplateDialog = false
                viewModel.createWorkbook(kind)
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("sheet_template_${kind.name.lowercase()}"),
            ) {
              Text(localized(kind.label))
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showTemplateDialog = false }) {
          Text(localized(LocalizedText("انصراف", "Cancel")))
        }
      },
    )
  }
}

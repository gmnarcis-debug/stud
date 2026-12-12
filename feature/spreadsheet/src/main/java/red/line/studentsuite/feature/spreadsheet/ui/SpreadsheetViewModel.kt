package red.line.studentsuite.feature.spreadsheet.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.SpreadsheetCellDataType
import red.line.studentsuite.core.export.xlsx.EvalSheetInput
import red.line.studentsuite.core.export.xlsx.FormulaEvaluationResult
import red.line.studentsuite.core.export.xlsx.SpreadsheetFormulaEvaluator
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetCapabilities
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetCell
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetChartSpec
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetFilterMode
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetMerge
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetRepository
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetSheet
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetTemplateKind
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetWorkbook
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetTemplates

data class SpreadsheetUiState(
  val capabilities: SpreadsheetCapabilities,
  val workbooks: List<SpreadsheetWorkbook> = emptyList(),
  val activeWorkbook: SpreadsheetWorkbook? = null,
  val activeSheetIndex: Int = 0,
  val selectedRow: Int = 0,
  val selectedCol: Int = 0,
  val formulaInput: String = "",
  val evaluatedMap: Map<Pair<Int, Int>, FormulaEvaluationResult> = emptyMap(),
  val filterMode: SpreadsheetFilterMode = SpreadsheetFilterMode.NONE,
  val filterQuery: String = "",
  val filterColumn: Int = 0,
  val searchQuery: String = "",
  val searchMatches: List<Pair<Int, Int>> = emptyList(),
  val isExporting: Boolean = false,
  val exportedXlsxPath: String? = null,
  val statusMessage: LocalizedText? = null,
  val errorMessage: LocalizedText? = null,
) {
  val activeSheet: SpreadsheetSheet?
    get() = activeWorkbook?.sheets?.getOrNull(activeSheetIndex)

  val selectedCell: SpreadsheetCell?
    get() = activeSheet?.cellAt(selectedRow, selectedCol)

  val visibleRowIndices: List<Int>
    get() {
      val sheet = activeSheet ?: return emptyList()
      if (filterMode == SpreadsheetFilterMode.NONE || filterQuery.isBlank()) {
        return (0 until sheet.rowCount).toList()
      }
      val qNormalized = SpreadsheetFormulaEvaluator.normalizeDigits(filterQuery.trim())
      val qNum = qNormalized.toDoubleOrNull()
      return (0 until sheet.rowCount).filter { r ->
        if (r == 0) return@filter true // Always keep header row visible
        val eval = evaluatedMap[r to filterColumn]
        val text = eval?.displayText ?: sheet.cellAt(r, filterColumn)?.rawInput.orEmpty()
        val num = eval?.numericValue
        when (filterMode) {
          SpreadsheetFilterMode.NONE -> true
          SpreadsheetFilterMode.CONTAINS -> text.contains(filterQuery.trim(), ignoreCase = true)
          SpreadsheetFilterMode.GREATER_THAN -> qNum != null && num != null && num > qNum
          SpreadsheetFilterMode.LESS_THAN -> qNum != null && num != null && num < qNum
          SpreadsheetFilterMode.EQUALS -> {
            if (qNum != null && num != null) abs(num - qNum) < 1e-9
            else text.equals(filterQuery.trim(), ignoreCase = true)
          }
        }
      }
    }
}

class SpreadsheetViewModel(
  private val repository: SpreadsheetRepository,
) : ViewModel() {

  private val evaluator = SpreadsheetFormulaEvaluator()

  private val _uiState = MutableStateFlow(
    SpreadsheetUiState(capabilities = repository.getCapabilities()),
  )
  val uiState: StateFlow<SpreadsheetUiState> = _uiState.asStateFlow()

  private var autoSaveJob: Job? = null

  init {
    refreshWorkbooks()
  }

  fun refreshWorkbooks() {
    viewModelScope.launch {
      val list = repository.loadWorkbooks()
      _uiState.update { it.copy(workbooks = list) }
    }
  }

  fun createWorkbook(kind: SpreadsheetTemplateKind) {
    val wb = SpreadsheetTemplates.createWorkbook(kind)
    viewModelScope.launch {
      val saved = repository.saveWorkbook(wb)
      openWorkbook(saved)
      refreshWorkbooks()
    }
  }

  fun openWorkbook(workbook: SpreadsheetWorkbook) {
    val sheet = workbook.sheets.firstOrNull()
    val evalMap = if (sheet != null) evaluateWorkbookSheet(workbook, 0) else emptyMap()
    val firstCell = sheet?.cellAt(0, 0)
    _uiState.update {
      it.copy(
        activeWorkbook = workbook,
        activeSheetIndex = 0,
        selectedRow = 0,
        selectedCol = 0,
        formulaInput = firstCell?.rawInput.orEmpty(),
        evaluatedMap = evalMap,
        filterMode = SpreadsheetFilterMode.NONE,
        filterQuery = "",
        searchMatches = emptyList(),
        exportedXlsxPath = null,
        statusMessage = null,
        errorMessage = null,
      )
    }
  }

  fun closeEditor() {
    flushAutoSaveNow()
    _uiState.update {
      it.copy(activeWorkbook = null, evaluatedMap = emptyMap(), exportedXlsxPath = null)
    }
    refreshWorkbooks()
  }

  fun duplicateWorkbook(id: String) {
    viewModelScope.launch {
      repository.duplicateWorkbook(id)
      refreshWorkbooks()
    }
  }

  fun deleteWorkbook(id: String) {
    viewModelScope.launch {
      repository.deleteWorkbook(id)
      if (_uiState.value.activeWorkbook?.id == id) {
        _uiState.update { it.copy(activeWorkbook = null) }
      }
      refreshWorkbooks()
    }
  }

  fun setWorkbookTitle(title: String) = updateWorkbook { it.copy(title = title) }

  fun selectSheet(index: Int) {
    val wb = _uiState.value.activeWorkbook ?: return
    val idx = index.coerceIn(0, (wb.sheets.size - 1).coerceAtLeast(0))
    val sheet = wb.sheets.getOrNull(idx)
    val evalMap = if (sheet != null) evaluateWorkbookSheet(wb, idx) else emptyMap()
    _uiState.update {
      it.copy(
        activeSheetIndex = idx,
        selectedRow = 0,
        selectedCol = 0,
        formulaInput = sheet?.cellAt(0, 0)?.rawInput.orEmpty(),
        evaluatedMap = evalMap,
        filterMode = SpreadsheetFilterMode.NONE,
        filterQuery = "",
      )
    }
  }

  fun addSheet() {
    val wb = _uiState.value.activeWorkbook ?: return
    val newSheet = SpreadsheetSheet(name = "برگه ${wb.sheets.size + 1}", isRtl = true)
    val nextSheets = wb.sheets + newSheet
    updateWorkbook(nextSheetIdx = nextSheets.lastIndex) { it.copy(sheets = nextSheets) }
  }

  fun renameActiveSheet(newName: String) {
    if (newName.isBlank()) return
    updateActiveSheet { it.copy(name = newName.trim().take(28)) }
  }

  fun duplicateActiveSheet() {
    val state = _uiState.value
    val wb = state.activeWorkbook ?: return
    val sheet = state.activeSheet ?: return
    val copy = sheet.copy(id = UUID.randomUUID().toString(), name = "${sheet.name.take(22)}_کپی")
    val list = wb.sheets.toMutableList()
    val pos = (state.activeSheetIndex + 1).coerceIn(0, list.size)
    list.add(pos, copy)
    updateWorkbook(nextSheetIdx = pos) { it.copy(sheets = list) }
  }

  fun moveActiveSheet(delta: Int) {
    val state = _uiState.value
    val wb = state.activeWorkbook ?: return
    val cur = state.activeSheetIndex
    val target = cur + delta
    if (cur !in wb.sheets.indices || target !in wb.sheets.indices) return
    val list = wb.sheets.toMutableList()
    val s = list.removeAt(cur)
    list.add(target, s)
    updateWorkbook(nextSheetIdx = target) { it.copy(sheets = list) }
  }

  fun deleteActiveSheet() {
    val state = _uiState.value
    val wb = state.activeWorkbook ?: return
    if (wb.sheets.size <= 1) return
    val list = wb.sheets.toMutableList()
    list.removeAt(state.activeSheetIndex)
    val nextIdx = state.activeSheetIndex.coerceIn(0, list.lastIndex)
    updateWorkbook(nextSheetIdx = nextIdx) { it.copy(sheets = list) }
  }

  fun toggleSheetRtl() = updateActiveSheet { it.copy(isRtl = !it.isRtl) }
  fun toggleSheetProtected() = updateActiveSheet { it.copy(isProtected = !it.isProtected) }

  fun selectCell(row: Int, col: Int) {
    val sheet = _uiState.value.activeSheet ?: return
    val r = row.coerceIn(0, sheet.rowCount - 1)
    val c = col.coerceIn(0, sheet.colCount - 1)
    val existing = sheet.cellAt(r, c)
    _uiState.update {
      it.copy(
        selectedRow = r,
        selectedCol = c,
        formulaInput = existing?.rawInput.orEmpty(),
      )
    }
  }

  fun onFormulaInputChanged(text: String) {
    _uiState.update { it.copy(formulaInput = text) }
  }

  fun commitFormulaInput(explicitType: SpreadsheetCellDataType? = null) {
    val state = _uiState.value
    val sheet = state.activeSheet ?: return
    val r = state.selectedRow
    val c = state.selectedCol
    val existing = sheet.cellAt(r, c)
    if (sheet.isProtected && existing?.locked == true) {
      _uiState.update {
        it.copy(errorMessage = LocalizedText("این سلول در حالت محافظت قفل شده است.", "This cell is locked by sheet protection."))
      }
      return
    }
    val raw = state.formulaInput
    val resolvedType = explicitType ?: inferCellDataType(raw, existing?.dataType)
    val nextCells = sheet.cells.toMutableMap()
    if (raw.isEmpty() && existing == null) {
      return
    } else if (raw.isEmpty() && existing != null && !existing.bold && !existing.italic && existing.backgroundColorHex == 0L && !existing.locked) {
      nextCells.remove(SpreadsheetSheet.cellKey(r, c))
    } else {
      val updated = (existing ?: SpreadsheetCell(row = r, col = c)).copy(
        dataType = resolvedType,
        rawInput = raw,
      )
      nextCells[SpreadsheetSheet.cellKey(r, c)] = updated
    }
    updateActiveSheet { it.copy(cells = nextCells) }
  }

  fun setSelectedCellType(type: SpreadsheetCellDataType) {
    val state = _uiState.value
    val sheet = state.activeSheet ?: return
    val existing = sheet.cellAt(state.selectedRow, state.selectedCol)
      ?: SpreadsheetCell(row = state.selectedRow, col = state.selectedCol, rawInput = state.formulaInput)
    if (sheet.isProtected && existing.locked) return
    val nextCells = sheet.cells.toMutableMap()
    nextCells[SpreadsheetSheet.cellKey(state.selectedRow, state.selectedCol)] = existing.copy(dataType = type)
    updateActiveSheet { it.copy(cells = nextCells) }
  }

  fun toggleSelectedCellBold() = updateSelectedCellStyle { it.copy(bold = !it.bold) }
  fun toggleSelectedCellItalic() = updateSelectedCellStyle { it.copy(italic = !it.italic) }
  fun setSelectedCellAlignment(align: PdfTextAlignmentHint) = updateSelectedCellStyle { it.copy(alignment = align) }
  fun setSelectedCellBgColor(hex: Long) = updateSelectedCellStyle { it.copy(backgroundColorHex = hex) }
  fun toggleSelectedCellLocked() = updateSelectedCellStyle(bypassLock = true) { it.copy(locked = !it.locked) }

  private fun updateSelectedCellStyle(
    bypassLock: Boolean = false,
    transform: (SpreadsheetCell) -> SpreadsheetCell,
  ) {
    val state = _uiState.value
    val sheet = state.activeSheet ?: return
    val r = state.selectedRow
    val c = state.selectedCol
    val existing = sheet.cellAt(r, c) ?: SpreadsheetCell(row = r, col = c, rawInput = state.formulaInput)
    if (!bypassLock && sheet.isProtected && existing.locked) {
      _uiState.update {
        it.copy(errorMessage = LocalizedText("سلول قفل شده است.", "Cell is locked."))
      }
      return
    }
    val nextCells = sheet.cells.toMutableMap()
    nextCells[SpreadsheetSheet.cellKey(r, c)] = transform(existing)
    updateActiveSheet { it.copy(cells = nextCells) }
  }

  fun addRowAtEnd() = updateActiveSheet { it.copy(rowCount = (it.rowCount + 1).coerceAtMost(500)) }
  fun addColumnAtEnd() = updateActiveSheet { it.copy(colCount = (it.colCount + 1).coerceAtMost(52)) }

  fun insertRowBeforeSelected() {
    val state = _uiState.value
    val atRow = state.selectedRow
    updateActiveSheet { sheet ->
      val shifted = HashMap<String, SpreadsheetCell>(sheet.cells.size)
      sheet.cells.values.forEach { cell ->
        val newR = if (cell.row >= atRow) cell.row + 1 else cell.row
        val shiftedRaw = SpreadsheetFormulaEvaluator.shiftFormulaReferences(cell.rawInput, deltaRow = 1, deltaCol = 0, fromRow = atRow, fromCol = Int.MAX_VALUE)
        shifted[SpreadsheetSheet.cellKey(newR, cell.col)] = cell.copy(row = newR, rawInput = shiftedRaw)
      }
      val shiftedHeights = sheet.rowHeightsPt.mapKeys { (r, _) -> if (r >= atRow) r + 1 else r }
      sheet.copy(
        rowCount = (sheet.rowCount + 1).coerceAtMost(500),
        cells = shifted,
        rowHeightsPt = shiftedHeights,
      )
    }
  }

  fun deleteSelectedRow() {
    val state = _uiState.value
    val targetRow = state.selectedRow
    updateActiveSheet { sheet ->
      if (sheet.rowCount <= 1) return@updateActiveSheet sheet
      val shifted = HashMap<String, SpreadsheetCell>(sheet.cells.size)
      sheet.cells.values.forEach { cell ->
        if (cell.row < targetRow) {
          shifted[SpreadsheetSheet.cellKey(cell.row, cell.col)] = cell
        } else if (cell.row > targetRow) {
          val newR = cell.row - 1
          val shiftedRaw = SpreadsheetFormulaEvaluator.shiftFormulaReferences(cell.rawInput, deltaRow = -1, deltaCol = 0, fromRow = targetRow + 1, fromCol = Int.MAX_VALUE)
          shifted[SpreadsheetSheet.cellKey(newR, cell.col)] = cell.copy(row = newR, rawInput = shiftedRaw)
        }
      }
      sheet.copy(rowCount = sheet.rowCount - 1, cells = shifted)
    }
    _uiState.update { it.copy(selectedRow = it.selectedRow.coerceAtMost((it.activeSheet?.rowCount ?: 1) - 1)) }
  }

  fun deleteSelectedColumn() {
    val state = _uiState.value
    val targetCol = state.selectedCol
    updateActiveSheet { sheet ->
      if (sheet.colCount <= 1) return@updateActiveSheet sheet
      val shifted = HashMap<String, SpreadsheetCell>(sheet.cells.size)
      sheet.cells.values.forEach { cell ->
        if (cell.col < targetCol) {
          shifted[SpreadsheetSheet.cellKey(cell.row, cell.col)] = cell
        } else if (cell.col > targetCol) {
          val newC = cell.col - 1
          val shiftedRaw = SpreadsheetFormulaEvaluator.shiftFormulaReferences(cell.rawInput, deltaRow = 0, deltaCol = -1, fromRow = Int.MAX_VALUE, fromCol = targetCol + 1)
          shifted[SpreadsheetSheet.cellKey(cell.row, newC)] = cell.copy(col = newC, rawInput = shiftedRaw)
        }
      }
      sheet.copy(colCount = sheet.colCount - 1, cells = shifted)
    }
    _uiState.update { it.copy(selectedCol = it.selectedCol.coerceAtMost((it.activeSheet?.colCount ?: 1) - 1)) }
  }

  fun setActiveColumnWidth(chars: Double) {
    val col = _uiState.value.selectedCol
    updateActiveSheet { sheet ->
      val next = sheet.columnWidthsChars.toMutableMap()
      next[col] = chars.coerceIn(6.0, 50.0)
      sheet.copy(columnWidthsChars = next)
    }
  }

  fun setActiveRowHeight(pt: Double) {
    val row = _uiState.value.selectedRow
    updateActiveSheet { sheet ->
      val next = sheet.rowHeightsPt.toMutableMap()
      next[row] = pt.coerceIn(16.0, 96.0)
      sheet.copy(rowHeightsPt = next)
    }
  }

  fun mergeRange(rangeSpec: String) {
    val parts = rangeSpec.trim().split(":")
    if (parts.size != 2) {
      _uiState.update { it.copy(errorMessage = LocalizedText("فرمت محدوده باید مثل A1:C1 باشد.", "Use range format like A1:C1.")) }
      return
    }
    val start = SpreadsheetFormulaEvaluator.parseCellRef(parts[0])
    val end = SpreadsheetFormulaEvaluator.parseCellRef(parts[1])
    if (start == null || end == null) {
      _uiState.update { it.copy(errorMessage = LocalizedText("آدرس محدوده معتبر نیست.", "Invalid cell range.")) }
      return
    }
    val merge = SpreadsheetMerge(
      startRow = minOf(start.first, end.first),
      startCol = minOf(start.second, end.second),
      endRow = maxOf(start.first, end.first),
      endCol = maxOf(start.second, end.second),
    )
    updateActiveSheet { sheet ->
      sheet.copy(mergedRanges = sheet.mergedRanges + merge)
    }
  }

  fun clearMergesOnSelectedCell() {
    val r = _uiState.value.selectedRow
    val c = _uiState.value.selectedCol
    updateActiveSheet { sheet ->
      sheet.copy(
        mergedRanges = sheet.mergedRanges.filterNot { r in it.startRow..it.endRow && c in it.startCol..it.endCol },
      )
    }
  }

  fun sortBySelectedColumn(ascending: Boolean, keepHeaderRow: Boolean = true) {
    val state = _uiState.value
    val sheet = state.activeSheet ?: return
    val col = state.selectedCol
    val evalMap = state.evaluatedMap
    val startRow = if (keepHeaderRow && sheet.rowCount > 1) 1 else 0
    val usedMaxRow = maxOf(
      startRow,
      sheet.cells.values.maxOfOrNull { it.row } ?: startRow,
    ).coerceAtMost(sheet.rowCount - 1)

    val rowIndices = (startRow..usedMaxRow).toList()
    val sortedRows = rowIndices.sortedWith { rA, rB ->
      val evA = evalMap[rA to col]
      val evB = evalMap[rB to col]
      val textA = evA?.displayText ?: sheet.cellAt(rA, col)?.rawInput.orEmpty()
      val textB = evB?.displayText ?: sheet.cellAt(rB, col)?.rawInput.orEmpty()
      val emptyA = textA.isBlank()
      val emptyB = textB.isBlank()
      val cmp = when {
        emptyA && emptyB -> 0
        emptyA -> 1
        emptyB -> -1
        evA?.numericValue != null && evB?.numericValue != null -> evA.numericValue!!.compareTo(evB.numericValue!!)
        else -> textA.compareTo(textB, ignoreCase = true)
      }
      if (emptyA || emptyB) cmp else if (ascending) cmp else -cmp
    }

    val newCells = HashMap<String, SpreadsheetCell>(sheet.cells.size)
    // Preserve header rows
    sheet.cells.values.filter { it.row < startRow || it.row > usedMaxRow }.forEach {
      newCells[SpreadsheetSheet.cellKey(it.row, it.col)] = it
    }
    sortedRows.forEachIndexed { idx, origRow ->
      val destRow = startRow + idx
      val deltaRow = destRow - origRow
      sheet.cells.values.filter { it.row == origRow }.forEach { cell ->
        val updatedRaw = if (deltaRow != 0) {
          SpreadsheetFormulaEvaluator.shiftFormulaReferences(cell.rawInput, deltaRow = deltaRow, deltaCol = 0)
        } else {
          cell.rawInput
        }
        newCells[SpreadsheetSheet.cellKey(destRow, cell.col)] = cell.copy(row = destRow, rawInput = updatedRaw)
      }
    }
    updateActiveSheet { it.copy(cells = newCells) }
  }

  fun applyFilter(mode: SpreadsheetFilterMode, query: String) {
    val col = _uiState.value.selectedCol
    _uiState.update {
      it.copy(filterMode = mode, filterQuery = query, filterColumn = col)
    }
    if (mode != SpreadsheetFilterMode.NONE && query.isNotBlank()) {
      updateActiveSheet { sheet ->
        sheet.copy(
          autoFilterRange = SpreadsheetMerge(0, 0, (sheet.rowCount - 1).coerceAtLeast(0), (sheet.colCount - 1).coerceAtLeast(0)),
        )
      }
    }
  }

  fun clearFilter() {
    _uiState.update { it.copy(filterMode = SpreadsheetFilterMode.NONE, filterQuery = "") }
  }

  fun searchAndJump(query: String) {
    val sheet = _uiState.value.activeSheet ?: return
    val evalMap = _uiState.value.evaluatedMap
    val q = query.trim()
    if (q.isEmpty()) {
      _uiState.update { it.copy(searchQuery = "", searchMatches = emptyList()) }
      return
    }
    val matches = sheet.cells.values
      .sortedWith(compareBy({ it.row }, { it.col }))
      .filter { cell ->
        val evalText = evalMap[cell.row to cell.col]?.displayText.orEmpty()
        cell.rawInput.contains(q, ignoreCase = true) || evalText.contains(q, ignoreCase = true)
      }
      .map { it.row to it.col }
    val first = matches.firstOrNull()
    _uiState.update {
      it.copy(
        searchQuery = query,
        searchMatches = matches,
        selectedRow = first?.first ?: it.selectedRow,
        selectedCol = first?.second ?: it.selectedCol,
        formulaInput = if (first != null) sheet.cellAt(first.first, first.second)?.rawInput.orEmpty() else it.formulaInput,
      )
    }
  }

  fun addChart(
    title: String,
    chartKind: ExportChartKind,
    categoriesRange: String,
    valuesRange: String,
  ) {
    val chart = SpreadsheetChartSpec(
      title = title.ifBlank { "نمودار جدید" },
      chartKind = chartKind,
      categoriesRange = categoriesRange.trim().ifBlank { "A2:A5" },
      valuesRange = valuesRange.trim().ifBlank { "B2:B5" },
    )
    updateActiveSheet { it.copy(charts = it.charts + chart) }
  }

  fun removeChart(chartId: String) {
    updateActiveSheet { sheet ->
      sheet.copy(charts = sheet.charts.filterNot { it.id == chartId })
    }
  }

  fun exportXlsx() {
    if (_uiState.value.isExporting) return
    val wb = _uiState.value.activeWorkbook ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true, errorMessage = null, statusMessage = null) }
      val saved = repository.saveWorkbook(wb)
      when (val res = repository.exportWorkbookXlsx(saved)) {
        is ExportStatus.Completed -> _uiState.update {
          it.copy(
            activeWorkbook = saved,
            isExporting = false,
            exportedXlsxPath = res.outputPath,
            statusMessage = LocalizedText("فایل Excel (XLSX) با موفقیت تولید شد.", "Excel XLSX workbook exported successfully."),
          )
        }
        is ExportStatus.EngineScheduled -> _uiState.update {
          it.copy(isExporting = false, statusMessage = res.notice)
        }
        is ExportStatus.Failed -> _uiState.update {
          it.copy(isExporting = false, errorMessage = res.error.message)
        }
        else -> _uiState.update { it.copy(isExporting = false) }
      }
    }
  }

  fun copyExportedToUri(destinationUri: Uri) {
    val path = _uiState.value.exportedXlsxPath ?: return
    viewModelScope.launch {
      when (val res = repository.copyExportedToUri(path, destinationUri)) {
        is AppResult.Success -> _uiState.update {
          it.copy(statusMessage = LocalizedText("کپی XLSX در مسیر انتخابی ذخیره شد.", "Saved XLSX copy."))
        }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun buildShareIntent(): Intent? {
    val path = _uiState.value.exportedXlsxPath ?: return null
    return when (val res = repository.createShareIntent(path)) {
      is AppResult.Success -> res.data
      is AppResult.Error -> {
        _uiState.update { it.copy(errorMessage = res.error.message) }
        null
      }
      AppResult.Loading -> null
    }
  }

  fun clearMessages() = _uiState.update { it.copy(statusMessage = null, errorMessage = null) }

  fun flushAutoSaveNow() {
    autoSaveJob?.cancel()
    val wb = _uiState.value.activeWorkbook ?: return
    viewModelScope.launch {
      repository.saveWorkbook(wb)
    }
  }

  private fun evaluateWorkbookSheet(
    workbook: SpreadsheetWorkbook,
    sheetIndex: Int,
  ): Map<Pair<Int, Int>, FormulaEvaluationResult> = evaluator.evaluateWorkbook(
    sheets = workbook.sheets.map { s -> EvalSheetInput(s.name, s.cells.values.map { it.toEvalInput() }) },
    targetSheetIndex = sheetIndex,
  )

  private fun inferCellDataType(raw: String, previous: SpreadsheetCellDataType?): SpreadsheetCellDataType {
    val trimmed = raw.trim()
    if (trimmed.startsWith("=")) return SpreadsheetCellDataType.FORMULA
    if (trimmed.endsWith("%")) {
      val norm = SpreadsheetFormulaEvaluator.normalizeDigits(trimmed.dropLast(1)).toDoubleOrNull()
      if (norm != null) return SpreadsheetCellDataType.PERCENT
    }
    if (trimmed.matches(Regex("""\d{4}[-/]\d{1,2}[-/]\d{1,2}"""))) {
      return SpreadsheetCellDataType.DATE
    }
    val num = SpreadsheetFormulaEvaluator.normalizeDigits(trimmed.replace(",", "")).toDoubleOrNull()
    if (num != null) {
      return if (previous == SpreadsheetCellDataType.CURRENCY || previous == SpreadsheetCellDataType.PERCENT) {
        previous
      } else {
        SpreadsheetCellDataType.NUMBER
      }
    }
    return SpreadsheetCellDataType.TEXT
  }

  private fun updateActiveSheet(transform: (SpreadsheetSheet) -> SpreadsheetSheet) {
    val state = _uiState.value
    val wb = state.activeWorkbook ?: return
    val idx = state.activeSheetIndex
    if (idx !in wb.sheets.indices) return
    val updatedSheets = wb.sheets.mapIndexed { i, s -> if (i == idx) transform(s) else s }
    updateWorkbook { it.copy(sheets = updatedSheets) }
  }

  private fun updateWorkbook(
    nextSheetIdx: Int? = null,
    transform: (SpreadsheetWorkbook) -> SpreadsheetWorkbook,
  ) {
    val current = _uiState.value.activeWorkbook ?: return
    val updated = transform(current)
    val sheetIdx = nextSheetIdx ?: _uiState.value.activeSheetIndex
    val activeSheet = updated.sheets.getOrNull(sheetIdx)
    val evalMap = if (activeSheet != null) evaluateWorkbookSheet(updated, sheetIdx) else emptyMap()
    _uiState.update {
      it.copy(
        activeWorkbook = updated,
        activeSheetIndex = sheetIdx,
        evaluatedMap = evalMap,
      )
    }
    autoSaveJob?.cancel()
    autoSaveJob = viewModelScope.launch {
      delay(450L)
      val saved = repository.saveWorkbook(updated)
      _uiState.update { s ->
        s.copy(workbooks = listOf(saved) + s.workbooks.filterNot { it.id == saved.id })
      }
    }
  }

  class Factory(
    private val repository: SpreadsheetRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      SpreadsheetViewModel(repository) as T
  }
}

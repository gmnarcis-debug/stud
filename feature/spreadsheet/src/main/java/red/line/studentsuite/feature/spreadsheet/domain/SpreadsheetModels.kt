package red.line.studentsuite.feature.spreadsheet.domain

import android.content.Intent
import android.net.Uri
import java.util.UUID
import kotlinx.serialization.Serializable
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.CellMergeRange
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.SpreadsheetCellDataType
import red.line.studentsuite.core.export.domain.SpreadsheetCellExport
import red.line.studentsuite.core.export.domain.SpreadsheetCellStyle
import red.line.studentsuite.core.export.domain.SpreadsheetChartExport
import red.line.studentsuite.core.export.domain.SpreadsheetSheetExport
import red.line.studentsuite.core.export.domain.SpreadsheetWorkbookExport
import red.line.studentsuite.core.export.xlsx.EvalCellInput
import red.line.studentsuite.core.export.xlsx.EvalSheetInput
import red.line.studentsuite.core.export.xlsx.FormulaEvaluationResult
import red.line.studentsuite.core.export.xlsx.SpreadsheetFormulaEvaluator

@Serializable
data class SpreadsheetCell(
  val row: Int,
  val col: Int,
  val dataType: SpreadsheetCellDataType = SpreadsheetCellDataType.TEXT,
  val rawInput: String = "",
  val bold: Boolean = false,
  val italic: Boolean = false,
  val fontSizePt: Int = 11,
  val textColorHex: Long = 0xFF0F172A,
  val backgroundColorHex: Long = 0L,
  val alignment: PdfTextAlignmentHint = PdfTextAlignmentHint.START,
  val locked: Boolean = false,
) {
  fun toEvalInput(): EvalCellInput = EvalCellInput(
    row = row,
    col = col,
    dataType = dataType,
    rawInput = rawInput,
    formulaExpression = rawInput.takeIf { it.trimStart().startsWith("=") },
  )
}

@Serializable
data class SpreadsheetMerge(
  val startRow: Int,
  val startCol: Int,
  val endRow: Int,
  val endCol: Int,
)

@Serializable
data class SpreadsheetChartSpec(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "نمودار کاربرگ",
  val chartKind: ExportChartKind = ExportChartKind.BAR,
  val categoriesRange: String = "A2:A5",
  val valuesRange: String = "B2:B5",
  val seriesName: String = "مقادیر",
  val anchorRow: Int = 1,
  val anchorCol: Int = 6,
)

@Serializable
data class SpreadsheetSheet(
  val id: String = UUID.randomUUID().toString(),
  val name: String = "برگه ۱",
  val rowCount: Int = 30,
  val colCount: Int = 10,
  val isRtl: Boolean = true,
  val isProtected: Boolean = false,
  val cells: Map<String, SpreadsheetCell> = emptyMap(),
  val columnWidthsChars: Map<Int, Double> = emptyMap(),
  val rowHeightsPt: Map<Int, Double> = emptyMap(),
  val mergedRanges: List<SpreadsheetMerge> = emptyList(),
  val autoFilterRange: SpreadsheetMerge? = null,
  val charts: List<SpreadsheetChartSpec> = emptyList(),
) {
  fun cellAt(row: Int, col: Int): SpreadsheetCell? = cells[cellKey(row, col)]

  companion object {
    fun cellKey(row: Int, col: Int): String = "$row,$col"
  }
}

@Serializable
data class SpreadsheetWorkbook(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "کاربرگ جدید",
  val sheets: List<SpreadsheetSheet> = listOf(SpreadsheetSheet()),
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
) {
  fun toExportWorkbook(evaluator: SpreadsheetFormulaEvaluator): SpreadsheetWorkbookExport {
    val evalSheetInputs = sheets.map { s -> EvalSheetInput(s.name, s.cells.values.map { it.toEvalInput() }) }
    val exportSheets = sheets.mapIndexed { sheetIdx, sheet ->
      val evalMap = evaluator.evaluateWorkbook(evalSheetInputs, sheetIdx)
      val exportCells = sheet.cells.values.map { cell ->
        val ev = evalMap[cell.row to cell.col]
        SpreadsheetCellExport(
          row = cell.row,
          col = cell.col,
          dataType = if (cell.rawInput.trimStart().startsWith("=")) SpreadsheetCellDataType.FORMULA else cell.dataType,
          rawInput = cell.rawInput,
          formulaExpression = cell.rawInput.takeIf { it.trimStart().startsWith("=") },
          evaluatedNumber = ev?.numericValue,
          evaluatedText = ev?.displayText,
          style = SpreadsheetCellStyle(
            bold = cell.bold,
            italic = cell.italic,
            fontSizePt = cell.fontSizePt,
            textColorHex = cell.textColorHex,
            backgroundColorHex = cell.backgroundColorHex,
            horizontalAlignment = cell.alignment,
            borderThin = true,
            locked = cell.locked,
          ),
        )
      }
      val exportCharts = sheet.charts.map { ch ->
        val (cats, vals) = resolveChartData(sheet, evalMap, ch.categoriesRange, ch.valuesRange)
        SpreadsheetChartExport(
          id = ch.id,
          title = ch.title,
          chartKind = ch.chartKind,
          categories = cats,
          categoriesCellRange = formatSheetRangeFormula(sheet.name, ch.categoriesRange),
          seriesName = ch.seriesName,
          values = vals,
          valuesCellRange = formatSheetRangeFormula(sheet.name, ch.valuesRange),
          anchorRow = ch.anchorRow,
          anchorCol = ch.anchorCol,
        )
      }
      SpreadsheetSheetExport(
        id = sheet.id,
        name = sheet.name,
        isRtl = sheet.isRtl,
        isProtected = sheet.isProtected,
        cells = exportCells,
        columnWidthsChars = sheet.columnWidthsChars,
        rowHeightsPt = sheet.rowHeightsPt,
        mergedRanges = sheet.mergedRanges.map { CellMergeRange(it.startRow, it.startCol, it.endRow, it.endCol) },
        autoFilterRange = sheet.autoFilterRange?.let { CellMergeRange(it.startRow, it.startCol, it.endRow, it.endCol) },
        charts = exportCharts,
      )
    }
    return SpreadsheetWorkbookExport(
      workbookId = id,
      title = title.ifBlank { "workbook" },
      sheets = exportSheets,
    )
  }

  companion object {
    fun resolveChartData(
      sheet: SpreadsheetSheet,
      evalMap: Map<Pair<Int, Int>, FormulaEvaluationResult>,
      catRange: String,
      valRange: String,
    ): Pair<List<String>, List<Double>> {
      val catCoords = expandRangeCoords(catRange)
      val valCoords = expandRangeCoords(valRange)
      val categories = catCoords.mapIndexed { i, (r, c) ->
        evalMap[r to c]?.displayText?.ifBlank { sheet.cellAt(r, c)?.rawInput ?: "آیتم ${i + 1}" }
          ?: sheet.cellAt(r, c)?.rawInput?.ifBlank { "آیتم ${i + 1}" }
          ?: "آیتم ${i + 1}"
      }
      val values = valCoords.map { (r, c) ->
        evalMap[r to c]?.numericValue ?: 0.0
      }
      return categories.ifEmpty { listOf("۱", "۲") } to values.ifEmpty { listOf(0.0, 0.0) }
    }

    fun expandRangeCoords(rangeStr: String): List<Pair<Int, Int>> {
      val parts = rangeStr.trim().split(":")
      val start = SpreadsheetFormulaEvaluator.parseCellRef(parts.getOrNull(0).orEmpty()) ?: return emptyList()
      val end = if (parts.size >= 2) {
        SpreadsheetFormulaEvaluator.parseCellRef(parts[1]) ?: start
      } else {
        start
      }
      val r1 = minOf(start.first, end.first)
      val r2 = maxOf(start.first, end.first)
      val c1 = minOf(start.second, end.second)
      val c2 = maxOf(start.second, end.second)
      if ((r2 - r1 + 1) * (c2 - c1 + 1) > 500) return emptyList()
      val out = ArrayList<Pair<Int, Int>>()
      for (r in r1..r2) {
        for (c in c1..c2) {
          out.add(r to c)
        }
      }
      return out
    }

    private fun formatSheetRangeFormula(sheetName: String, rangeStr: String): String? {
      val parts = rangeStr.trim().split(":")
      if (parts.size != 2) return null
      val a = SpreadsheetFormulaEvaluator.parseCellRef(parts[0]) ?: return null
      val b = SpreadsheetFormulaEvaluator.parseCellRef(parts[1]) ?: return null
      val safeName = sheetName.replace("'", "''")
      val r1 = "$${SpreadsheetFormulaEvaluator.colIndexToName(a.second)}$${a.first + 1}"
      val r2 = "$${SpreadsheetFormulaEvaluator.colIndexToName(b.second)}$${b.first + 1}"
      return "'$safeName'!$r1:$r2"
    }
  }
}

enum class SpreadsheetFilterMode(val label: LocalizedText) {
  NONE(LocalizedText("همه ردیف‌ها", "All Rows")),
  CONTAINS(LocalizedText("شامل متن", "Contains Text")),
  GREATER_THAN(LocalizedText("بزرگ‌تر از عدد", "Greater Than (> )")),
  LESS_THAN(LocalizedText("کوچک‌تر از عدد", "Less Than (< )")),
  EQUALS(LocalizedText("برابر با", "Equals (=)")),
}

enum class SpreadsheetTemplateKind(val label: LocalizedText) {
  BLANK(LocalizedText("کاربرگ خالی", "Blank Sheet")),
  GRADEBOOK(LocalizedText("کارنامه و معدل دروس", "Course Grades & GPA")),
  BUDGET(LocalizedText("بودجه و هزینه‌های دانشجویی", "Student Budget Sheet")),
}

data class SpreadsheetCapabilities(
  val items: List<LocalizedText> = listOf(
    LocalizedText("جدول مجازی چابک و چندبرگه با راست‌چین/چپ‌چین", "Fast Virtualized Multi-Sheet Grid (RTL/LTR)"),
    LocalizedText("موتور فرمول SUM, AVERAGE, MIN, MAX, IF, COUNTIF, SUMIF...", "Formula Engine (SUM, AVERAGE, IF, COUNTIF, SUMIF...)"),
    LocalizedText("مرتب‌سازی، فیلتر، ادغام سلول، قفل برگه و جست‌وجو", "Sorting, Filtering, Merge, Sheet Protection & Search"),
    LocalizedText("نمودارهای میله‌ای، خطی و دایره‌ای از محدوده داده‌ها", "Embedded Bar, Line & Pie Charts"),
    LocalizedText("خروجی واقعی XLSX سازگار با اکسل", "Real Standard Excel (XLSX) Export"),
  ),
  val xlsxContractReady: Boolean,
  val xlsxEngineImplemented: Boolean = false,
)

object SpreadsheetTemplates {
  fun createWorkbook(kind: SpreadsheetTemplateKind): SpreadsheetWorkbook {
    val now = System.currentTimeMillis()
    return when (kind) {
      SpreadsheetTemplateKind.BLANK -> SpreadsheetWorkbook(
        title = "کاربرگ جدید",
        sheets = listOf(SpreadsheetSheet(name = "برگه ۱", rowCount = 30, colCount = 8)),
        createdAtMillis = now,
        updatedAtMillis = now,
      )
      SpreadsheetTemplateKind.GRADEBOOK -> {
        val cells = mutableMapOf<String, SpreadsheetCell>()
        fun put(r: Int, c: Int, raw: String, type: SpreadsheetCellDataType = SpreadsheetCellDataType.TEXT, header: Boolean = false) {
          cells[SpreadsheetSheet.cellKey(r, c)] = SpreadsheetCell(
            row = r,
            col = c,
            dataType = type,
            rawInput = raw,
            bold = header,
            backgroundColorHex = if (header) 0xFFE0E7FF else 0L,
          )
        }
        put(0, 0, "نام درس", header = true)
        put(0, 1, "واحد", header = true)
        put(0, 2, "نمره", header = true)
        put(0, 3, "نمره در واحد", header = true)
        put(0, 4, "وضعیت", header = true)

        put(1, 0, "ساختمان داده"); put(1, 1, "3", SpreadsheetCellDataType.NUMBER); put(1, 2, "18.5", SpreadsheetCellDataType.NUMBER); put(1, 3, "=B2*C2", SpreadsheetCellDataType.FORMULA); put(1, 4, "=IF(C2>=10,\"قبول\",\"مردود\")", SpreadsheetCellDataType.FORMULA)
        put(2, 0, "سیستم عامل"); put(2, 1, "3", SpreadsheetCellDataType.NUMBER); put(2, 2, "17", SpreadsheetCellDataType.NUMBER); put(2, 3, "=B3*C3", SpreadsheetCellDataType.FORMULA); put(2, 4, "=IF(C3>=10,\"قبول\",\"مردود\")", SpreadsheetCellDataType.FORMULA)
        put(3, 0, "شبکه کامپیوتر"); put(3, 1, "3", SpreadsheetCellDataType.NUMBER); put(3, 2, "19", SpreadsheetCellDataType.NUMBER); put(3, 3, "=B4*C4", SpreadsheetCellDataType.FORMULA); put(3, 4, "=IF(C4>=10,\"قبول\",\"مردود\")", SpreadsheetCellDataType.FORMULA)
        put(4, 0, "مهندسی نرم‌افزار"); put(4, 1, "2", SpreadsheetCellDataType.NUMBER); put(4, 2, "16.5", SpreadsheetCellDataType.NUMBER); put(4, 3, "=B5*C5", SpreadsheetCellDataType.FORMULA); put(4, 4, "=IF(C5>=10,\"قبول\",\"مردود\")", SpreadsheetCellDataType.FORMULA)
        put(5, 0, "جمع / معدل کل", header = true); put(5, 1, "=SUM(B2:B5)", SpreadsheetCellDataType.FORMULA, header = true); put(5, 2, "=ROUND(D6/B6,2)", SpreadsheetCellDataType.FORMULA, header = true); put(5, 3, "=SUM(D2:D5)", SpreadsheetCellDataType.FORMULA, header = true)

        val sheet = SpreadsheetSheet(
          name = "نمرات ترم",
          rowCount = 24,
          colCount = 8,
          isRtl = true,
          cells = cells,
          columnWidthsChars = mapOf(0 to 22.0, 1 to 10.0, 2 to 12.0, 3 to 15.0, 4 to 14.0),
          charts = listOf(
            SpreadsheetChartSpec(
              title = "نمودار نمرات دروس",
              chartKind = ExportChartKind.BAR,
              categoriesRange = "A2:A5",
              valuesRange = "C2:C5",
              seriesName = "نمره",
              anchorRow = 7,
              anchorCol = 0,
            ),
          ),
        )
        SpreadsheetWorkbook(title = "کارنامه دروس دانشجو", sheets = listOf(sheet), createdAtMillis = now, updatedAtMillis = now)
      }
      SpreadsheetTemplateKind.BUDGET -> {
        val cells = mutableMapOf<String, SpreadsheetCell>()
        fun put(r: Int, c: Int, raw: String, type: SpreadsheetCellDataType = SpreadsheetCellDataType.TEXT, header: Boolean = false) {
          cells[SpreadsheetSheet.cellKey(r, c)] = SpreadsheetCell(
            row = r,
            col = c,
            dataType = type,
            rawInput = raw,
            bold = header,
            backgroundColorHex = if (header) 0xFFD1FAE5 else 0L,
          )
        }
        put(0, 0, "ردیف هزینه", header = true)
        put(0, 1, "مبلغ (تومان)", header = true)
        put(1, 0, "خوابگاه و اجاره"); put(1, 1, "3500000", SpreadsheetCellDataType.CURRENCY)
        put(2, 0, "کتاب و جزوه"); put(2, 1, "850000", SpreadsheetCellDataType.CURRENCY)
        put(3, 0, "تغذیه و رفت‌وآمد"); put(3, 1, "1900000", SpreadsheetCellDataType.CURRENCY)
        put(4, 0, "سایر هزینه‌ها"); put(4, 1, "650000", SpreadsheetCellDataType.CURRENCY)
        put(5, 0, "جمع کل", header = true); put(5, 1, "=SUM(B2:B5)", SpreadsheetCellDataType.FORMULA, header = true)

        val sheet = SpreadsheetSheet(
          name = "هزینه‌های ماهانه",
          rowCount = 24,
          colCount = 8,
          isRtl = true,
          cells = cells,
          columnWidthsChars = mapOf(0 to 24.0, 1 to 18.0),
          charts = listOf(
            SpreadsheetChartSpec(
              title = "سهم هزینه‌ها",
              chartKind = ExportChartKind.PIE,
              categoriesRange = "A2:A5",
              valuesRange = "B2:B5",
              seriesName = "تومان",
              anchorRow = 7,
              anchorCol = 0,
            ),
          ),
        )
        SpreadsheetWorkbook(title = "بودجه دانشجویی", sheets = listOf(sheet), createdAtMillis = now, updatedAtMillis = now)
      }
    }
  }
}

interface SpreadsheetRepository {
  fun getCapabilities(): SpreadsheetCapabilities

  suspend fun loadWorkbooks(): List<SpreadsheetWorkbook>

  suspend fun saveWorkbook(workbook: SpreadsheetWorkbook): SpreadsheetWorkbook

  suspend fun duplicateWorkbook(workbookId: String): SpreadsheetWorkbook?

  suspend fun deleteWorkbook(workbookId: String)

  suspend fun exportWorkbookXlsx(workbook: SpreadsheetWorkbook): ExportStatus

  suspend fun copyExportedToUri(sourcePath: String, destinationUri: Uri): AppResult<Long>

  fun createShareIntent(sourcePath: String): AppResult<Intent>
}

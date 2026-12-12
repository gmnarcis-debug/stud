package red.line.studentsuite.core.export.domain

enum class SpreadsheetCellDataType {
  TEXT,
  NUMBER,
  DATE,
  PERCENT,
  CURRENCY,
  FORMULA,
}

data class SpreadsheetCellStyle(
  val bold: Boolean = false,
  val italic: Boolean = false,
  val fontSizePt: Int = 11,
  val textColorHex: Long = 0xFF0F172A,
  val backgroundColorHex: Long = 0L,
  val horizontalAlignment: PdfTextAlignmentHint = PdfTextAlignmentHint.START,
  val borderThin: Boolean = true,
  val locked: Boolean = false,
  val numberFormatCode: String? = null,
)

data class SpreadsheetCellExport(
  val row: Int,
  val col: Int,
  val dataType: SpreadsheetCellDataType = SpreadsheetCellDataType.TEXT,
  val rawInput: String = "",
  val formulaExpression: String? = null,
  val evaluatedNumber: Double? = null,
  val evaluatedText: String? = null,
  val style: SpreadsheetCellStyle = SpreadsheetCellStyle(),
)

data class CellMergeRange(
  val startRow: Int,
  val startCol: Int,
  val endRow: Int,
  val endCol: Int,
)

data class SpreadsheetChartExport(
  val id: String,
  val title: String,
  val chartKind: ExportChartKind,
  val categories: List<String>,
  val categoriesCellRange: String? = null,
  val seriesName: String,
  val values: List<Double>,
  val valuesCellRange: String? = null,
  val anchorRow: Int = 1,
  val anchorCol: Int = 6,
)

data class SpreadsheetSheetExport(
  val id: String,
  val name: String,
  val isRtl: Boolean = true,
  val isProtected: Boolean = false,
  val cells: List<SpreadsheetCellExport>,
  val columnWidthsChars: Map<Int, Double> = emptyMap(),
  val rowHeightsPt: Map<Int, Double> = emptyMap(),
  val mergedRanges: List<CellMergeRange> = emptyList(),
  val autoFilterRange: CellMergeRange? = null,
  val charts: List<SpreadsheetChartExport> = emptyList(),
)

data class SpreadsheetWorkbookExport(
  val workbookId: String,
  val title: String,
  val sheets: List<SpreadsheetSheetExport>,
)

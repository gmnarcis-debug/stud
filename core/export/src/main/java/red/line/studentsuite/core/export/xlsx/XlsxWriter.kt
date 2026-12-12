package red.line.studentsuite.core.export.xlsx

import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import red.line.studentsuite.core.export.domain.ExportChartSeries
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.SpreadsheetCellDataType
import red.line.studentsuite.core.export.domain.SpreadsheetCellExport
import red.line.studentsuite.core.export.domain.SpreadsheetCellStyle
import red.line.studentsuite.core.export.domain.SpreadsheetSheetExport
import red.line.studentsuite.core.export.domain.SpreadsheetWorkbookExport
import red.line.studentsuite.core.export.ooxml.OoxmlChartWriter
import red.line.studentsuite.core.export.ooxml.OoxmlCommon

internal class XlsxWriter {

  private val evaluator = SpreadsheetFormulaEvaluator()

  private data class StyleKey(
    val bold: Boolean,
    val italic: Boolean,
    val fontSizePt: Int,
    val textRgbHex: String,
    val bgRgbHex: String?,
    val horizontalAlignment: PdfTextAlignmentHint,
    val borderThin: Boolean,
    val locked: Boolean,
    val numFmtId: Int,
    val isRtl: Boolean,
  )

  private data class ChartEntry(
    val chartIndex: Int,
    val drawingIndex: Int,
    val chartIdInDrawingRel: String,
    val anchorRow: Int,
    val anchorCol: Int,
    val xml: String,
  )

  private class SharedStringPool {
    private val map = LinkedHashMap<String, Int>()
    private val list = ArrayList<String>()
    var totalOccurrences: Int = 0
      private set

    fun intern(value: String): Int {
      totalOccurrences++
      val existing = map[value]
      if (existing != null) return existing
      val id = list.size
      map[value] = id
      list.add(value)
      return id
    }

    fun writeXmlTo(zos: ZipOutputStream) {
      zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
      val writer = BufferedWriter(OutputStreamWriter(zos, Charsets.UTF_8), 16 * 1024)
      writer.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      writer.write("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="$totalOccurrences" uniqueCount="${list.size}">""")
      for (s in list) {
        val preserve = s.startsWith(' ') || s.endsWith(' ') || s.contains('\n')
        val spaceAttr = if (preserve) """ xml:space="preserve"""" else ""
        writer.write("""<si><t$spaceAttr>${OoxmlCommon.escapeXml(s)}</t></si>""")
      }
      writer.write("</sst>")
      writer.flush()
      zos.closeEntry()
    }
  }

  private class StyleRegistry {
    private val customNumFmts = LinkedHashMap<String, Int>()
    private val fontKeys = LinkedHashMap<String, Int>()
    private val fontEntries = ArrayList<String>()
    private val fillKeys = LinkedHashMap<String, Int>()
    private val fillEntries = ArrayList<String>()
    private val xfMap = LinkedHashMap<StyleKey, Int>()
    private val xfEntries = ArrayList<StyleKey>()

    init {
      // Built-in custom number formats starting at 164
      customNumFmts["#,##0.##"] = 164
      customNumFmts["0.0%"] = 165
      customNumFmts["#,##0"] = 166
      customNumFmts["yyyy-mm-dd"] = 167

      // Default font 0
      fontIndex(bold = false, italic = false, sizePt = 11, rgbHex = "0F172A")
      // Required OOXML fills 0 (none) & 1 (gray125)
      fillKeys["NONE"] = 0
      fillEntries.add("""<fill><patternFill patternType="none"/></fill>""")
      fillKeys["GRAY125"] = 1
      fillEntries.add("""<fill><patternFill patternType="gray125"/></fill>""")

      // Default style xf = 0
      register(
        SpreadsheetCellStyle(),
        SpreadsheetCellDataType.TEXT,
        isRtl = true,
      )
    }

    fun resolveNumFmtId(dataType: SpreadsheetCellDataType, customCode: String?): Int {
      if (!customCode.isNullOrBlank()) {
        return customNumFmts.getOrPut(customCode) { 164 + customNumFmts.size }
      }
      return when (dataType) {
        SpreadsheetCellDataType.TEXT -> 0
        SpreadsheetCellDataType.NUMBER -> 164
        SpreadsheetCellDataType.PERCENT -> 165
        SpreadsheetCellDataType.CURRENCY -> 166
        SpreadsheetCellDataType.DATE -> 167
        SpreadsheetCellDataType.FORMULA -> 164
      }
    }

    private fun fontIndex(bold: Boolean, italic: Boolean, sizePt: Int, rgbHex: String): Int {
      val key = "$bold|$italic|$sizePt|$rgbHex"
      return fontKeys.getOrPut(key) {
        val idx = fontEntries.size
        val xml = buildString {
          append("<font>")
          if (bold) append("<b/>")
          if (italic) append("<i/>")
          append("""<sz val="$sizePt"/><color rgb="FF$rgbHex"/><name val="Vazirmatn"/><family val="2"/></font>""")
        }
        fontEntries.add(xml)
        idx
      }
    }

    private fun fillIndex(bgRgbHex: String?): Int {
      if (bgRgbHex == null) return 0
      return fillKeys.getOrPut(bgRgbHex) {
        val idx = fillEntries.size
        fillEntries.add("""<fill><patternFill patternType="solid"><fgColor rgb="FF$bgRgbHex"/><bgColor indexed="64"/></patternFill></fill>""")
        idx
      }
    }

    fun register(
      style: SpreadsheetCellStyle,
      dataType: SpreadsheetCellDataType,
      isRtl: Boolean,
    ): Int {
      val textHex = OoxmlCommon.argbToRgbHex(style.textColorHex, "0F172A")
      val bgHex = if (style.backgroundColorHex == 0L) null else OoxmlCommon.argbToRgbHex(style.backgroundColorHex, "FFFFFF")
      val key = StyleKey(
        bold = style.bold,
        italic = style.italic,
        fontSizePt = style.fontSizePt.coerceIn(8, 36),
        textRgbHex = textHex,
        bgRgbHex = bgHex,
        horizontalAlignment = style.horizontalAlignment,
        borderThin = style.borderThin,
        locked = style.locked,
        numFmtId = resolveNumFmtId(dataType, style.numberFormatCode),
        isRtl = isRtl,
      )
      return xfMap.getOrPut(key) {
        // Eagerly register referenced font & fill
        fontIndex(key.bold, key.italic, key.fontSizePt, key.textRgbHex)
        fillIndex(key.bgRgbHex)
        val idx = xfEntries.size
        xfEntries.add(key)
        idx
      }
    }

    fun buildStylesXml(): String = buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
      append("""<numFmts count="${customNumFmts.size}">""")
      customNumFmts.forEach { (code, id) ->
        append("""<numFmt numFmtId="$id" formatCode="${OoxmlCommon.escapeXml(code)}"/>""")
      }
      append("</numFmts>")

      append("""<fonts count="${fontEntries.size}">""")
      fontEntries.forEach { append(it) }
      append("</fonts>")

      append("""<fills count="${fillEntries.size}">""")
      fillEntries.forEach { append(it) }
      append("</fills>")

      append("""<borders count="2">""")
      append("""<border><left/><right/><top/><bottom/><diagonal/></border>""")
      append("""<border><left style="thin"><color rgb="FFCBD5E1"/></left><right style="thin"><color rgb="FFCBD5E1"/></right><top style="thin"><color rgb="FFCBD5E1"/></top><bottom style="thin"><color rgb="FFCBD5E1"/></bottom><diagonal/></border>""")
      append("</borders>")

      append("""<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""")
      append("""<cellXfs count="${xfEntries.size}">""")
      xfEntries.forEach { xf ->
        val fId = fontKeys["${xf.bold}|${xf.italic}|${xf.fontSizePt}|${xf.textRgbHex}"] ?: 0
        val fillId = if (xf.bgRgbHex == null) 0 else (fillKeys[xf.bgRgbHex] ?: 0)
        val borderId = if (xf.borderThin) 1 else 0
        val horiz = when (xf.horizontalAlignment) {
          PdfTextAlignmentHint.CENTER -> "center"
          PdfTextAlignmentHint.END -> if (xf.isRtl) "left" else "right"
          PdfTextAlignmentHint.START -> if (xf.isRtl) "right" else "left"
        }
        val readingOrder = if (xf.isRtl) "2" else "1"
        val lockedVal = if (xf.locked) "1" else "0"
        append(
          """<xf numFmtId="${xf.numFmtId}" fontId="$fId" fillId="$fillId" borderId="$borderId" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1" applyProtection="1">""" +
            """<alignment horizontal="$horiz" vertical="center" readingOrder="$readingOrder" wrapText="1"/>""" +
            """<protection locked="$lockedVal"/>""" +
            """</xf>""",
        )
      }
      append("</cellXfs>")
      append("""<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""")
      append("</styleSheet>")
    }
  }

  fun writeXlsx(
    request: ExportRequest,
    outputFile: File,
    cancelCheck: () -> Unit,
  ) {
    val workbook = resolveWorkbook(request)
    val sheets = if (workbook.sheets.isEmpty()) {
      listOf(SpreadsheetSheetExport(id = "sheet_1", name = "Sheet1", cells = emptyList()))
    } else {
      workbook.sheets
    }

    val sanitizedNames = makeUniqueSheetNames(sheets.map { it.name })
    val sharedStrings = SharedStringPool()
    val styles = StyleRegistry()

    val drawings = ArrayList<Pair<Int, List<ChartEntry>>>() // sheetOneBased -> chartEntries
    val allChartEntries = ArrayList<ChartEntry>()
    var nextChartIndex = 1
    var nextDrawingIndex = 1

    ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile), 16 * 1024)).use { zos ->
      zos.setLevel(6)

      // 1. Stream each worksheet directly row-by-row to ZipOutputStream
      sheets.forEachIndexed { idx, sheet ->
        cancelCheck()
        val sheetNumber = idx + 1
        val sheetName = sanitizedNames[idx]
        val sheetCharts = ArrayList<ChartEntry>()
        var drawingIdxForSheet: Int? = null

        if (sheet.charts.isNotEmpty()) {
          val dIdx = nextDrawingIndex++
          drawingIdxForSheet = dIdx
          sheet.charts.forEachIndexed { cPos, chart ->
            val cIdx = nextChartIndex++
            val cXml = OoxmlChartWriter.buildChartXml(
              title = chart.title,
              chartKind = chart.chartKind,
              categories = chart.categories,
              series = listOf(ExportChartSeries(name = chart.seriesName, values = chart.values)),
              categoriesFormula = rebaseChartRangeFormula(chart.categoriesCellRange, sheet.name, sheetName),
              seriesValueFormulas = listOf(rebaseChartRangeFormula(chart.valuesCellRange, sheet.name, sheetName)),
            )
            val entry = ChartEntry(
              chartIndex = cIdx,
              drawingIndex = dIdx,
              chartIdInDrawingRel = "rId${cPos + 1}",
              anchorRow = chart.anchorRow.coerceAtLeast(0),
              anchorCol = chart.anchorCol.coerceAtLeast(0),
              xml = cXml,
            )
            sheetCharts.add(entry)
            allChartEntries.add(entry)
          }
          drawings.add(sheetNumber to sheetCharts)
        }

        val evalResults = evaluator.evaluateWorkbookSheets(sheets, idx)
        streamWorksheetXml(
          zos = zos,
          sheetNumber = sheetNumber,
          sheet = sheet,
          evalResults = evalResults,
          sharedStrings = sharedStrings,
          styles = styles,
          hasDrawing = drawingIdxForSheet != null,
          cancelCheck = cancelCheck,
        )

        if (drawingIdxForSheet != null) {
          OoxmlCommon.writeZipEntryUtf8(
            zos,
            "xl/worksheets/_rels/sheet$sheetNumber.xml.rels",
            buildSheetRelsXml(drawingIdxForSheet),
          )
        }
      }

      cancelCheck()
      // 2. Write drawings & charts
      for ((_, sheetCharts) in drawings) {
        val dIdx = sheetCharts.first().drawingIndex
        OoxmlCommon.writeZipEntryUtf8(zos, "xl/drawings/drawing$dIdx.xml", buildDrawingXml(sheetCharts))
        OoxmlCommon.writeZipEntryUtf8(zos, "xl/drawings/_rels/drawing$dIdx.xml.rels", buildDrawingRelsXml(sheetCharts))
      }
      for (chart in allChartEntries) {
        OoxmlCommon.writeZipEntryUtf8(zos, "xl/charts/chart${chart.chartIndex}.xml", chart.xml)
      }

      // 3. Shared Strings (populated during streaming) + Styles + Workbook + Metadata
      sharedStrings.writeXmlTo(zos)
      OoxmlCommon.writeZipEntryUtf8(zos, "xl/styles.xml", styles.buildStylesXml())
      OoxmlCommon.writeZipEntryUtf8(zos, "xl/workbook.xml", buildWorkbookXml(sanitizedNames))
      OoxmlCommon.writeZipEntryUtf8(zos, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sanitizedNames.size))
      OoxmlCommon.writeZipEntryUtf8(zos, "[Content_Types].xml", buildContentTypesXml(sanitizedNames.size, drawings.map { it.second.first().drawingIndex }, allChartEntries.map { it.chartIndex }))
      OoxmlCommon.writeZipEntryUtf8(zos, "_rels/.rels", buildRootRelsXml())
      OoxmlCommon.writeZipEntryUtf8(zos, "docProps/core.xml", buildCorePropsXml(workbook.title, request.pdfOptions.author))
      OoxmlCommon.writeZipEntryUtf8(zos, "docProps/app.xml", buildAppPropsXml(sanitizedNames))
    }
  }

  private fun streamWorksheetXml(
    zos: ZipOutputStream,
    sheetNumber: Int,
    sheet: SpreadsheetSheetExport,
    evalResults: Map<Pair<Int, Int>, FormulaEvaluationResult>,
    sharedStrings: SharedStringPool,
    styles: StyleRegistry,
    hasDrawing: Boolean,
    cancelCheck: () -> Unit,
  ) {
    zos.putNextEntry(ZipEntry("xl/worksheets/sheet$sheetNumber.xml"))
    val w = BufferedWriter(OutputStreamWriter(zos, Charsets.UTF_8), 16 * 1024)
    w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    w.write("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
    w.write("""<sheetViews><sheetView workbookViewId="0" rightToLeft="${if (sheet.isRtl) 1 else 0}"/></sheetViews>""")
    w.write("""<sheetFormatPr defaultColWidth="14" defaultRowHeight="22"/>""")

    if (sheet.columnWidthsChars.isNotEmpty()) {
      w.write("<cols>")
      sheet.columnWidthsChars.entries.sortedBy { it.key }.forEach { (colIdx, widthChars) ->
        val colOneBased = colIdx + 1
        val safeW = widthChars.coerceIn(4.0, 80.0)
        w.write("""<col min="$colOneBased" max="$colOneBased" width="$safeW" customWidth="1"/>""")
      }
      w.write("</cols>")
    }

    w.write("<sheetData>")
    val rowsGrouped = sheet.cells
      .filter { it.row >= 0 && it.col >= 0 }
      .groupBy { it.row }
      .toSortedMap()

    // Ensure rows with custom heights but empty cells are still respected
    val allRowIndices = (rowsGrouped.keys + sheet.rowHeightsPt.keys.filter { it >= 0 }).toSortedSet()
    var processedRows = 0
    for (rowIdx in allRowIndices) {
      processedRows++
      if (processedRows % 50 == 0) cancelCheck()
      val rowNum = rowIdx + 1
      val customHt = sheet.rowHeightsPt[rowIdx]
      val htAttr = if (customHt != null) """ ht="${customHt.coerceIn(10.0, 200.0)}" customHeight="1"""" else ""
      w.write("""<row r="$rowNum"$htAttr>""")

      val rowCells = rowsGrouped[rowIdx].orEmpty().sortedBy { it.col }
      for (cell in rowCells) {
        writeCellXml(w, cell, evalResults[cell.row to cell.col], sharedStrings, styles, sheet.isRtl)
      }
      w.write("</row>")
    }
    w.write("</sheetData>")

    if (sheet.isProtected) {
      w.write("""<sheetProtection sheet="1" objects="1" scenarios="1"/>""")
    }

    sheet.autoFilterRange?.let { af ->
      val r1 = SpreadsheetFormulaEvaluator.formatCellRef(af.startRow, af.startCol)
      val r2 = SpreadsheetFormulaEvaluator.formatCellRef(af.endRow, af.endCol)
      w.write("""<autoFilter ref="$r1:$r2"/>""")
    }

    if (sheet.mergedRanges.isNotEmpty()) {
      w.write("""<mergeCells count="${sheet.mergedRanges.size}">""")
      for (m in sheet.mergedRanges) {
        val r1 = SpreadsheetFormulaEvaluator.formatCellRef(minOf(m.startRow, m.endRow), minOf(m.startCol, m.endCol))
        val r2 = SpreadsheetFormulaEvaluator.formatCellRef(maxOf(m.startRow, m.endRow), maxOf(m.startCol, m.endCol))
        w.write("""<mergeCell ref="$r1:$r2"/>""")
      }
      w.write("</mergeCells>")
    }

    if (hasDrawing) {
      w.write("""<drawing r:id="rId1"/>""")
    }
    w.write("</worksheet>")
    w.flush()
    zos.closeEntry()
  }

  private fun writeCellXml(
    w: BufferedWriter,
    cell: SpreadsheetCellExport,
    eval: FormulaEvaluationResult?,
    sharedStrings: SharedStringPool,
    styles: StyleRegistry,
    isRtl: Boolean,
  ) {
    val ref = SpreadsheetFormulaEvaluator.formatCellRef(cell.row, cell.col)
    val styleId = styles.register(cell.style, cell.dataType, isRtl)
    val rawFormula = cell.formulaExpression?.takeIf { it.isNotBlank() }
      ?: cell.rawInput.takeIf { it.trimStart().startsWith("=") }

    if (rawFormula != null) {
      val cleanFormula = rawFormula.trim().removePrefix("=")
      val errCode = eval?.errorCode
      val numVal = cell.evaluatedNumber ?: eval?.numericValue
      val txtVal = cell.evaluatedText ?: eval?.displayText
      when {
        errCode != null -> {
          w.write("""<c r="$ref" s="$styleId" t="e"><f>${OoxmlCommon.escapeXml(cleanFormula)}</f><v>${OoxmlCommon.escapeXml(errCode)}</v></c>""")
        }
        numVal != null && numVal.isFinite() -> {
          w.write("""<c r="$ref" s="$styleId"><f>${OoxmlCommon.escapeXml(cleanFormula)}</f><v>$numVal</v></c>""")
        }
        !txtVal.isNullOrEmpty() -> {
          w.write("""<c r="$ref" s="$styleId" t="str"><f>${OoxmlCommon.escapeXml(cleanFormula)}</f><v>${OoxmlCommon.escapeXml(txtVal)}</v></c>""")
        }
        else -> {
          w.write("""<c r="$ref" s="$styleId"><f>${OoxmlCommon.escapeXml(cleanFormula)}</f><v>0</v></c>""")
        }
      }
      return
    }

    val normalized = SpreadsheetFormulaEvaluator.normalizeDigits(cell.rawInput.trim())
    when (cell.dataType) {
      SpreadsheetCellDataType.NUMBER,
      SpreadsheetCellDataType.CURRENCY,
      -> {
        val num = cell.evaluatedNumber ?: normalized.replace(",", "").toDoubleOrNull()
        if (num != null && num.isFinite()) {
          w.write("""<c r="$ref" s="$styleId"><v>$num</v></c>""")
        } else if (cell.rawInput.isNotEmpty()) {
          val sIdx = sharedStrings.intern(cell.rawInput)
          w.write("""<c r="$ref" s="$styleId" t="s"><v>$sIdx</v></c>""")
        }
      }
      SpreadsheetCellDataType.PERCENT -> {
        val parsed = cell.evaluatedNumber ?: run {
          val cleaned = normalized.removeSuffix("%").replace(",", "").toDoubleOrNull()
          if (cleaned != null && normalized.endsWith("%")) cleaned / 100.0
          else if (cleaned != null && kotlin.math.abs(cleaned) > 1.0) cleaned / 100.0
          else cleaned
        }
        if (parsed != null && parsed.isFinite()) {
          w.write("""<c r="$ref" s="$styleId"><v>$parsed</v></c>""")
        } else if (cell.rawInput.isNotEmpty()) {
          val sIdx = sharedStrings.intern(cell.rawInput)
          w.write("""<c r="$ref" s="$styleId" t="s"><v>$sIdx</v></c>""")
        }
      }
      SpreadsheetCellDataType.DATE,
      SpreadsheetCellDataType.TEXT,
      SpreadsheetCellDataType.FORMULA,
      -> {
        if (cell.rawInput.isNotEmpty()) {
          val sIdx = sharedStrings.intern(cell.rawInput)
          w.write("""<c r="$ref" s="$styleId" t="s"><v>$sIdx</v></c>""")
        } else {
          w.write("""<c r="$ref" s="$styleId"/>""")
        }
      }
    }
  }

  private fun resolveWorkbook(request: ExportRequest): SpreadsheetWorkbookExport {
    request.workbookDocument?.let { return it }
    val lines = request.plainTextContent.orEmpty().lines().filter { it.isNotBlank() }
    val cells = lines.mapIndexed { r, line ->
      SpreadsheetCellExport(
        row = r,
        col = 0,
        dataType = SpreadsheetCellDataType.TEXT,
        rawInput = line,
      )
    }
    return SpreadsheetWorkbookExport(
      workbookId = request.sourceId,
      title = request.title,
      sheets = listOf(SpreadsheetSheetExport(id = "sheet_1", name = "Sheet1", cells = cells)),
    )
  }

  private fun makeUniqueSheetNames(rawNames: List<String>): List<String> {
    val used = HashSet<String>()
    return rawNames.mapIndexed { idx, raw ->
      val cleaned = raw
        .replace(Regex("""[\\/?*\[\]:]"""), " ")
        .trim()
        .ifBlank { "Sheet${idx + 1}" }
        .take(28)
      var candidate = cleaned
      var suffix = 2
      while (!used.add(candidate.lowercase())) {
        candidate = "${cleaned.take(25)}_$suffix"
        suffix++
      }
      candidate
    }
  }

  private fun rebaseChartRangeFormula(
    rawFormula: String?,
    originalSheetName: String,
    sanitizedSheetName: String,
  ): String? {
    val raw = rawFormula?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val escapedSanitized = sanitizedSheetName.replace("'", "''")
    val bangIdx = raw.lastIndexOf('!')
    if (bangIdx > 0) {
      val prefix = raw.substring(0, bangIdx).trim()
      val unquoted = if (prefix.startsWith("'") && prefix.endsWith("'") && prefix.length >= 2) {
        prefix.substring(1, prefix.length - 1).replace("''", "'")
      } else {
        prefix
      }
      if (unquoted.equals(originalSheetName.trim(), ignoreCase = true)) {
        val rangePart = raw.substring(bangIdx + 1).trim()
        return "'$escapedSanitized'!$rangePart"
      }
      return raw
    }
    return "'$escapedSanitized'!$raw"
  }

  private fun buildSheetRelsXml(drawingIdx: Int): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
      """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing$drawingIdx.xml"/>""" +
      """</Relationships>"""

  private fun buildDrawingXml(charts: List<ChartEntry>): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart">""")
    charts.forEachIndexed { idx, chart ->
      val fromCol = chart.anchorCol
      val fromRow = chart.anchorRow + idx * 14
      val toCol = fromCol + 6
      val toRow = fromRow + 13
      append("<xdr:twoCellAnchor>")
      append("<xdr:from><xdr:col>$fromCol</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$fromRow</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>")
      append("<xdr:to><xdr:col>$toCol</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$toRow</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:to>")
      append("<xdr:graphicFrame macro=\"\"><xdr:nvGraphicFramePr><xdr:cNvPr id=\"${idx + 2}\" name=\"Chart ${idx + 1}\"/><xdr:cNvGraphicFramePr/></xdr:nvGraphicFramePr>")
      append("<xdr:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/></xdr:xfrm>")
      append("""<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/chart"><c:chart r:id="${chart.chartIdInDrawingRel}"/></a:graphicData></a:graphic>""")
      append("</xdr:graphicFrame><xdr:clientData/></xdr:twoCellAnchor>")
    }
    append("</xdr:wsDr>")
  }

  private fun buildDrawingRelsXml(charts: List<ChartEntry>): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
    charts.forEach { chart ->
      append("""<Relationship Id="${chart.chartIdInDrawingRel}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart" Target="../charts/chart${chart.chartIndex}.xml"/>""")
    }
    append("</Relationships>")
  }

  private fun buildWorkbookXml(sheetNames: List<String>): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
    append("""<bookViews><workbookView xWindow="0" yWindow="0" windowWidth="18000" windowHeight="11000"/></bookViews>""")
    append("<sheets>")
    sheetNames.forEachIndexed { idx, name ->
      val num = idx + 1
      append("""<sheet name="${OoxmlCommon.escapeXml(name)}" sheetId="$num" r:id="rId$num"/>""")
    }
    append("</sheets>")
    append("""<calcPr calcId="191029" fullCalcOnLoad="1"/>""")
    append("</workbook>")
  }

  private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
    for (i in 1..sheetCount) {
      append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
    }
    append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
    append("""<Relationship Id="rId${sheetCount + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>""")
    append("</Relationships>")
  }

  private fun buildContentTypesXml(
    sheetCount: Int,
    drawingIndices: List<Int>,
    chartIndices: List<Int>,
  ): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
    append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
    append("""<Default Extension="xml" ContentType="application/xml"/>""")
    append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
    append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
    append("""<Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>""")
    for (i in 1..sheetCount) {
      append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
    }
    for (d in drawingIndices) {
      append("""<Override PartName="/xl/drawings/drawing$d.xml" ContentType="application/vnd.openxmlformats-officedocument.drawing+xml"/>""")
    }
    for (c in chartIndices) {
      append("""<Override PartName="/xl/charts/chart$c.xml" ContentType="application/vnd.openxmlformats-officedocument.drawingml.chart+xml"/>""")
    }
    append("""<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>""")
    append("""<Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>""")
    append("</Types>")
  }

  private fun buildRootRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
      """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
      """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>""" +
      """<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>""" +
      """</Relationships>"""

  private fun buildCorePropsXml(title: String, author: String): String {
    val isoNow = Instant.now().toString()
    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">""" +
      """<dc:title>${OoxmlCommon.escapeXml(title)}</dc:title>""" +
      """<dc:creator>${OoxmlCommon.escapeXml(author.ifBlank { "Student Suite" })}</dc:creator>""" +
      """<cp:lastModifiedBy>Student Suite</cp:lastModifiedBy>""" +
      """<dcterms:created xsi:type="dcterms:W3CDTF">$isoNow</dcterms:created>""" +
      """<dcterms:modified xsi:type="dcterms:W3CDTF">$isoNow</dcterms:modified>""" +
      """</cp:coreProperties>"""
  }

  private fun buildAppPropsXml(sheetNames: List<String>): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties" xmlns:vt="http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes">""")
    append("""<Application>Student Suite</Application>""")
    append("""<TitlesOfParts><vt:vector size="${sheetNames.size}" baseType="lpstr">""")
    sheetNames.forEach { append("""<vt:lpstr>${OoxmlCommon.escapeXml(it)}</vt:lpstr>""") }
    append("""</vt:vector></TitlesOfParts></Properties>""")
  }
}

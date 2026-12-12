package red.line.studentsuite.core.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.export.domain.CellMergeRange
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.SpreadsheetCellDataType
import red.line.studentsuite.core.export.domain.SpreadsheetCellExport
import red.line.studentsuite.core.export.domain.SpreadsheetCellStyle
import red.line.studentsuite.core.export.domain.SpreadsheetChartExport
import red.line.studentsuite.core.export.domain.SpreadsheetSheetExport
import red.line.studentsuite.core.export.domain.SpreadsheetWorkbookExport
import red.line.studentsuite.core.export.xlsx.EvalCellInput
import red.line.studentsuite.core.export.xlsx.SpreadsheetFormulaEvaluator
import red.line.studentsuite.core.export.xlsx.XlsxExportEngine
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class XlsxExportEngineTest {

  @Test
  fun `formula evaluator computes all required functions handles Persian digits division by zero and circular refs`() {
    val evaluator = SpreadsheetFormulaEvaluator()
    val cells = listOf(
      EvalCellInput(0, 0, SpreadsheetCellDataType.NUMBER, "10"),
      EvalCellInput(1, 0, SpreadsheetCellDataType.NUMBER, "۲۰"),
      EvalCellInput(2, 0, SpreadsheetCellDataType.NUMBER, "30"),
      EvalCellInput(3, 0, SpreadsheetCellDataType.NUMBER, "40"),
      EvalCellInput(4, 0, SpreadsheetCellDataType.TEXT, "سلام"),
      EvalCellInput(0, 1, SpreadsheetCellDataType.FORMULA, "=SUM(A1:A4)"),
      EvalCellInput(1, 1, SpreadsheetCellDataType.FORMULA, "=AVERAGE(A1:A4)"),
      EvalCellInput(2, 1, SpreadsheetCellDataType.FORMULA, "=MIN(A1:A4)"),
      EvalCellInput(3, 1, SpreadsheetCellDataType.FORMULA, "=MAX(A1:A4)"),
      EvalCellInput(4, 1, SpreadsheetCellDataType.FORMULA, "=COUNT(A1:A5)"),
      EvalCellInput(5, 1, SpreadsheetCellDataType.FORMULA, "=COUNTA(A1:A5)"),
      EvalCellInput(6, 1, SpreadsheetCellDataType.FORMULA, "=IF(B1>=100,\"عالی\",\"نیاز به تلاش\")"),
      EvalCellInput(7, 1, SpreadsheetCellDataType.FORMULA, "=ROUND(SQRT(20),2)"),
      EvalCellInput(8, 1, SpreadsheetCellDataType.FORMULA, "=POWER(ABS(-3),2)+PRODUCT(A1,2)"),
      EvalCellInput(9, 1, SpreadsheetCellDataType.FORMULA, "=MEDIAN(A1:A4)"),
      EvalCellInput(10, 1, SpreadsheetCellDataType.FORMULA, "=COUNTIF(A1:A4,\">15\")"),
      EvalCellInput(11, 1, SpreadsheetCellDataType.FORMULA, "=SUMIF(A1:A4,\">=20\")"),
      EvalCellInput(12, 1, SpreadsheetCellDataType.FORMULA, "=10/0"),
      EvalCellInput(13, 1, SpreadsheetCellDataType.FORMULA, "=O14"),
      EvalCellInput(13, 14, SpreadsheetCellDataType.FORMULA, "=B14"),
      EvalCellInput(14, 1, SpreadsheetCellDataType.FORMULA, "=UNKNOWNFN(1)"),
    )
    val res = evaluator.evaluateSheet(cells)

    assertEquals(100.0, res[0 to 1]!!.numericValue!!, 1e-6)
    assertEquals(25.0, res[1 to 1]!!.numericValue!!, 1e-6)
    assertEquals(10.0, res[2 to 1]!!.numericValue!!, 1e-6)
    assertEquals(40.0, res[3 to 1]!!.numericValue!!, 1e-6)
    assertEquals(4.0, res[4 to 1]!!.numericValue!!, 1e-6)
    assertEquals(5.0, res[5 to 1]!!.numericValue!!, 1e-6)
    assertEquals("عالی", res[6 to 1]!!.textValue)
    assertEquals(4.47, res[7 to 1]!!.numericValue!!, 1e-6)
    assertEquals(29.0, res[8 to 1]!!.numericValue!!, 1e-6)
    assertEquals(25.0, res[9 to 1]!!.numericValue!!, 1e-6)
    assertEquals(3.0, res[10 to 1]!!.numericValue!!, 1e-6)
    assertEquals(90.0, res[11 to 1]!!.numericValue!!, 1e-6)
    assertEquals("#DIV/0!", res[12 to 1]!!.errorCode)
    assertEquals("#REF!", res[13 to 1]!!.errorCode)
    assertEquals("#NAME?", res[14 to 1]!!.errorCode)
  }

  @Test
  fun `exports multi-sheet XLSX with formulas protection merges autoFilter charts and streaming large sheet`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = LocalWorkspaceManager(context)
    val engine = XlsxExportEngine(context, wm)

    val sheet1 = SpreadsheetSheetExport(
      id = "s1",
      name = "نمرات و گزارش",
      isRtl = true,
      isProtected = true,
      cells = listOf(
        SpreadsheetCellExport(0, 0, SpreadsheetCellDataType.TEXT, "درس", style = SpreadsheetCellStyle(bold = true, backgroundColorHex = 0xFFE0E7FF, locked = true)),
        SpreadsheetCellExport(0, 1, SpreadsheetCellDataType.TEXT, "نمره", style = SpreadsheetCellStyle(bold = true, backgroundColorHex = 0xFFE0E7FF, locked = true)),
        SpreadsheetCellExport(1, 0, SpreadsheetCellDataType.TEXT, "ریاضی"),
        SpreadsheetCellExport(1, 1, SpreadsheetCellDataType.NUMBER, "18.5"),
        SpreadsheetCellExport(2, 0, SpreadsheetCellDataType.TEXT, "فیزیک"),
        SpreadsheetCellExport(2, 1, SpreadsheetCellDataType.NUMBER, "19.25"),
        SpreadsheetCellExport(3, 0, SpreadsheetCellDataType.TEXT, "میانگین"),
        SpreadsheetCellExport(3, 1, SpreadsheetCellDataType.FORMULA, "=AVERAGE(B2:B3)", formulaExpression = "=AVERAGE(B2:B3)"),
        SpreadsheetCellExport(4, 1, SpreadsheetCellDataType.PERCENT, "0.85"),
        SpreadsheetCellExport(5, 1, SpreadsheetCellDataType.CURRENCY, "2500000"),
      ),
      columnWidthsChars = mapOf(0 to 24.0, 1 to 16.0),
      rowHeightsPt = mapOf(0 to 30.0),
      mergedRanges = listOf(CellMergeRange(6, 0, 6, 1)),
      autoFilterRange = CellMergeRange(0, 0, 2, 1),
      charts = listOf(
        SpreadsheetChartExport(
          id = "c1",
          title = "نمودار نمرات",
          chartKind = ExportChartKind.BAR,
          categories = listOf("ریاضی", "فیزیک"),
          categoriesCellRange = "'نمرات و گزارش'!\$A\$2:\$A\$3",
          seriesName = "نمره",
          values = listOf(18.5, 19.25),
          valuesCellRange = "'نمرات و گزارش'!\$B\$2:\$B\$3",
          anchorRow = 8,
          anchorCol = 0,
        ),
      ),
    )

    // Sheet 2: stress sheet with 1,200 cells
    val stressCells = ArrayList<SpreadsheetCellExport>(1200)
    for (r in 0 until 200) {
      stressCells.add(SpreadsheetCellExport(r, 0, SpreadsheetCellDataType.TEXT, "ردیف $r"))
      stressCells.add(SpreadsheetCellExport(r, 1, SpreadsheetCellDataType.NUMBER, "${r + 1}"))
      stressCells.add(SpreadsheetCellExport(r, 2, SpreadsheetCellDataType.NUMBER, "${(r + 1) * 2}"))
      stressCells.add(SpreadsheetCellExport(r, 3, SpreadsheetCellDataType.FORMULA, "=B${r + 1}+C${r + 1}"))
      stressCells.add(SpreadsheetCellExport(r, 4, SpreadsheetCellDataType.DATE, "1405-01-15"))
      stressCells.add(SpreadsheetCellExport(r, 5, SpreadsheetCellDataType.TEXT, "توضیح مشترک"))
    }
    val sheet2 = SpreadsheetSheetExport(
      id = "s2",
      name = "داده حجیم",
      isRtl = false,
      cells = stressCells,
    )

    val beforeMem = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
    val res = engine.export(
      ExportRequest(
        sourceId = "wb-test",
        title = "گزارش جامع اکسل",
        format = ExportFormat.XLSX,
        targetFolder = WorkspaceFolder.SPREADSHEETS,
        workbookDocument = SpreadsheetWorkbookExport("wb-test", "گزارش جامع اکسل", listOf(sheet1, sheet2)),
      ),
    )
    assertTrue(res is ExportStatus.Completed)
    val outFile = File((res as ExportStatus.Completed).outputPath)
    val afterMem = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
    assertTrue((afterMem - beforeMem) < 96L * 1024L * 1024L)

    val entries = OoxmlTestHelper.readZipEntries(outFile)
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(entries)

    assertNotNull(entries["xl/workbook.xml"])
    assertNotNull(entries["xl/styles.xml"])
    assertNotNull(entries["xl/sharedStrings.xml"])
    assertNotNull(entries["xl/worksheets/sheet1.xml"])
    assertNotNull(entries["xl/worksheets/sheet2.xml"])
    assertNotNull(entries["xl/drawings/drawing1.xml"])
    assertNotNull(entries["xl/charts/chart1.xml"])

    val sheet1Xml = entries["xl/worksheets/sheet1.xml"]!!.toString(Charsets.UTF_8)
    assertTrue(sheet1Xml.contains("rightToLeft=\"1\""))
    assertTrue(sheet1Xml.contains("<sheetProtection"))
    assertTrue(sheet1Xml.contains("<autoFilter"))
    assertTrue(sheet1Xml.contains("<mergeCells"))
    assertTrue(sheet1Xml.contains("<f>AVERAGE(B2:B3)</f>"))
    assertTrue(sheet1Xml.contains("18.875"))
    val chartXml = entries["xl/charts/chart1.xml"]!!.toString(Charsets.UTF_8)
    assertTrue(chartXml.contains("<c:numRef>"))

    outFile.delete()
  }
}

package red.line.studentsuite.core.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.export.docx.DocxExportEngine
import red.line.studentsuite.core.export.domain.AcademicChapter
import red.line.studentsuite.core.export.domain.AcademicDocumentType
import red.line.studentsuite.core.export.domain.AcademicResearchDocument
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.domain.PresentationExportDocument
import red.line.studentsuite.core.export.domain.PresentationSlideExport
import red.line.studentsuite.core.export.domain.SlideElementExport
import red.line.studentsuite.core.export.domain.SlideLayoutKind
import red.line.studentsuite.core.export.domain.SpreadsheetCellDataType
import red.line.studentsuite.core.export.domain.SpreadsheetCellExport
import red.line.studentsuite.core.export.domain.SpreadsheetChartExport
import red.line.studentsuite.core.export.domain.SpreadsheetSheetExport
import red.line.studentsuite.core.export.domain.SpreadsheetWorkbookExport
import red.line.studentsuite.core.export.pdf.CorruptedPdfException
import red.line.studentsuite.core.export.pdf.PdfBinaryCodec
import red.line.studentsuite.core.export.pdf.PdfBinaryReader
import red.line.studentsuite.core.export.pptx.PptxExportEngine
import red.line.studentsuite.core.export.xlsx.EvalCellInput
import red.line.studentsuite.core.export.xlsx.EvalSheetInput
import red.line.studentsuite.core.export.xlsx.SpreadsheetFormulaEvaluator
import red.line.studentsuite.core.export.xlsx.XlsxExportEngine
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase6ExportRegressionTest {

  @Test
  fun `cross sheet formula evaluator resolves quoted and unquoted refs ranges and detects cross sheet cycles`() {
    val evaluator = SpreadsheetFormulaEvaluator()
    val sheets = listOf(
      EvalSheetInput(
        name = "Summary",
        cells = listOf(
          EvalCellInput(0, 0, SpreadsheetCellDataType.FORMULA, "=Data!A1 + 'برگه ۲'!${'$'}B${'$'}2"),
          EvalCellInput(1, 0, SpreadsheetCellDataType.FORMULA, "=SUM('برگه ۲'!A1:B2)"),
          EvalCellInput(2, 0, SpreadsheetCellDataType.FORMULA, "=Data!C1"), // cross-sheet cycle A3 -> Data!C1 -> Summary!A3
        ),
      ),
      EvalSheetInput(
        name = "Data",
        cells = listOf(
          EvalCellInput(0, 0, SpreadsheetCellDataType.NUMBER, "12.5"),
          EvalCellInput(0, 2, SpreadsheetCellDataType.FORMULA, "=Summary!A3"),
        ),
      ),
      EvalSheetInput(
        name = "برگه ۲",
        cells = listOf(
          EvalCellInput(0, 0, SpreadsheetCellDataType.NUMBER, "10"),
          EvalCellInput(0, 1, SpreadsheetCellDataType.NUMBER, "20"),
          EvalCellInput(1, 0, SpreadsheetCellDataType.NUMBER, "30"),
          EvalCellInput(1, 1, SpreadsheetCellDataType.NUMBER, "40"),
        ),
      ),
    )

    val evalSummary = evaluator.evaluateWorkbook(sheets, targetSheetIndex = 0)
    assertEquals(52.5, evalSummary[0 to 0]!!.numericValue!!, 1e-6)
    assertEquals(100.0, evalSummary[1 to 0]!!.numericValue!!, 1e-6)
    assertEquals("#REF!", evalSummary[2 to 0]!!.errorCode)
  }

  @Test
  fun `shiftFormulaReferences preserves functions literals and cross sheet refs while shifting local cells`() {
    val formula = """=IF(A1>0, LOG10(A1) + Sheet2!A1 + SUM('Sheet Two'!A1:B3), "A1") + ${'$'}B${'$'}2"""
    val shifted = SpreadsheetFormulaEvaluator.shiftFormulaReferences(
      formula = formula,
      deltaRow = 1,
      deltaCol = 0,
      fromRow = 0,
      fromCol = 0,
    )
    assertTrue("Expected LOG10 preserved in: $shifted", shifted.contains("LOG10(A2)"))
    assertTrue("Expected literal \"A1\" preserved in: $shifted", shifted.contains("\"A1\""))
    assertTrue("Expected Sheet2!A1 preserved in: $shifted", shifted.contains("Sheet2!A1"))
    assertTrue("Expected 'Sheet Two'!A1:B3 preserved in: $shifted", shifted.contains("'Sheet Two'!A1:B3"))
    assertTrue("Expected absolute ${'$'}B${'$'}2 preserved in: $shifted", shifted.contains("${'$'}B${'$'}2"))
    assertTrue("Expected local A1>0 shifted to A2>0 in: $shifted", shifted.contains("A2>0"))
  }

  @Test
  fun `xlsx writer rebases chart formulas to sanitized sheet name and evaluates cross sheet formulas`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = LocalWorkspaceManager(context)
    val engine = XlsxExportEngine(context, wm)

    val workbook = SpreadsheetWorkbookExport(
      workbookId = "phase6-xlsx",
      title = "گزارش چندبرگه‌ای",
      sheets = listOf(
        SpreadsheetSheetExport(
          id = "s1",
          name = "Sales/Q1",
          isRtl = true,
          cells = listOf(
            SpreadsheetCellExport(0, 0, SpreadsheetCellDataType.TEXT, "آیتم"),
            SpreadsheetCellExport(0, 1, SpreadsheetCellDataType.TEXT, "مقدار"),
            SpreadsheetCellExport(1, 0, SpreadsheetCellDataType.TEXT, "الف"),
            SpreadsheetCellExport(1, 1, SpreadsheetCellDataType.NUMBER, "50"),
            SpreadsheetCellExport(2, 0, SpreadsheetCellDataType.TEXT, "ب"),
            SpreadsheetCellExport(2, 1, SpreadsheetCellDataType.FORMULA, "=Rates!A1*2", formulaExpression = "=Rates!A1*2"),
          ),
          charts = listOf(
            SpreadsheetChartExport(
              id = "c1",
              title = "نمودار فروش",
              chartKind = ExportChartKind.BAR,
              categories = listOf("الف", "ب"),
              categoriesCellRange = "'Sales/Q1'!\$A\$2:\$A\$3",
              seriesName = "فروش",
              values = listOf(50.0, 40.0),
              valuesCellRange = "'Sales/Q1'!\$B\$2:\$B\$3",
            ),
          ),
        ),
        SpreadsheetSheetExport(
          id = "s2",
          name = "Rates",
          cells = listOf(
            SpreadsheetCellExport(0, 0, SpreadsheetCellDataType.NUMBER, "20"),
          ),
        ),
      ),
    )

    val res = engine.export(
      ExportRequest(
        sourceId = "phase6-xlsx",
        title = workbook.title,
        format = ExportFormat.XLSX,
        targetFolder = WorkspaceFolder.SPREADSHEETS,
        workbookDocument = workbook,
      ),
    )
    assertTrue(res is ExportStatus.Completed)
    val outFile = File((res as ExportStatus.Completed).outputPath)
    val entries = OoxmlTestHelper.readZipEntries(outFile)
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(entries)

    val workbookXml = entries["xl/workbook.xml"]!!.toString(Charsets.UTF_8)
    assertTrue(workbookXml.contains("name=\"Sales Q1\""))

    val chartXml = entries["xl/charts/chart1.xml"]!!.toString(Charsets.UTF_8)
    assertTrue("Expected sanitized sheet formula in chart XML: $chartXml", chartXml.contains("&apos;Sales Q1&apos;!\$A\$2:\$A\$3"))
    assertTrue("Expected sanitized sheet formula in chart XML: $chartXml", chartXml.contains("&apos;Sales Q1&apos;!\$B\$2:\$B\$3"))
    assertFalse(chartXml.contains("Sales/Q1"))

    val sheet1Xml = entries["xl/worksheets/sheet1.xml"]!!.toString(Charsets.UTF_8)
    assertTrue("Expected cross-sheet evaluated value 40.0 in sheet1 XML: $sheet1Xml", sheet1Xml.contains("<v>40.0</v>"))

    outFile.delete()
  }

  @Test
  fun `docx writer adds cantSplit to table rows and pptx writer increments slide number field per slide`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = LocalWorkspaceManager(context)

    // 1. DOCX table cantSplit
    val docxEngine = DocxExportEngine(context, wm)
    val docxRes = docxEngine.export(
      ExportRequest(
        sourceId = "phase6-docx",
        title = "سند جدول",
        format = ExportFormat.DOCX,
        targetFolder = WorkspaceFolder.DOCUMENTS,
        academicDocument = AcademicResearchDocument(
          documentType = AcademicDocumentType.REPORT,
          title = "سند جدول",
          chapters = listOf(
            AcademicChapter(
              title = "فصل ۱",
              bodyBlocks = listOf(
                NotebookExportBlock.Table(
                  rows = listOf(
                    listOf("عنوان", "مقدار"),
                    listOf("ردیف اول", "۱۰۰"),
                    listOf("ردیف دوم", "۲۰۰"),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )
    assertTrue(docxRes is ExportStatus.Completed)
    val docxFile = File((docxRes as ExportStatus.Completed).outputPath)
    val docxEntries = OoxmlTestHelper.readZipEntries(docxFile)
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(docxEntries)
    val docXml = docxEntries["word/document.xml"]!!.toString(Charsets.UTF_8)
    assertTrue(docXml.contains("<w:cantSplit/><w:tblHeader/>"))
    assertTrue(Regex("<w:cantSplit/>").findAll(docXml).count() >= 3)
    docxFile.delete()

    // 2. PPTX multi-slide dynamic slidenum field
    val pptxEngine = PptxExportEngine(context, wm)
    val pptxRes = pptxEngine.export(
      ExportRequest(
        sourceId = "phase6-pptx",
        title = "اسلایدهای شماره دار",
        format = ExportFormat.PPTX,
        targetFolder = WorkspaceFolder.PRESENTATIONS,
        presentationDocument = PresentationExportDocument(
          presentationId = "phase6-pptx",
          title = "اسلایدهای شماره دار",
          slides = listOf(
            PresentationSlideExport(
              id = "s1",
              layoutKind = SlideLayoutKind.TITLE,
              elements = listOf(
                SlideElementExport.TextBox(
                  id = "t1",
                  xFraction = 0.08f,
                  yFraction = 0.2f,
                  widthFraction = 0.84f,
                  heightFraction = 0.25f,
                  text = "اسلاید اول",
                ),
              ),
            ),
            PresentationSlideExport(
              id = "s2",
              layoutKind = SlideLayoutKind.CHART,
              elements = listOf(
                SlideElementExport.TextBox(
                  id = "t2",
                  xFraction = 0.08f,
                  yFraction = 0.2f,
                  widthFraction = 0.84f,
                  heightFraction = 0.25f,
                  text = "اسلاید دوم",
                ),
              ),
            ),
          ),
        ),
      ),
    )
    assertTrue(pptxRes is ExportStatus.Completed)
    val pptxFile = File((pptxRes as ExportStatus.Completed).outputPath)
    val pptxEntries = OoxmlTestHelper.readZipEntries(pptxFile)
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(pptxEntries)
    val slide1Xml = pptxEntries["ppt/slides/slide1.xml"]!!.toString(Charsets.UTF_8)
    val slide2Xml = pptxEntries["ppt/slides/slide2.xml"]!!.toString(Charsets.UTF_8)
    assertTrue(slide1Xml.contains("<a:t>1</a:t>"))
    assertTrue(slide2Xml.contains("<a:t>2</a:t>"))
    pptxFile.delete()
  }

  @Test
  fun `pdf codec rejects corrupted stream data gracefully`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val badPdf = File(context.cacheDir, "corrupt_phase6.pdf").apply {
      writeText("NOT_A_REAL_PDF_PAYLOAD")
    }
    try {
      PdfBinaryCodec.inspectPdf(badPdf)
      fail("Expected CorruptedPdfException for invalid PDF header")
    } catch (_: CorruptedPdfException) {
      // Expected
    } finally {
      badPdf.delete()
    }

    // Corrupt zlib stream must throw CorruptedPdfException
    try {
      PdfBinaryReader.inflateBytes(byteArrayOf(0x00, 0x00, 0xFF.toByte(), 0xFF.toByte()))
      fail("Expected CorruptedPdfException for invalid Flate stream")
    } catch (_: CorruptedPdfException) {
      // Expected
    }

    // Valid small deflate/inflate still succeeds
    val sample = "Student Suite PDF Compression".toByteArray()
    val deflater = Deflater()
    deflater.setInput(sample)
    deflater.finish()
    val baos = ByteArrayOutputStream()
    val buf = ByteArray(128)
    while (!deflater.finished()) {
      val n = deflater.deflate(buf)
      if (n > 0) baos.write(buf, 0, n)
    }
    deflater.end()
    assertEquals(String(sample), String(PdfBinaryReader.inflateBytes(baos.toByteArray())))
  }
}

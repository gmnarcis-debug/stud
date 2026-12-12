package red.line.studentsuite.core.export

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.docx.DocxExportEngine
import red.line.studentsuite.core.export.docx.DocxReader
import red.line.studentsuite.core.export.domain.AcademicChapter
import red.line.studentsuite.core.export.domain.AcademicDocumentType
import red.line.studentsuite.core.export.domain.AcademicResearchDocument
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.domain.NotebookExportDocument
import red.line.studentsuite.core.export.domain.NotebookExportPage
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.export.domain.PdfOrientation
import red.line.studentsuite.core.export.domain.PdfPageSize
import red.line.studentsuite.core.export.ooxml.OoxmlCommon
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocxExportEngineTest {

  @Test
  fun `exports empty document cleanly with valid OOXML structure`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = LocalWorkspaceManager(context)
    val engine = DocxExportEngine(context, wm)

    val res = engine.export(
      ExportRequest(
        sourceId = "empty-doc",
        title = "سند خالی",
        format = ExportFormat.DOCX,
        targetFolder = WorkspaceFolder.DOCUMENTS,
        plainTextContent = "",
      ),
    )
    assertTrue(res is ExportStatus.Completed)
    val file = File((res as ExportStatus.Completed).outputPath)
    assertTrue(file.exists() && file.length() > 500L)

    val entries = OoxmlTestHelper.readZipEntries(file)
    assertTrue(entries.containsKey("[Content_Types].xml"))
    assertTrue(entries.containsKey("word/document.xml"))
    assertTrue(entries.containsKey("word/styles.xml"))
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(entries)
    file.delete()
  }

  @Test
  fun `exports Persian mixed RTL LTR document with tables image formula page setup header footer and round-trips via DocxReader`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = LocalWorkspaceManager(context)
    val engine = DocxExportEngine(context, wm)

    val sampleImg = File(context.cacheDir, "docx_test_img.png")
    val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
    FileOutputStream(sampleImg).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    bmp.recycle()

    val academic = AcademicResearchDocument(
      documentType = AcademicDocumentType.RESEARCH,
      title = "پژوهش جامع معماری Kotlin و Android",
      subtitle = "بررسی سیستم‌های آفلاین",
      studentName = "علی کریمی",
      professorName = "دکتر احمدی",
      courseName = "مهندسی نرم‌افزار",
      universityName = "دانشگاه تهران",
      academicYear = "۱۴۰۵",
      abstractText = "چکیده پژوهش درباره پردازش اسناد Office به صورت آفلاین.",
      includeTableOfContents = true,
      chapters = listOf(
        AcademicChapter(
          title = "فصل اول: مبانی و فرمول",
          bodyBlocks = listOf(
            NotebookExportBlock.Paragraph("متن فارسی به همراه واژه English در یک خط.", bold = true),
            NotebookExportBlock.Paragraph("نکته اول بولت", isBullet = true),
            NotebookExportBlock.Paragraph("گام شماره‌دار", indexNumber = 1),
            NotebookExportBlock.Formula("E = m * c^2"),
            NotebookExportBlock.Callout("TIP", "نکته مهم آزمایشگاهی"),
            NotebookExportBlock.Table(
              listOf(
                listOf("درس", "نمره"),
                listOf("الگوریتم", "۱۹.۵"),
              ),
            ),
            NotebookExportBlock.ImageRef(sampleImg.absolutePath, "شکل ۱: نمودار آزمایش"),
          ),
        ),
      ),
      footnotes = listOf("پانویس آزمایشی استاندارد ECMA-376"),
      references = listOf("ECMA-376 Office Open XML Part 1"),
    )

    val res = engine.export(
      ExportRequest(
        sourceId = "rich-doc",
        title = academic.title,
        format = ExportFormat.DOCX,
        targetFolder = WorkspaceFolder.DOCUMENTS,
        academicDocument = academic,
        pdfOptions = PdfExportOptions(
          pageSize = PdfPageSize.A5,
          orientation = PdfOrientation.LANDSCAPE,
          showHeader = true,
          showFooter = true,
          showPageNumbers = true,
        ),
      ),
    )

    assertTrue(res is ExportStatus.Completed)
    val outFile = File((res as ExportStatus.Completed).outputPath)
    val entries = OoxmlTestHelper.readZipEntries(outFile)
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(entries)

    val docXml = entries["word/document.xml"]!!.toString(Charsets.UTF_8)
    assertTrue(docXml.contains("<w:bidi/>"))
    assertTrue(docXml.contains("<w:bidiVisual/>"))
    assertTrue(docXml.contains("Kotlin"))
    assertTrue(docXml.contains("<m:oMathPara>"))
    assertTrue(docXml.contains("TOC"))
    assertTrue(entries.keys.any { it.startsWith("word/media/image") })
    val footerXml = entries["word/footer1.xml"]!!.toString(Charsets.UTF_8)
    assertTrue(footerXml.contains("PAGE") && footerXml.contains("NUMPAGES"))

    // Round-trip via DocxReader
    val parsed = DocxReader(context).importFromUri(Uri.fromFile(outFile))
    assertTrue(parsed is AppResult.Success)
    val importedDoc = (parsed as AppResult.Success).data.document
    assertTrue(importedDoc.chapters.isNotEmpty())
    assertTrue(importedDoc.chapters.any { it.title.contains("فصل اول") })

    outFile.delete()
    sampleImg.delete()
  }

  @Test
  fun `stress exports large 250-paragraph DOCX cleanly with bounded heap growth and validates zip-slip guard`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = LocalWorkspaceManager(context)
    val engine = DocxExportEngine(context, wm)

    val blocks = (1..250).map { i ->
      NotebookExportBlock.Paragraph("پاراگراف شماره $i در گزارش بزرگ دانشجویی با واژه English $i.")
    } + listOf(
      NotebookExportBlock.Table((1..20).map { r -> listOf("ردیف $r", "مقدار ${r * 10}", "OK") }),
    )
    val nbDoc = NotebookExportDocument(
      notebookId = "stress-nb",
      title = "گزارش بزرگ استرس",
      pages = listOf(NotebookExportPage(pageNumber = 1, title = "فصل طولانی", blocks = blocks)),
    )

    val beforeMem = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
    val res = engine.export(
      ExportRequest(
        sourceId = "stress-nb",
        title = nbDoc.title,
        format = ExportFormat.DOCX,
        targetFolder = WorkspaceFolder.DOCUMENTS,
        notebookDocument = nbDoc,
      ),
    )
    assertTrue(res is ExportStatus.Completed)
    val outFile = File((res as ExportStatus.Completed).outputPath)
    val afterMem = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
    val entries = OoxmlTestHelper.readZipEntries(outFile)
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(entries)
    assertTrue("Heap growth should remain reasonable", (afterMem - beforeMem) < 96L * 1024L * 1024L)
    outFile.delete()

    // Corrupt file should return AppResult.Error gracefully
    val badFile = File(context.cacheDir, "corrupt.docx").apply { writeText("not a zip archive") }
    val corruptRes = DocxReader(context).importFromUri(Uri.fromFile(badFile))
    assertTrue(corruptRes is AppResult.Error)
    badFile.delete()

    // Zip-slip guard check
    var blocked = false
    try {
      OoxmlCommon.validateSafeZipEntryName("../../etc/passwd")
    } catch (_: SecurityException) {
      blocked = true
    }
    assertTrue(blocked)
    assertFalse(OoxmlCommon.splitBiDiRuns("سلام World", true).isEmpty())
  }
}

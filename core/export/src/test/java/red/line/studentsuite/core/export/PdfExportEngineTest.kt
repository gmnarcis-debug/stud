package red.line.studentsuite.core.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.export.domain.AcademicChapter
import red.line.studentsuite.core.export.domain.AcademicResearchDocument
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.domain.NotebookExportDocument
import red.line.studentsuite.core.export.domain.NotebookExportPage
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.export.domain.PdfFontStyleHint
import red.line.studentsuite.core.export.domain.PdfOrientation
import red.line.studentsuite.core.export.domain.PdfPageSize
import red.line.studentsuite.core.export.domain.PdfTextDirectionHint
import red.line.studentsuite.core.export.pdf.PdfBinaryCodec
import red.line.studentsuite.core.export.pdf.PdfExportEngine
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfExportEngineTest {

  private lateinit var context: Context
  private lateinit var workspaceManager: LocalWorkspaceManager
  private lateinit var engine: PdfExportEngine

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    workspaceManager = LocalWorkspaceManager(context)
    engine = PdfExportEngine(
      context = context,
      workspaceManager = workspaceManager,
    )
  }

  @Test
  fun `single page PDF generation produces valid PDF header and dimensions`() = runTest {
    val result = engine.export(
      ExportRequest(
        sourceId = "single-1",
        title = "خلاصه درس",
        format = ExportFormat.PDF,
        plainTextContent = "سلام دنیا! این یک سند تک‌صفحه‌ای با اعداد ۱۲۳ و 456 است.",
        pdfOptions = PdfExportOptions(pageSize = PdfPageSize.A4, orientation = PdfOrientation.PORTRAIT),
      ),
    )

    assertTrue("Expected Completed, got $result", result is ExportStatus.Completed)
    val file = File((result as ExportStatus.Completed).outputPath)
    assertTrue(file.exists() && file.length() > 200L)
    assertTrue(file.readBytes().copyOfRange(0, 5).toString(Charsets.US_ASCII) == "%PDF-")

    val inspection = PdfBinaryCodec.inspectPdf(file)
    assertEquals(1, inspection.pageCount)
    assertEquals(PdfPageSize.A4.widthPt.toFloat(), inspection.pages.first().widthPt, 1f)
    assertEquals(PdfPageSize.A4.heightPt.toFloat(), inspection.pages.first().heightPt, 1f)
    assertTrue(workspaceManager.getTempExportDirectory().listFiles().orEmpty().isEmpty())
    file.delete()
  }

  @Test
  fun `bilingual RTL Persian LTR English mixed text table image and formulas paginate cleanly`() = runTest {
    // Create a sample JPEG image in workspace
    val sampleImage = File(context.cacheDir, "pdf_test_diagram.jpg")
    val bmp = Bitmap.createBitmap(640, 320, Bitmap.Config.ARGB_8888).apply {
      val c = Canvas(this)
      c.drawColor(Color.rgb(230, 236, 255))
      val p = Paint().apply { color = Color.rgb(67, 56, 202); textSize = 36f }
      c.drawText("Diagram O(n log n)", 40f, 160f, p)
    }
    FileOutputStream(sampleImage).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    bmp.recycle()

    // Large table to force multi-page pagination cleanly
    val tableRows = mutableListOf(listOf("الگوریتم", "پیچیدگی زمانی", "توضیحات"))
    repeat(32) { idx ->
      tableRows.add(listOf("روش شماره ${idx + 1}", "O(n log n) / #${idx + 1}", "تحلیل مرتب‌سازی داده‌های فارسی و English #$idx"))
    }

    val longPersianParagraph = buildString {
      repeat(14) { i ->
        append("پاراگراف $i: بررسی دقیق شکل‌دهی حروف فارسی (گ چ پ ژ ی ک)، اتصال پیوسته حروف، اعداد فارسی ۱۲۳۴۵۶۷۸۹۰ و اعداد لاتین 2026 ")
        append("در کنار عبارات تخصصی مانند MergeSort، QuickSort و Dynamic Programming و علائم نگارشی «گیومه»، پرانتز (تست) و نقطه‌ویرگول؛ ")
      }
    }

    val doc = NotebookExportDocument(
      notebookId = "nb-rich-1",
      title = "جزوه الگوریتم‌ها — تحلیل پیشرفته",
      courseName = "طراحی الگوریتم",
      semesterName = "بهار ۱۴۰۵",
      pages = listOf(
        NotebookExportPage(
          pageNumber = 1,
          title = "بخش اول: تحلیل دوجهته و فرمول‌ها",
          blocks = listOf(
            NotebookExportBlock.Heading("فصل اول: مبانی و پیچیدگی زمانی", level = 1, direction = PdfTextDirectionHint.RTL),
            NotebookExportBlock.Paragraph(
              text = longPersianParagraph,
              bold = false,
              direction = PdfTextDirectionHint.AUTO,
              fontStyle = PdfFontStyleHint.PERSIAN_SANS,
            ),
            NotebookExportBlock.Paragraph(
              text = "نکته کلیدی: پیاده‌سازی با Kotlin و SparseArray بدون افت کارایی!",
              isBullet = true,
              bold = true,
            ),
            NotebookExportBlock.Formula("T(n) = 2 * T(n / 2) + Theta(n)"),
            NotebookExportBlock.Callout("نکته", "حروف فارسی باید به شکل پیوسته رندر شوند و ترتیب اعداد تغییر نکند."),
            NotebookExportBlock.ImageRef(localPath = sampleImage.absolutePath, caption = "نمودار آزمایشی الگوریتم"),
            NotebookExportBlock.Table(rows = tableRows),
            NotebookExportBlock.DatePageStamp("صفحه ۱ • ۱۴۰۵/۰۱/۲۵"),
          ),
        ),
      ),
    )

    val result = engine.export(
      ExportRequest(
        sourceId = doc.notebookId,
        title = doc.title,
        format = ExportFormat.PDF,
        notebookDocument = doc,
        pdfOptions = PdfExportOptions(
          pageSize = PdfPageSize.A5,
          orientation = PdfOrientation.LANDSCAPE,
          showPageNumbers = true,
          showHeader = true,
          showFooter = true,
        ),
      ),
    )

    assertTrue(result is ExportStatus.Completed)
    val outFile = File((result as ExportStatus.Completed).outputPath)
    val inspection = PdfBinaryCodec.inspectPdf(outFile)
    assertTrue("Expected multi-page pagination, got ${inspection.pageCount}", inspection.pageCount >= 3)
    // Verify A5 landscape dimensions: width = 595, height = 420
    assertEquals(PdfPageSize.A5.heightPt.toFloat(), inspection.pages.first().widthPt, 1f)
    assertEquals(PdfPageSize.A5.widthPt.toFloat(), inspection.pages.first().heightPt, 1f)

    // Verify rendered visual pages on non-Robolectric or inspectable structure on JVM
    if (!Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
      val pfd = android.os.ParcelFileDescriptor.open(outFile, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
      val renderer = android.graphics.pdf.PdfRenderer(pfd)
      assertEquals(inspection.pageCount, renderer.pageCount)
      renderer.close()
      pfd.close()
    }

    sampleImage.delete()
    outFile.delete()
  }

  @Test
  fun `academic research document generates cover page TOC chapters footnotes and references`() = runTest {
    val academicDoc = AcademicResearchDocument(
      title = "تحلیل الگوریتم‌های فشرده‌سازی آفلاین در اندروید",
      subtitle = "مقایسه روش‌های JPEG و FlateDecode",
      studentName = "سارا محمدی",
      professorName = "دکتر رضایی",
      courseName = "مهندسی نرم‌افزار پیشرفته",
      universityName = "دانشگاه صنعتی البرز",
      academicYear = "۱۴۰۴-۱۴۰۵",
      abstractText = "این تحقیق به بررسی روش‌های بومی تولید و پردازش فایل‌های PDF بدون نیاز به سرویس‌های ابری می‌پردازد.",
      includeTableOfContents = true,
      chapters = listOf(
        AcademicChapter(
          title = "فصل اول: کلیات و بیان مسأله",
          bodyBlocks = listOf(
            NotebookExportBlock.Paragraph("نیاز دانشجویان به ابزارهای آفلاین و قابل اعتماد."),
            NotebookExportBlock.Formula("CR = OriginalSize / CompressedSize"),
          ),
        ),
        AcademicChapter(
          title = "فصل دوم: ارزیابی و نتیجه‌گیری",
          bodyBlocks = listOf(
            NotebookExportBlock.Paragraph("نتایج نشان می‌دهد پردازش استریم‌شده مصرف RAM را به‌شدت کاهش می‌دهد."),
          ),
        ),
      ),
      footnotes = listOf("۱. استاندارد ISO 32000-1 بخش ساختار فایل PDF"),
      references = listOf("Adobe Systems, PDF Reference 1.7", "Android Developer Docs: StaticLayout & PdfRenderer"),
    )

    val result = engine.export(
      ExportRequest(
        sourceId = "acad-1",
        title = academicDoc.title,
        format = ExportFormat.PDF,
        academicDocument = academicDoc,
        pdfOptions = PdfExportOptions(pageSize = PdfPageSize.LETTER),
      ),
    )

    assertTrue(result is ExportStatus.Completed)
    val file = File((result as ExportStatus.Completed).outputPath)
    val inspection = PdfBinaryCodec.inspectPdf(file)
    // Cover page + TOC page + Chapters/References >= 3 pages
    assertTrue("Expected at least 3 pages (Cover + TOC + Body), got ${inspection.pageCount}", inspection.pageCount >= 3)
    assertEquals(PdfPageSize.LETTER.widthPt.toFloat(), inspection.pages.first().widthPt, 1f)
    file.delete()
  }
}

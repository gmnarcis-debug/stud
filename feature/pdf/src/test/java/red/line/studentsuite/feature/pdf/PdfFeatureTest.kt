package red.line.studentsuite.feature.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.pdf.PdfBinaryCodec
import red.line.studentsuite.core.export.pdf.PdfExportEngine
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.feature.pdf.data.DefaultPdfRepository
import red.line.studentsuite.feature.pdf.domain.NormalizedCornerPoint
import red.line.studentsuite.feature.pdf.domain.PdfCompressionPreset
import red.line.studentsuite.feature.pdf.domain.ScanFilterMode
import red.line.studentsuite.feature.pdf.domain.ScannedPageDraft

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfFeatureTest {

  private lateinit var context: Context
  private lateinit var workspaceManager: LocalWorkspaceManager
  private lateinit var registry: ExportEngineRegistry
  private lateinit var repository: DefaultPdfRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    workspaceManager = LocalWorkspaceManager(context)
    registry = ExportEngineRegistry.createWithPdfEngine(context, workspaceManager)
    repository = DefaultPdfRepository(
      context = context,
      workspaceManager = workspaceManager,
      exportRegistry = registry,
    )
  }

  private fun createSampleJpeg(name: String, width: Int = 800, height: Int = 1000, fill: Int = Color.BLUE): File {
    val file = File(context.cacheDir, name)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
      val canvas = Canvas(this)
      canvas.drawColor(Color.WHITE)
      val paint = android.graphics.Paint().apply { color = fill }
      canvas.drawRect(80f, 80f, (width - 80).toFloat(), (height - 80).toFloat(), paint)
    }
    FileOutputStream(file).use { out ->
      bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
    }
    bmp.recycle()
    return file
  }

  private suspend fun createMultiPagePdf(name: String, pageCount: Int): File {
    val lines = buildString {
      repeat(pageCount * 55) { i ->
        appendLine("خط شماره $i برای آزمایش صفحه‌بندی و عملیات تقسیم و ادغام PDF — Test $i")
      }
    }
    val engine = registry.getEngine(ExportFormat.PDF) as PdfExportEngine
    val status = engine.export(
      ExportRequest(
        sourceId = name,
        title = name,
        format = ExportFormat.PDF,
        plainTextContent = lines,
      ),
    )
    assertTrue(status is ExportStatus.Completed)
    return File((status as ExportStatus.Completed).outputPath)
  }

  @Test
  fun `merge split extract delete reorder and rotate produce real valid PDFs`() = runTest {
    val pdfA = createMultiPagePdf("part_a", pageCount = 2)
    val pdfB = createMultiPagePdf("part_b", pageCount = 1)
    val pagesA = PdfBinaryCodec.inspectPdf(pdfA).pageCount
    val pagesB = PdfBinaryCodec.inspectPdf(pdfB).pageCount
    assertTrue(pagesA >= 2 && pagesB >= 1)

    // 1. Merge
    val mergedRes = repository.mergePdfs(listOf(pdfA.absolutePath, pdfB.absolutePath), "merged_out")
    assertTrue(mergedRes is AppResult.Success)
    val merged = (mergedRes as AppResult.Success).data
    assertEquals(pagesA + pagesB, merged.pageCount)

    // 2. Split range
    val splitRes = repository.splitPdfByRange(merged.path, 1, 2, "split_1_2")
    assertTrue(splitRes is AppResult.Success)
    assertEquals(2, (splitRes as AppResult.Success).data.pageCount)

    // 3. Extract reverse order
    val extractRes = repository.extractPages(merged.path, listOf(merged.pageCount, 1), "extract_rev")
    assertTrue(extractRes is AppResult.Success)
    assertEquals(2, (extractRes as AppResult.Success).data.pageCount)

    // 4. Delete page 1
    val deleteRes = repository.deletePages(merged.path, setOf(1), "deleted_p1")
    assertTrue(deleteRes is AppResult.Success)
    assertEquals(merged.pageCount - 1, (deleteRes as AppResult.Success).data.pageCount)

    // 5. Reorder
    val order = (1..merged.pageCount).reversed().toList()
    val reorderRes = repository.reorderPages(merged.path, order, "reordered")
    assertTrue(reorderRes is AppResult.Success)
    assertEquals(merged.pageCount, (reorderRes as AppResult.Success).data.pageCount)

    // 6. Rotate page 1 by 90 degrees
    val rotateRes = repository.rotatePages(merged.path, setOf(1), 90, "rotated_p1")
    assertTrue(rotateRes is AppResult.Success)
    val rotatedFile = File((rotateRes as AppResult.Success).data.path)
    val rotatedInfo = PdfBinaryCodec.inspectPdf(rotatedFile)
    assertEquals(90, rotatedInfo.pages.first().rotationDegrees)

    listOf(
      pdfA,
      pdfB,
      File(merged.path),
      File(splitRes.data.path),
      File(extractRes.data.path),
      File(deleteRes.data.path),
      File(reorderRes.data.path),
      rotatedFile,
    ).forEach { it.delete() }
  }

  @Test
  fun `images to PDF and image compression produce real reduced PDF`() = runTest {
    val img1 = createSampleJpeg("scan_test_1.jpg", width = 1800, height = 2400, fill = Color.rgb(30, 90, 200))
    val img2 = createSampleJpeg("scan_test_2.jpg", width = 1800, height = 2400, fill = Color.rgb(180, 50, 90))

    val imgPdfRes = repository.imagesToPdf(
      imagePaths = listOf(img1.absolutePath, img2.absolutePath),
      outputName = "album_out",
      fitToA4 = true,
    )
    assertTrue(imgPdfRes is AppResult.Success)
    val album = (imgPdfRes as AppResult.Success).data
    assertEquals(2, album.pageCount)

    val compressRes = repository.compressPdf(
      inputPath = album.path,
      preset = PdfCompressionPreset.HIGH_COMPRESSION,
      rasterFallbackIfMostlyVector = false,
      outputName = "album_compact",
    )
    assertTrue(compressRes is AppResult.Success)
    val outcome = (compressRes as AppResult.Success).data
    assertTrue(
      "Expected real compression reduction on high-res JPEG PDF (${outcome.report.originalBytes} -> ${outcome.report.compressedBytes})",
      outcome.report.compressedBytes < outcome.report.originalBytes,
    )
    assertEquals(2, outcome.outputItem.pageCount)

    img1.delete()
    img2.delete()
    File(album.path).delete()
    File(outcome.outputItem.path).delete()
  }

  @Test
  fun `document scanner perspective warp filter and PDF compilation work offline`() = runTest {
    val rawPhoto = createSampleJpeg("raw_scan.jpg", width = 1000, height = 1400, fill = Color.rgb(40, 40, 40))
    val draft = ScannedPageDraft(
      id = "scan-1",
      sourceImagePath = rawPhoto.absolutePath,
      processedImagePath = rawPhoto.absolutePath,
      corners = listOf(
        NormalizedCornerPoint(0.05f, 0.05f),
        NormalizedCornerPoint(0.95f, 0.08f),
        NormalizedCornerPoint(0.92f, 0.94f),
        NormalizedCornerPoint(0.06f, 0.92f),
      ),
      brightnessDelta = 12f,
      contrastScale = 1.25f,
      filterMode = ScanFilterMode.BLACK_AND_WHITE,
      rotationDegrees = 90,
    )

    val processedRes = repository.processScannedPage(draft)
    assertTrue(processedRes is AppResult.Success)
    val processedPath = (processedRes as AppResult.Success).data
    assertTrue(File(processedPath).exists())

    val compiledRes = repository.compileScansToPdf(
      drafts = listOf(draft.copy(processedImagePath = processedPath)),
      outputName = "scanned_notes",
    )
    assertTrue(compiledRes is AppResult.Success)
    val compiled = (compiledRes as AppResult.Success).data
    assertEquals(1, compiled.pageCount)

    rawPhoto.delete()
    File(processedPath).delete()
    File(compiled.path).delete()
  }

  @Test
  fun `corrupted and encrypted PDFs return safe validation errors`() = runTest {
    val corruptFile = File(context.cacheDir, "corrupt.pdf").apply {
      writeText("NOT_A_REAL_PDF_FILE_CONTENT")
    }
    val corruptRes = repository.inspectPdf(corruptFile)
    assertTrue(corruptRes is AppResult.Error)

    val encryptedFake = File(context.cacheDir, "encrypted.pdf").apply {
      writeText(
        """
        %PDF-1.4
        1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj
        2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj
        3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] >> endobj
        4 0 obj << /Filter /Standard /V 2 /R 3 >> endobj
        trailer << /Root 1 0 R /Encrypt 4 0 R >>
        %%EOF
        """.trimIndent(),
      )
    }
    val encryptedRes = repository.inspectPdf(encryptedFake)
    assertTrue(encryptedRes is AppResult.Error)

    val mergeInvalid = repository.mergePdfs(listOf(corruptFile.absolutePath), "bad")
    assertTrue(mergeInvalid is AppResult.Error)

    corruptFile.delete()
    encryptedFake.delete()
  }
}

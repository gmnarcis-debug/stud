package red.line.studentsuite.feature.documents

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.docx.DocxReader
import red.line.studentsuite.core.export.domain.AcademicChapter
import red.line.studentsuite.core.export.domain.AcademicDocumentType
import red.line.studentsuite.core.export.domain.AcademicResearchDocument
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.export.pdf.PdfBinaryCodec
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.feature.documents.data.DefaultDocumentsRepository
import red.line.studentsuite.feature.documents.domain.AcademicDocumentTemplates

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentsExportTest {

  @Test
  fun `academic repository exports multi page PDF and marks DOCX as phase 5 scheduled when using pdf-only registry`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val workspaceManager = LocalWorkspaceManager(context)
    val registry = ExportEngineRegistry.createWithPdfEngine(context, workspaceManager)
    val repository = DefaultDocumentsRepository(exportRegistry = registry, workspaceManager = workspaceManager)

    assertTrue(repository.getCapabilities().pdfEngineImplemented)
    assertTrue(repository.getCapabilities().docxContractReady)

    val doc = AcademicResearchDocument(
      title = "پژوهش آفلاین سیستم‌های توزیع‌شده",
      subtitle = "گزارش آزمایشگاهی",
      studentName = "علی کریمی",
      professorName = "دکتر احمدی",
      courseName = "سیستم‌های توزیع‌شده",
      universityName = "دانشگاه صنعتی",
      academicYear = "۱۴۰۵",
      abstractText = "چکیده پژوهش درباره پردازش محلی اسناد.",
      includeTableOfContents = true,
      chapters = listOf(
        AcademicChapter(
          title = "مقدمه",
          bodyBlocks = listOf(NotebookExportBlock.Paragraph("متن فصل اول به زبان فارسی و English.")),
        ),
        AcademicChapter(
          title = "نتیجه‌گیری",
          bodyBlocks = listOf(NotebookExportBlock.Paragraph("جمع‌بندی نهایی.")),
        ),
      ),
      footnotes = listOf("پانویس اول"),
      references = listOf("Tanenbaum, Distributed Systems"),
    )

    val pdfRes = repository.exportAcademicDocument(doc, ExportFormat.PDF, PdfExportOptions())
    assertTrue(pdfRes is ExportStatus.Completed)
    val outFile = File((pdfRes as ExportStatus.Completed).outputPath)
    assertTrue(outFile.exists())
    assertTrue(PdfBinaryCodec.inspectPdf(outFile).pageCount >= 3)
    outFile.delete()

    val docxRes = repository.exportAcademicDocument(doc, ExportFormat.DOCX, PdfExportOptions())
    assertTrue(docxRes is ExportStatus.EngineScheduled)
  }

  @Test
  fun `production registry exports unified DOCX and PDF from all academic templates and persists projects`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val workspaceManager = LocalWorkspaceManager(context)
    val registry = ExportEngineRegistry.createProductionRegistry(context, workspaceManager)
    val repository = DefaultDocumentsRepository(
      exportRegistry = registry,
      workspaceManager = workspaceManager,
      context = context,
    )

    assertTrue(repository.getCapabilities().docxEngineImplemented)
    assertTrue(repository.getCapabilities().pdfEngineImplemented)

    AcademicDocumentType.entries.forEach { docType ->
      val template = AcademicDocumentTemplates.createFromType(docType)
      val saved = repository.saveProject(template)
      val loaded = repository.loadProjects()
      assertTrue(loaded.any { it.id == saved.id && it.documentType == docType })

      val academicDoc = saved.toAcademicResearchDocument()
      val docxRes = repository.exportAcademicDocument(academicDoc, ExportFormat.DOCX, PdfExportOptions())
      assertTrue(docxRes is ExportStatus.Completed)
      val docxFile = File((docxRes as ExportStatus.Completed).outputPath)
      assertTrue(docxFile.exists() && docxFile.length() > 500L)

      ZipFile(docxFile).use { zip ->
        assertNotNull(zip.getEntry("word/document.xml"))
      }

      // Verify DocxReader can parse exported DOCX back into structured sections
      val parsed = DocxReader(context).importFromUri(Uri.fromFile(docxFile))
      assertTrue(parsed is AppResult.Success)
      assertTrue((parsed as AppResult.Success).data.document.chapters.isNotEmpty())

      val pdfRes = repository.exportAcademicDocument(academicDoc, ExportFormat.PDF, PdfExportOptions())
      assertTrue(pdfRes is ExportStatus.Completed)
      val pdfFile = File((pdfRes as ExportStatus.Completed).outputPath)
      assertTrue(pdfFile.exists() && PdfBinaryCodec.inspectPdf(pdfFile).pageCount >= 1)

      val dup = repository.duplicateProject(saved.id)
      assertNotNull(dup)
      repository.deleteProject(dup!!.id)
      repository.deleteProject(saved.id)
      docxFile.delete()
      pdfFile.delete()
    }
    assertEquals(0, repository.loadProjects().size)
  }
}

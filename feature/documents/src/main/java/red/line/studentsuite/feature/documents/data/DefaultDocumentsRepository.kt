package red.line.studentsuite.feature.documents.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.docx.DocxReader
import red.line.studentsuite.core.export.domain.AcademicDocumentType
import red.line.studentsuite.core.export.domain.AcademicResearchDocument
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.feature.documents.domain.AcademicChapterDraft
import red.line.studentsuite.feature.documents.domain.DocumentProject
import red.line.studentsuite.feature.documents.domain.DocumentsCapabilities
import red.line.studentsuite.feature.documents.domain.DocumentsRepository
import red.line.studentsuite.feature.documents.domain.DocxImportSummary

class DefaultDocumentsRepository(
  private val exportRegistry: ExportEngineRegistry,
  private val workspaceManager: LocalWorkspaceManager? = null,
  private val context: Context? = null,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : DocumentsRepository {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private fun projectsDir(): File? {
    val root = workspaceManager?.workspaceRoot ?: return null
    return File(root, "_projects/documents").apply { mkdirs() }
  }

  override fun getCapabilities(): DocumentsCapabilities =
    DocumentsCapabilities(
      docxContractReady = exportRegistry.getEngine(ExportFormat.DOCX) != null,
      docxEngineImplemented = exportRegistry.getEngine(ExportFormat.DOCX)?.isImplemented == true,
      pdfEngineImplemented = exportRegistry.getEngine(ExportFormat.PDF)?.isImplemented == true,
    )

  override suspend fun loadProjects(): List<DocumentProject> =
    withContext(dispatchers.io) {
      val dir = projectsDir() ?: return@withContext emptyList()
      dir.listFiles { file -> file.isFile && file.extension == "json" }
        ?.mapNotNull { file ->
          runCatching { json.decodeFromString<DocumentProject>(file.readText(Charsets.UTF_8)) }.getOrNull()
        }
        ?.sortedByDescending { it.updatedAtMillis }
        ?: emptyList()
    }

  override suspend fun saveProject(project: DocumentProject): DocumentProject =
    withContext(dispatchers.io) {
      val updated = project.copy(updatedAtMillis = System.currentTimeMillis())
      val dir = projectsDir()
      if (dir != null) {
        val target = File(dir, "${updated.id}.json")
        val tmp = File(dir, "${updated.id}.tmp")
        tmp.writeText(json.encodeToString(updated), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
          tmp.copyTo(target, overwrite = true)
          tmp.delete()
        }
      }
      updated
    }

  override suspend fun deleteProject(projectId: String) {
    withContext(dispatchers.io) {
      val dir = projectsDir() ?: return@withContext
      File(dir, "$projectId.json").delete()
    }
  }

  override suspend fun duplicateProject(projectId: String): DocumentProject? =
    withContext(dispatchers.io) {
      val dir = projectsDir() ?: return@withContext null
      val srcFile = File(dir, "$projectId.json")
      if (!srcFile.exists()) return@withContext null
      val original = runCatching {
        json.decodeFromString<DocumentProject>(srcFile.readText(Charsets.UTF_8))
      }.getOrNull() ?: return@withContext null
      val now = System.currentTimeMillis()
      val copy = original.copy(
        id = UUID.randomUUID().toString(),
        title = "${original.title} (کپی)",
        createdAtMillis = now,
        updatedAtMillis = now,
      )
      saveProject(copy)
    }

  override suspend fun importDocxFromUri(uri: Uri): AppResult<DocxImportSummary> =
    withContext(dispatchers.io) {
      val appCtx = context ?: return@withContext AppResult.Error(
        AppError.Storage(LocalizedText("دسترسی به محتوای دستگاه در دسترس نیست.", "Context unavailable for DOCX import.")),
      )
      when (val readResult = DocxReader(appCtx, dispatchers).importFromUri(uri, fallbackTitle = "سند Word واردشده")) {
        is AppResult.Success -> {
          val imported = readResult.data
          val importedDoc = imported.document
          val chapterDrafts = importedDoc.chapters.map { ch ->
            val lines = ch.bodyBlocks.mapNotNull { block ->
              when (block) {
                is NotebookExportBlock.Heading -> "## ${block.text}"
                is NotebookExportBlock.Paragraph -> if (block.isBullet) "- ${block.text}" else block.text
                is NotebookExportBlock.Table -> block.rows.joinToString("\n") { row -> row.joinToString(" | ") }
                is NotebookExportBlock.Callout -> "${block.kind}: ${block.text}"
                is NotebookExportBlock.Formula -> block.expression
                is NotebookExportBlock.DatePageStamp -> block.label
                is NotebookExportBlock.ImageRef -> block.caption.ifBlank { null }
              }
            }
            AcademicChapterDraft(
              title = ch.title.ifBlank { "بخش واردشده" },
              bodyText = lines.joinToString("\n"),
            )
          }.ifEmpty {
            listOf(AcademicChapterDraft(title = "محتوای واردشده", bodyText = ""))
          }
          val now = System.currentTimeMillis()
          val saved = saveProject(
            DocumentProject(
              documentType = AcademicDocumentType.RESEARCH,
              title = importedDoc.title.ifBlank { "سند Word واردشده" },
              chapters = chapterDrafts,
              includeTableOfContents = chapterDrafts.size > 1,
              createdAtMillis = now,
              updatedAtMillis = now,
            ),
          )
          AppResult.Success(DocxImportSummary(project = saved, limitationNotice = imported.limitationNotice))
        }
        is AppResult.Error -> AppResult.Error(readResult.error)
        AppResult.Loading -> AppResult.Loading
      }
    }

  override suspend fun exportAcademicDocument(
    document: AcademicResearchDocument,
    format: ExportFormat,
    pdfOptions: PdfExportOptions,
  ): ExportStatus =
    withContext(dispatchers.io) {
      if (document.title.isBlank()) {
        return@withContext ExportStatus.Failed(
          AppError.Validation(
            LocalizedText("عنوان مقاله یا تحقیق نباید خالی باشد.", "Document title must not be empty."),
          ),
        )
      }
      val engine = exportRegistry.getEngine(format)
        ?: return@withContext ExportStatus.Failed(
          AppError.Export(
            LocalizedText("موتور خروجی برای این فرمت ثبت نشده است.", "No export engine registered for format."),
          ),
        )
      engine.export(
        ExportRequest(
          sourceId = "academic_${System.currentTimeMillis()}",
          title = document.title,
          format = format,
          targetFolder = WorkspaceFolder.DOCUMENTS,
          pdfOptions = pdfOptions.copy(
            author = document.studentName.ifBlank { pdfOptions.author },
          ),
          academicDocument = document,
        ),
      )
    }

  override suspend fun copyExportedToUri(sourcePath: String, destinationUri: Uri): AppResult<Long> {
    val manager = workspaceManager ?: return AppResult.Error(
      AppError.Storage(LocalizedText("مدیر فایل محلی متصل نیست.", "Local workspace manager unavailable.")),
    )
    return manager.copyFileToContentUri(File(sourcePath), destinationUri)
  }

  override fun createShareIntent(sourcePath: String, mimeType: String): AppResult<Intent> {
    val manager = workspaceManager ?: return AppResult.Error(
      AppError.Storage(LocalizedText("مدیر فایل محلی متصل نیست.", "Local workspace manager unavailable.")),
    )
    return runCatching {
      val file = File(sourcePath)
      require(file.exists() && file.isFile) { "Document output not found" }
      val resolvedMime = when {
        file.extension.equals("docx", ignoreCase = true) -> ExportFormat.DOCX.mimeType
        file.extension.equals("pdf", ignoreCase = true) -> ExportFormat.PDF.mimeType
        else -> mimeType
      }
      manager.createShareFileIntent(file, resolvedMime, file.name)
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
    )
  }
}

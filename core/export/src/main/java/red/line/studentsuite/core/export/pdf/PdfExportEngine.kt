package red.line.studentsuite.core.export.pdf

import android.content.Context
import android.net.Uri
import android.os.StatFs
import java.io.File
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.DocumentExportEngine
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager

class PdfExportEngine(
  private val context: Context,
  private val workspaceManager: LocalWorkspaceManager,
  private val fontProvider: PdfFontProvider = DefaultSystemPdfFontProvider(),
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : DocumentExportEngine {

  override val supportedFormat: ExportFormat = ExportFormat.PDF
  override val isImplemented: Boolean = true

  private val layoutRenderer = PdfLayoutRenderer(context = context, fontProvider = fontProvider)

  override suspend fun export(request: ExportRequest): ExportStatus =
    withContext(dispatchers.io) {
      if (request.format != ExportFormat.PDF) {
        return@withContext ExportStatus.Failed(
          AppError.Export(
            LocalizedText("فرمت درخواستی با موتور PDF هم‌خوانی ندارد.", "Requested format does not match PDF engine."),
          ),
        )
      }

      if (!hasMinimumFreeSpace(context.filesDir)) {
        return@withContext ExportStatus.Failed(
          AppError.Storage(
            LocalizedText(
              "فضای کافی در حافظه دستگاه برای ساخت فایل PDF وجود ندارد.",
              "Insufficient device storage available to create PDF.",
            ),
          ),
        )
      }

      val tempDir = workspaceManager.getTempExportDirectory()
      val safeFileName = workspaceManager.sanitizeFileName(request.title.ifBlank { "document" }, "pdf")
        .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
      val tempFile = File(tempDir, "draft_${System.nanoTime()}_$safeFileName")

      try {
        layoutRenderer.renderToFile(request = request, outputFile = tempFile)
        if (!tempFile.exists() || tempFile.length() < 32L) {
          throw IllegalStateException("Generated PDF file is empty or incomplete")
        }

        val finalFile = workspaceManager.resolveUniqueTargetFile(request.targetFolder, safeFileName)
        if (!tempFile.renameTo(finalFile)) {
          tempFile.copyTo(finalFile, overwrite = true)
          tempFile.delete()
        }

        // Optional simultaneous SAF output copy
        val targetUriStr = request.targetUriString
        if (!targetUriStr.isNullOrBlank()) {
          val copyRes = workspaceManager.copyFileToContentUri(finalFile, Uri.parse(targetUriStr))
          if (copyRes is AppResult.Error) {
            return@withContext ExportStatus.Failed(copyRes.error)
          }
        }

        // Best-effort cleanup of stale temp files older than 24 hours
        workspaceManager.cleanExpiredTempFiles(maxAgeMillis = 24 * 60 * 60 * 1000L)
        ExportStatus.Completed(finalFile.absolutePath)
      } catch (t: Throwable) {
        tempFile.delete()
        ExportStatus.Failed(
          AppError.Export(
            LocalizedText(
              fa = "خطا در تولید فایل PDF: ${t.localizedMessage ?: "خطای نامشخص"}",
              en = "Failed to export PDF: ${t.localizedMessage ?: "Unknown error"}",
            ),
          ),
        )
      }
    }

  private fun hasMinimumFreeSpace(dir: File): Boolean =
    runCatching {
      val stat = StatFs(dir.absolutePath)
      val statTotal = stat.totalBytes
      val freeBytes = if (statTotal > 0L) stat.availableBytes else dir.usableSpace
      if (statTotal == 0L && freeBytes <= 0L) true else freeBytes >= 512L * 1024L
    }.getOrDefault(true)
}

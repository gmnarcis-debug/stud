package red.line.studentsuite.core.export.xlsx

import android.content.Context
import android.net.Uri
import java.io.File
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.DocumentExportEngine
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.ooxml.OoxmlCommon
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager

class XlsxExportEngine(
  private val context: Context,
  private val workspaceManager: LocalWorkspaceManager,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : DocumentExportEngine {

  override val supportedFormat: ExportFormat = ExportFormat.XLSX
  override val isImplemented: Boolean = true

  private val xlsxWriter = XlsxWriter()

  override suspend fun export(request: ExportRequest): ExportStatus =
    withContext(dispatchers.io) {
      if (request.format != ExportFormat.XLSX) {
        return@withContext ExportStatus.Failed(
          AppError.Export(
            LocalizedText("فرمت درخواستی با موتور XLSX هم‌خوانی ندارد.", "Requested format does not match XLSX engine."),
          ),
        )
      }
      if (!OoxmlCommon.hasMinimumFreeSpace(context.filesDir)) {
        return@withContext ExportStatus.Failed(
          AppError.Storage(
            LocalizedText(
              "فضای کافی در حافظه دستگاه برای ساخت فایل XLSX وجود ندارد.",
              "Insufficient device storage available to create XLSX.",
            ),
          ),
        )
      }

      val tempDir = workspaceManager.getTempExportDirectory()
      val safeFileName = workspaceManager.sanitizeFileName(request.title.ifBlank { "workbook" }, "xlsx")
        .let { if (it.endsWith(".xlsx", ignoreCase = true)) it else "$it.xlsx" }
      val tempFile = File(tempDir, "draft_${System.nanoTime()}_$safeFileName")

      try {
        xlsxWriter.writeXlsx(
          request = request,
          outputFile = tempFile,
          cancelCheck = { coroutineContext.ensureActive() },
        )
        if (!tempFile.exists() || tempFile.length() < 128L) {
          throw IllegalStateException("Generated XLSX archive is incomplete")
        }

        val finalFile = workspaceManager.resolveUniqueTargetFile(request.targetFolder, safeFileName)
        if (!tempFile.renameTo(finalFile)) {
          tempFile.copyTo(finalFile, overwrite = true)
          tempFile.delete()
        }

        val targetUriStr = request.targetUriString
        if (!targetUriStr.isNullOrBlank()) {
          val copyRes = workspaceManager.copyFileToContentUri(finalFile, Uri.parse(targetUriStr))
          if (copyRes is AppResult.Error) {
            return@withContext ExportStatus.Failed(copyRes.error)
          }
        }

        workspaceManager.cleanExpiredTempFiles(maxAgeMillis = 24 * 60 * 60 * 1000L)
        ExportStatus.Completed(finalFile.absolutePath)
      } catch (t: Throwable) {
        tempFile.delete()
        ExportStatus.Failed(
          AppError.Export(
            LocalizedText(
              fa = "خطا در تولید فایل XLSX: ${t.localizedMessage ?: "خطای نامشخص"}",
              en = "Failed to export XLSX: ${t.localizedMessage ?: "Unknown error"}",
            ),
          ),
        )
      }
    }
}

package red.line.studentsuite.feature.spreadsheet.data

import android.content.Intent
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.xlsx.SpreadsheetFormulaEvaluator
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetCapabilities
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetRepository
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetWorkbook

class DefaultSpreadsheetRepository(
  private val exportRegistry: ExportEngineRegistry,
  private val workspaceManager: LocalWorkspaceManager? = null,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : SpreadsheetRepository {

  private val evaluator = SpreadsheetFormulaEvaluator()

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private fun workbooksDir(): File? {
    val root = workspaceManager?.workspaceRoot ?: return null
    return File(root, "_projects/spreadsheets").apply { mkdirs() }
  }

  override fun getCapabilities(): SpreadsheetCapabilities {
    val engine = exportRegistry.getEngine(ExportFormat.XLSX)
    return SpreadsheetCapabilities(
      xlsxContractReady = engine != null,
      xlsxEngineImplemented = engine?.isImplemented == true,
    )
  }

  override suspend fun loadWorkbooks(): List<SpreadsheetWorkbook> =
    withContext(dispatchers.io) {
      val dir = workbooksDir() ?: return@withContext emptyList()
      dir.listFiles { f -> f.isFile && f.extension == "json" }
        ?.mapNotNull { file ->
          runCatching { json.decodeFromString<SpreadsheetWorkbook>(file.readText(Charsets.UTF_8)) }.getOrNull()
        }
        ?.sortedByDescending { it.updatedAtMillis }
        ?: emptyList()
    }

  override suspend fun saveWorkbook(workbook: SpreadsheetWorkbook): SpreadsheetWorkbook =
    withContext(dispatchers.io) {
      val updated = workbook.copy(updatedAtMillis = System.currentTimeMillis())
      val dir = workbooksDir()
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

  override suspend fun duplicateWorkbook(workbookId: String): SpreadsheetWorkbook? =
    withContext(dispatchers.io) {
      val dir = workbooksDir() ?: return@withContext null
      val src = File(dir, "$workbookId.json")
      if (!src.exists()) return@withContext null
      val original = runCatching { json.decodeFromString<SpreadsheetWorkbook>(src.readText(Charsets.UTF_8)) }.getOrNull()
        ?: return@withContext null
      val now = System.currentTimeMillis()
      val copy = original.copy(
        id = UUID.randomUUID().toString(),
        title = "${original.title} (کپی)",
        createdAtMillis = now,
        updatedAtMillis = now,
      )
      saveWorkbook(copy)
    }

  override suspend fun deleteWorkbook(workbookId: String) {
    withContext(dispatchers.io) {
      val dir = workbooksDir() ?: return@withContext
      File(dir, "$workbookId.json").delete()
    }
  }

  override suspend fun exportWorkbookXlsx(workbook: SpreadsheetWorkbook): ExportStatus =
    withContext(dispatchers.io) {
      val engine = exportRegistry.getEngine(ExportFormat.XLSX)
        ?: return@withContext ExportStatus.Failed(
          AppError.Export(LocalizedText("موتور خروجی XLSX ثبت نشده است.", "XLSX export engine is not registered.")),
        )
      val exportModel = workbook.toExportWorkbook(evaluator)
      engine.export(
        ExportRequest(
          sourceId = workbook.id,
          title = workbook.title.ifBlank { "workbook" },
          format = ExportFormat.XLSX,
          targetFolder = WorkspaceFolder.SPREADSHEETS,
          workbookDocument = exportModel,
        ),
      )
    }

  override suspend fun copyExportedToUri(sourcePath: String, destinationUri: Uri): AppResult<Long> {
    val manager = workspaceManager ?: return AppResult.Error(
      AppError.Storage(LocalizedText("مدیر فایل محلی متصل نیست.", "Local workspace manager unavailable.")),
    )
    return manager.copyFileToContentUri(File(sourcePath), destinationUri)
  }

  override fun createShareIntent(sourcePath: String): AppResult<Intent> {
    val manager = workspaceManager ?: return AppResult.Error(
      AppError.Storage(LocalizedText("مدیر فایل محلی متصل نیست.", "Local workspace manager unavailable.")),
    )
    return runCatching {
      val file = File(sourcePath)
      require(file.exists() && file.isFile) { "Exported XLSX not found" }
      manager.createShareFileIntent(file, ExportFormat.XLSX.mimeType, file.name)
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
    )
  }
}

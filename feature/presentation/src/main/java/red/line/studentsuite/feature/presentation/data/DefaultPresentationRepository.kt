package red.line.studentsuite.feature.presentation.data

import android.content.Context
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
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.feature.presentation.domain.PresentationCapabilities
import red.line.studentsuite.feature.presentation.domain.PresentationDeck
import red.line.studentsuite.feature.presentation.domain.PresentationRepository

class DefaultPresentationRepository(
  private val exportRegistry: ExportEngineRegistry,
  private val workspaceManager: LocalWorkspaceManager? = null,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : PresentationRepository {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private fun decksDir(): File? {
    val root = workspaceManager?.workspaceRoot ?: return null
    return File(root, "_projects/presentations").apply { mkdirs() }
  }

  override fun getCapabilities(): PresentationCapabilities {
    val engine = exportRegistry.getEngine(ExportFormat.PPTX)
    return PresentationCapabilities(
      exportEngineReady = engine != null,
      exportEngineImplemented = engine?.isImplemented == true,
    )
  }

  override suspend fun loadDecks(): List<PresentationDeck> =
    withContext(dispatchers.io) {
      val dir = decksDir() ?: return@withContext emptyList()
      dir.listFiles { f -> f.isFile && f.extension == "json" }
        ?.mapNotNull { file ->
          runCatching { json.decodeFromString<PresentationDeck>(file.readText(Charsets.UTF_8)) }.getOrNull()
        }
        ?.sortedByDescending { it.updatedAtMillis }
        ?: emptyList()
    }

  override suspend fun saveDeck(deck: PresentationDeck): PresentationDeck =
    withContext(dispatchers.io) {
      val updated = deck.copy(updatedAtMillis = System.currentTimeMillis())
      val dir = decksDir()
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

  override suspend fun duplicateDeck(deckId: String): PresentationDeck? =
    withContext(dispatchers.io) {
      val dir = decksDir() ?: return@withContext null
      val src = File(dir, "$deckId.json")
      if (!src.exists()) return@withContext null
      val original = runCatching { json.decodeFromString<PresentationDeck>(src.readText(Charsets.UTF_8)) }.getOrNull()
        ?: return@withContext null
      val now = System.currentTimeMillis()
      val copy = original.copy(
        id = UUID.randomUUID().toString(),
        title = "${original.title} (کپی)",
        createdAtMillis = now,
        updatedAtMillis = now,
      )
      saveDeck(copy)
    }

  override suspend fun deleteDeck(deckId: String) {
    withContext(dispatchers.io) {
      val dir = decksDir() ?: return@withContext
      File(dir, "$deckId.json").delete()
    }
  }

  override suspend fun importSlideImage(uri: Uri): AppResult<String> =
    withContext(dispatchers.io) {
      val manager = workspaceManager ?: return@withContext AppResult.Error(
        AppError.Storage(LocalizedText("مدیر فایل محلی متصل نیست.", "Local workspace manager unavailable.")),
      )
      manager.importUriToMediaFile(
        uri = uri,
        folder = WorkspaceFolder.PRESENTATIONS,
      )
    }

  override suspend fun exportDeckPptx(deck: PresentationDeck): ExportStatus =
    withContext(dispatchers.io) {
      val engine = exportRegistry.getEngine(ExportFormat.PPTX)
        ?: return@withContext ExportStatus.Failed(
          AppError.Export(LocalizedText("موتور خروجی PPTX ثبت نشده است.", "PPTX engine is not registered.")),
        )
      engine.export(
        ExportRequest(
          sourceId = deck.id,
          title = deck.title.ifBlank { "presentation" },
          format = ExportFormat.PPTX,
          targetFolder = WorkspaceFolder.PRESENTATIONS,
          pdfOptions = PdfExportOptions(author = deck.author.ifBlank { "Student Suite" }),
          presentationDocument = deck.toExportDocument(),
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
      require(file.exists() && file.isFile) { "Exported PPTX not found" }
      manager.createShareFileIntent(file, ExportFormat.PPTX.mimeType, file.name)
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
    )
  }
}

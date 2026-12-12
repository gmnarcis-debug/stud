package red.line.studentsuite.feature.files.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.dao.BackupDao
import red.line.studentsuite.core.database.dao.WorkspaceContentDao
import red.line.studentsuite.core.database.entity.LocalFileEntity
import red.line.studentsuite.core.storage.preferences.UserPreferencesRepository
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.core.storage.workspace.WorkspaceStorageUsage
import red.line.studentsuite.core.storage.workspace.WorkspaceSummary
import red.line.studentsuite.feature.files.domain.BackupCreationResult
import red.line.studentsuite.feature.files.domain.BackupPreviewInfo
import red.line.studentsuite.feature.files.domain.BackupRestoreResult
import red.line.studentsuite.feature.files.domain.FileCategory
import red.line.studentsuite.feature.files.domain.FilesRepository
import red.line.studentsuite.feature.files.domain.ManagedFileEntry

class LocalFilesRepository(
  private val context: Context,
  private val workspaceContentDao: WorkspaceContentDao,
  private val backupDao: BackupDao,
  private val preferencesRepository: UserPreferencesRepository,
  private val workspaceManager: LocalWorkspaceManager,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : FilesRepository {

  private val json = Json { ignoreUnknownKeys = true }

  private val backupManager by lazy {
    BackupArchiveManager(
      context = context,
      backupDao = backupDao,
      preferencesRepository = preferencesRepository,
      workspaceManager = workspaceManager,
      dispatchers = dispatchers,
    )
  }

  override fun observeLocalFiles(): Flow<List<LocalFileEntity>> =
    workspaceContentDao.observeLocalFiles()

  override suspend fun loadWorkspaceSummary(): AppResult<WorkspaceSummary> =
    workspaceManager.initializeWorkspace()

  override suspend fun computeStorageUsage(): AppResult<WorkspaceStorageUsage> =
    workspaceManager.computeStorageUsage()

  override suspend fun loadManagedEntries(): AppResult<List<ManagedFileEntry>> =
    withContext(dispatchers.io) {
      runCatching {
        workspaceManager.initializeWorkspace()
        val dbEntities = workspaceContentDao.observeLocalFiles().first()
        val dbByResolvedPath = mutableMapOf<String, LocalFileEntity>()
        dbEntities.forEach { entity ->
          if (!entity.relativePath.startsWith("content://")) {
            val resolved = workspaceManager.resolveWorkspacePath(entity.relativePath)
            dbByResolvedPath[resolved.canonicalPath] = entity
          }
        }

        val referenceMap = buildReferencedMediaMap()
        val entries = mutableListOf<ManagedFileEntry>()
        val seenPaths = mutableSetOf<String>()

        // 1. Enumerate every real file inside the 8 managed workspace folders
        WorkspaceFolder.entries.forEach { folder ->
          workspaceManager.listManagedFiles(folder).forEach { file ->
            val canonical = file.canonicalPath
            if (seenPaths.add(canonical)) {
              val dbRow = dbByResolvedPath[canonical]
              val refReason = referenceMap[canonical]
              val mime = dbRow?.mimeType ?: inferMimeType(file.name)
              val category = inferCategory(
                fileName = file.name,
                mimeType = mime,
                folder = folder,
                dbFolderTag = dbRow?.folder,
              )
              entries.add(
                ManagedFileEntry(
                  id = canonical,
                  localFileId = dbRow?.id,
                  name = file.name,
                  pathOrUri = canonical,
                  isContentUri = false,
                  category = category,
                  mimeType = mime,
                  sizeBytes = file.length(),
                  updatedAtMillis = file.lastModified(),
                  workspaceFolder = folder,
                  isImported = dbRow?.folder == "IMPORTED",
                  isOutput = folder == WorkspaceFolder.EXPORTS ||
                    (dbRow == null && folder in setOf(WorkspaceFolder.PDFS, WorkspaceFolder.DOCUMENTS, WorkspaceFolder.SPREADSHEETS, WorkspaceFolder.PRESENTATIONS)),
                  isBrokenReference = false,
                  referencedByNotesOrStudy = refReason != null,
                  referenceReason = refReason,
                ),
              )
            }
          }
        }

        // 2. Include SAF external URI entries stored in DB
        dbEntities.filter { it.relativePath.startsWith("content://") }.forEach { entity ->
          val uri = Uri.parse(entity.relativePath)
          val readable = isContentUriReadable(uri)
          val category = inferCategory(
            fileName = entity.name,
            mimeType = entity.mimeType,
            folder = null,
            dbFolderTag = entity.folder,
          )
          entries.add(
            ManagedFileEntry(
              id = "uri_${entity.id}_${entity.relativePath}",
              localFileId = entity.id,
              name = entity.name,
              pathOrUri = entity.relativePath,
              isContentUri = true,
              category = category,
              mimeType = entity.mimeType,
              sizeBytes = entity.sizeBytes,
              updatedAtMillis = entity.updatedAtMillis,
              workspaceFolder = null,
              isImported = true,
              isOutput = false,
              isBrokenReference = !readable,
              referencedByNotesOrStudy = false,
              referenceReason = null,
            ),
          )
        }

        entries.sortedByDescending { it.updatedAtMillis }
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  override suspend fun importDocumentViaSaf(
    uri: Uri,
    copyIntoWorkspace: Boolean,
  ): AppResult<ManagedFileEntry> =
    withContext(dispatchers.io) {
      runCatching {
        if (copyIntoWorkspace) {
          val display = workspaceManager.queryDisplayName(uri) ?: "imported"
          val mime = context.contentResolver.getType(uri) ?: inferMimeType(display)
          val targetFolder = when {
            display.endsWith(".ssbackup", ignoreCase = true) -> WorkspaceFolder.BACKUPS
            display.endsWith(".pdf", ignoreCase = true) || mime == "application/pdf" -> WorkspaceFolder.PDFS
            mime.startsWith("image/") -> WorkspaceFolder.EXPORTS
            else -> WorkspaceFolder.DOCUMENTS
          }
          val imported = when (val res = workspaceManager.copyUriToWorkspace(uri, targetFolder)) {
            is AppResult.Success -> res.data
            is AppResult.Error -> return@withContext res
            AppResult.Loading -> throw IllegalStateException("Unexpected loading state")
          }
          val now = System.currentTimeMillis()
          val relPath = workspaceManager.toRelativeWorkspacePath(imported.file.absolutePath)
          val rowId = workspaceContentDao.insertLocalFile(
            LocalFileEntity(
              name = imported.displayName,
              folder = "IMPORTED",
              mimeType = imported.mimeType,
              sizeBytes = imported.sizeBytes,
              relativePath = relPath,
              updatedAtMillis = now,
            ),
          )
          ManagedFileEntry(
            id = imported.file.canonicalPath,
            localFileId = rowId,
            name = imported.displayName,
            pathOrUri = imported.file.canonicalPath,
            isContentUri = false,
            category = inferCategory(imported.displayName, imported.mimeType, targetFolder, "IMPORTED"),
            mimeType = imported.mimeType,
            sizeBytes = imported.sizeBytes,
            updatedAtMillis = now,
            workspaceFolder = targetFolder,
            isImported = true,
          )
        } else {
          runCatching {
            context.contentResolver.takePersistableUriPermission(
              uri,
              Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
          }
          if (!isContentUriReadable(uri)) {
            throw FileNotFoundException("Selected external document URI is inaccessible")
          }
          val display = workspaceManager.queryDisplayName(uri) ?: "linked_${System.currentTimeMillis()}"
          val mime = context.contentResolver.getType(uri) ?: inferMimeType(display)
          val size = queryContentSize(uri)
          val now = System.currentTimeMillis()
          val rowId = workspaceContentDao.insertLocalFile(
            LocalFileEntity(
              name = display,
              folder = "IMPORTED",
              mimeType = mime,
              sizeBytes = size,
              relativePath = uri.toString(),
              updatedAtMillis = now,
            ),
          )
          ManagedFileEntry(
            id = "uri_${rowId}_$uri",
            localFileId = rowId,
            name = display,
            pathOrUri = uri.toString(),
            isContentUri = true,
            category = inferCategory(display, mime, null, "IMPORTED"),
            mimeType = mime,
            sizeBytes = size,
            updatedAtMillis = now,
            workspaceFolder = null,
            isImported = true,
            isBrokenReference = false,
          )
        }
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = {
          AppResult.Error(
            AppError.Storage(
              message = LocalizedText(
                "وارد کردن فایل ناموفق بود: ${it.message ?: "دسترسی به فایل ممکن نیست"}",
                "Failed to import file: ${it.message ?: "Unable to read document"}",
              ),
              cause = it,
            ),
          )
        },
      )
    }

  override suspend fun exportFileToUri(
    entry: ManagedFileEntry,
    destinationUri: Uri,
  ): AppResult<Long> =
    withContext(dispatchers.io) {
      if (entry.isContentUri) {
        runCatching {
          val srcUri = Uri.parse(entry.pathOrUri)
          val inStream = context.contentResolver.openInputStream(srcUri)
            ?: throw FileNotFoundException("External URI is no longer accessible")
          var total = 0L
          inStream.use { input ->
            val outStream = context.contentResolver.openOutputStream(destinationUri)
              ?: throw IllegalStateException("Cannot open destination URI")
            outStream.use { output ->
              total = input.copyTo(output, bufferSize = 8192)
              output.flush()
            }
          }
          total
        }.fold(
          onSuccess = { AppResult.Success(it) },
          onFailure = {
            AppResult.Error(
              AppError.Storage(
                message = LocalizedText(
                  "فایل انتخاب‌شده دیگر در دسترس نیست یا خروجی گرفته نشد.",
                  "Referenced file is broken or cannot be exported.",
                ),
                cause = it,
              ),
            )
          },
        )
      } else {
        workspaceManager.copyFileToContentUri(File(entry.pathOrUri), destinationUri)
      }
    }

  override suspend fun renameFile(
    entry: ManagedFileEntry,
    newName: String,
  ): AppResult<ManagedFileEntry> =
    withContext(dispatchers.io) {
      if (entry.isContentUri) {
        return@withContext AppResult.Error(
          AppError.Validation(
            message = LocalizedText(
              "تغییر نام فایل‌های پیوندی خارجی از این بخش مجاز نیست.",
              "External SAF URI references cannot be renamed directly.",
            ),
          ),
        )
      }
      val refMap = buildReferencedMediaMap()
      val currentFile = File(entry.pathOrUri)
      val refReason = refMap[currentFile.canonicalPath]
      if (refReason != null) {
        return@withContext AppResult.Error(
          AppError.Validation(
            message = LocalizedText(
              "این تصویر در ${refReason.fa} استفاده شده است و تغییر نام آن پیوند را خراب می‌کند.",
              "This file is referenced by ${refReason.en} and cannot be renamed safely.",
            ),
          ),
        )
      }
      runCatching {
        require(currentFile.exists() && currentFile.isFile) { "Source file does not exist" }
        val origExt = currentFile.extension.ifBlank { "bin" }
        val sanitized = workspaceManager.sanitizeFileName(newName, origExt)
        val finalName = if (sanitized.contains('.')) sanitized else "$sanitized.$origExt"
        val parentDir = currentFile.parentFile ?: throw IllegalStateException("Missing parent directory")
        val targetFile = File(parentDir, finalName).canonicalFile
        require(targetFile.parentFile?.canonicalPath == parentDir.canonicalPath) {
          "Invalid file name"
        }
        if (targetFile.canonicalPath == currentFile.canonicalPath) {
          return@withContext AppResult.Success(entry)
        }
        if (targetFile.exists()) {
          throw IllegalStateException("A file with the name '$finalName' already exists")
        }
        check(currentFile.renameTo(targetFile)) { "OS failed to rename file" }
        val now = System.currentTimeMillis()
        val relPath = workspaceManager.toRelativeWorkspacePath(targetFile.canonicalPath)
        val updatedId = if (entry.localFileId != null) {
          workspaceContentDao.updateLocalFileMetadata(
            id = entry.localFileId,
            newName = finalName,
            newPath = relPath,
            updatedAtMillis = now,
          )
          entry.localFileId
        } else {
          workspaceContentDao.insertLocalFile(
            LocalFileEntity(
              name = finalName,
              folder = entry.workspaceFolder?.name ?: "DOCUMENTS",
              mimeType = inferMimeType(finalName),
              sizeBytes = targetFile.length(),
              relativePath = relPath,
              updatedAtMillis = now,
            ),
          )
        }
        entry.copy(
          id = targetFile.canonicalPath,
          localFileId = updatedId,
          name = finalName,
          pathOrUri = targetFile.canonicalPath,
          mimeType = inferMimeType(finalName),
          updatedAtMillis = now,
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = {
          AppResult.Error(
            AppError.Storage(
              message = LocalizedText(
                "تغییر نام فایل انجام نشد: ${it.message ?: "خطای نامشخص"}",
                "Failed to rename file: ${it.message ?: "Unknown error"}",
              ),
              cause = it,
            ),
          )
        },
      )
    }

  override suspend fun deleteFiles(entries: List<ManagedFileEntry>): AppResult<Int> =
    withContext(dispatchers.io) {
      if (entries.isEmpty()) return@withContext AppResult.Success(0)
      runCatching {
        val refMap = buildReferencedMediaMap()
        val blocked = entries.firstOrNull { !it.isContentUri && refMap.containsKey(File(it.pathOrUri).canonicalPath) }
        if (blocked != null) {
          val reason = refMap[File(blocked.pathOrUri).canonicalPath]!!
          return@withContext AppResult.Error(
            AppError.Validation(
              message = LocalizedText(
                "حذف «${blocked.name}» مجاز نیست چون در ${reason.fa} استفاده شده است.",
                "Cannot delete '${blocked.name}' because it is referenced in ${reason.en}.",
              ),
            ),
          )
        }

        var deletedCount = 0
        entries.forEach { entry ->
          if (entry.isContentUri) {
            entry.localFileId?.let { workspaceContentDao.deleteLocalFileById(it) }
            deletedCount++
          } else {
            val file = File(entry.pathOrUri)
            val relPath = workspaceManager.toRelativeWorkspacePath(file.canonicalPath)
            val deletedOnDisk = if (file.exists() && workspaceManager.isManagedPath(file.canonicalPath)) {
              file.delete()
            } else {
              !file.exists()
            }
            if (deletedOnDisk) {
              entry.localFileId?.let { workspaceContentDao.deleteLocalFileById(it) }
              workspaceContentDao.deleteLocalFileByPath(relPath)
              workspaceContentDao.deleteLocalFileByPath(file.absolutePath)
              deletedCount++
            }
          }
        }
        deletedCount
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = {
          AppResult.Error(
            AppError.Storage(
              message = LocalizedText(
                "حذف فایل‌ها با خطا مواجه شد: ${it.message ?: "نامشخص"}",
                "Failed to delete files: ${it.message ?: "Unknown"}",
              ),
              cause = it,
            ),
          )
        },
      )
    }

  override suspend fun cleanTempFiles(): AppResult<Int> =
    workspaceManager.cleanExpiredTempFiles(0L)

  override fun createShareIntent(entry: ManagedFileEntry): AppResult<Intent> =
    runCatching {
      if (entry.isContentUri) {
        val uri = Uri.parse(entry.pathOrUri)
        if (!isContentUriReadable(uri)) {
          throw FileNotFoundException("Linked external URI is broken or inaccessible")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
          type = entry.mimeType
          putExtra(Intent.EXTRA_STREAM, uri)
          putExtra(Intent.EXTRA_SUBJECT, entry.name)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(intent, entry.name)
      } else {
        val file = File(entry.pathOrUri)
        require(file.exists() && file.isFile) { "File not found" }
        workspaceManager.createShareFileIntent(file, entry.mimeType, entry.name)
      }
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = {
        AppResult.Error(
          AppError.Storage(
            message = LocalizedText(
              "فایل برای اشتراک‌گذاری در دسترس نیست.",
              "File is missing or inaccessible for sharing.",
            ),
            cause = it,
          ),
        )
      },
    )

  override fun createOpenExternalIntent(entry: ManagedFileEntry): AppResult<Intent> =
    runCatching {
      if (entry.isContentUri) {
        val uri = Uri.parse(entry.pathOrUri)
        if (!isContentUriReadable(uri)) {
          throw FileNotFoundException("Linked external URI is broken or inaccessible")
        }
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, entry.mimeType)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      } else {
        val file = File(entry.pathOrUri)
        require(file.exists() && file.isFile) { "File not found" }
        workspaceManager.createOpenFileIntent(file, entry.mimeType)
      }
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = {
        AppResult.Error(
          AppError.Storage(
            message = LocalizedText(
              "فایل قابل باز کردن نیست یا مرجع آن نامعتبر شده است.",
              "File is missing or its external reference is broken.",
            ),
            cause = it,
          ),
        )
      },
    )

  override suspend fun createBackup(
    password: String?,
    appVersionName: String,
    destinationUri: Uri?,
  ): AppResult<BackupCreationResult> {
    val result = backupManager.createBackup(
      password = password,
      appVersionName = appVersionName,
      destinationUri = destinationUri,
    )
    if (result is AppResult.Success) {
      val rel = workspaceManager.toRelativeWorkspacePath(result.data.filePath)
      workspaceContentDao.insertLocalFile(
        LocalFileEntity(
          name = result.data.fileName,
          folder = WorkspaceFolder.BACKUPS.name,
          mimeType = "application/octet-stream",
          sizeBytes = result.data.sizeBytes,
          relativePath = rel,
          updatedAtMillis = System.currentTimeMillis(),
        ),
      )
    }
    return result
  }

  override suspend fun inspectBackup(uri: Uri): AppResult<BackupPreviewInfo> =
    backupManager.inspectBackup(uri)

  override suspend fun restoreBackup(
    uri: Uri,
    password: String?,
    createSafetyBackupFirst: Boolean,
    appVersionName: String,
  ): AppResult<BackupRestoreResult> =
    backupManager.restoreBackup(
      uri = uri,
      password = password,
      createSafetyBackupFirst = createSafetyBackupFirst,
      appVersionName = appVersionName,
    )

  private suspend fun buildReferencedMediaMap(): Map<String, LocalizedText> {
    val refs = mutableMapOf<String, LocalizedText>()
    backupDao.getAllNotes().forEach { note ->
      val path = note.coverImagePath
      if (!path.isNullOrBlank()) {
        runCatching {
          val resolved = workspaceManager.resolveWorkspacePath(path).canonicalPath
          refs[resolved] = LocalizedText("جلد دفترچه «${note.title}»", "notebook cover '${note.title}'")
        }
      }
    }
    backupDao.getAllNotebookPages().forEach { page ->
      if (page.blocksJson.contains("localPath")) {
        collectLocalPathsFromBlocksJson(page.blocksJson).forEach { localPath ->
          runCatching {
            val resolved = workspaceManager.resolveWorkspacePath(localPath).canonicalPath
            refs[resolved] = LocalizedText("صفحه جزوه «${page.title}»", "note page '${page.title}'")
          }
        }
      }
    }
    backupDao.getAllFlashcards().forEach { card ->
      val path = card.imagePath
      if (!path.isNullOrBlank()) {
        runCatching {
          val resolved = workspaceManager.resolveWorkspacePath(path).canonicalPath
          refs[resolved] = LocalizedText("فلش‌کارت «${card.frontText.take(24)}»", "flashcard '${card.frontText.take(24)}'")
        }
      }
    }
    return refs
  }

  private fun collectLocalPathsFromBlocksJson(rawJson: String): List<String> =
    runCatching {
      val acc = mutableListOf<String>()
      fun walk(el: JsonElement) {
        when (el) {
          is JsonArray -> el.forEach { walk(it) }
          is JsonObject -> {
            (el["localPath"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }?.let { acc.add(it) }
            el.values.forEach { walk(it) }
          }
          else -> Unit
        }
      }
      walk(json.parseToJsonElement(rawJson))
      acc
    }.getOrDefault(emptyList())

  private fun isContentUriReadable(uri: Uri): Boolean =
    runCatching {
      val resolver = context.contentResolver
      if (uri.scheme == "content") {
        val afd = resolver.openAssetFileDescriptor(uri, "r")
        if (afd != null) {
          afd.use { true }
        } else {
          resolver.openInputStream(uri)?.use { stream -> stream.available() > 0 } ?: false
        }
      } else {
        resolver.openInputStream(uri)?.use { true } ?: false
      }
    }.getOrDefault(false)

  private fun queryContentSize(uri: Uri): Long =
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        val idx = c.getColumnIndex(OpenableColumns.SIZE)
        if (idx >= 0 && c.moveToFirst()) c.getLong(idx) else 0L
      } ?: 0L
    }.getOrDefault(0L)

  private fun inferMimeType(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
      "pdf" -> "application/pdf"
      "ssbackup" -> "application/octet-stream"
      "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
      "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
      "png" -> "image/png"
      "jpg", "jpeg" -> "image/jpeg"
      "webp" -> "image/webp"
      else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
  }

  private fun inferCategory(
    fileName: String,
    mimeType: String,
    folder: WorkspaceFolder?,
    dbFolderTag: String?,
  ): FileCategory {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
      ext == "ssbackup" || folder == WorkspaceFolder.BACKUPS || dbFolderTag == WorkspaceFolder.BACKUPS.name ->
        FileCategory.BACKUPS
      ext == "pdf" || mimeType == "application/pdf" -> FileCategory.PDF
      ext in setOf("doc", "docx", "txt", "rtf", "md", "odt") -> FileCategory.DOCUMENTS
      ext in setOf("xls", "xlsx", "csv", "ods") -> FileCategory.SPREADSHEETS
      ext in setOf("ppt", "pptx", "odp") -> FileCategory.PRESENTATIONS
      mimeType.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp", "bmp") -> FileCategory.IMAGES
      dbFolderTag == "IMPORTED" -> FileCategory.IMPORTED
      folder == WorkspaceFolder.EXPORTS -> FileCategory.OUTPUTS
      else -> FileCategory.DOCUMENTS
    }
  }
}

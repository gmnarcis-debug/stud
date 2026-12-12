package red.line.studentsuite.core.storage.workspace

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult

enum class WorkspaceFolder(
  val dirName: String,
  val label: LocalizedText,
) {
  NOTES("notes", LocalizedText("جزوه‌ها", "Notes")),
  PRESENTATIONS("presentations", LocalizedText("ارائه‌ها", "Presentations")),
  DOCUMENTS("documents", LocalizedText("مقالات و تحقیق", "Documents")),
  SPREADSHEETS("spreadsheets", LocalizedText("کاربرگ‌ها", "Spreadsheets")),
  PDFS("pdfs", LocalizedText("فایل‌های PDF", "PDF Files")),
  STUDY("study", LocalizedText("مطالعه و فلش‌کارت", "Study Media")),
  EXPORTS("exports", LocalizedText("خروجی‌ها", "Exports")),
  BACKUPS("backups", LocalizedText("پشتیبان‌ها", "Backups")),
}

data class WorkspaceSummary(
  val rootPath: String,
  val folderCounts: Map<WorkspaceFolder, Int>,
  val totalBytes: Long,
)

data class WorkspaceStorageUsage(
  val managedBytes: Long,
  val managedFileCount: Int,
  val tempBytes: Long,
  val tempFileCount: Int,
  val folderBytes: Map<WorkspaceFolder, Long>,
)

data class ImportedSafFile(
  val file: File,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
)

class LocalWorkspaceManager(
  private val context: Context,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) {
  val workspaceRoot: File
    get() = File(context.filesDir, "student_suite_workspace")

  val tempRoot: File
    get() = File(context.cacheDir, "student_suite_temp")

  fun getTempExportDirectory(): File =
    File(tempRoot, "pdf_exports").apply { if (!exists()) mkdirs() }

  fun getScanTempDirectory(): File =
    File(tempRoot, "camera_scans").apply { if (!exists()) mkdirs() }

  fun getBackupTempDirectory(): File =
    File(tempRoot, "backup_staging").apply { if (!exists()) mkdirs() }

  suspend fun initializeWorkspace(): AppResult<WorkspaceSummary> =
    withContext(dispatchers.io) {
      runCatching {
        if (!workspaceRoot.exists()) {
          workspaceRoot.mkdirs()
        }
        val counts = mutableMapOf<WorkspaceFolder, Int>()
        var totalSize = 0L
        WorkspaceFolder.entries.forEach { folder ->
          val dir = File(workspaceRoot, folder.dirName)
          if (!dir.exists()) {
            dir.mkdirs()
          }
          val files = collectFiles(dir)
          counts[folder] = files.size
          totalSize += files.sumOf { it.length() }
        }
        WorkspaceSummary(
          rootPath = workspaceRoot.absolutePath,
          folderCounts = counts,
          totalBytes = totalSize,
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  suspend fun computeStorageUsage(): AppResult<WorkspaceStorageUsage> =
    withContext(dispatchers.io) {
      runCatching {
        if (!workspaceRoot.exists()) workspaceRoot.mkdirs()
        var managedBytes = 0L
        var managedCount = 0
        val folderBytes = mutableMapOf<WorkspaceFolder, Long>()
        WorkspaceFolder.entries.forEach { folder ->
          val dir = getFolderDirectory(folder)
          val files = collectFiles(dir)
          val bytes = files.sumOf { it.length() }
          folderBytes[folder] = bytes
          managedBytes += bytes
          managedCount += files.size
        }
        val tempFiles = if (tempRoot.exists()) collectFiles(tempRoot) else emptyList()
        WorkspaceStorageUsage(
          managedBytes = managedBytes,
          managedFileCount = managedCount,
          tempBytes = tempFiles.sumOf { it.length() },
          tempFileCount = tempFiles.size,
          folderBytes = folderBytes,
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  suspend fun cleanExpiredTempFiles(maxAgeMillis: Long = 0L): AppResult<Int> =
    withContext(dispatchers.io) {
      runCatching {
        val cutoff = System.currentTimeMillis() - maxAgeMillis.coerceAtLeast(0L)
        var removed = 0
        if (tempRoot.exists()) {
          collectFiles(tempRoot).forEach { file ->
            if (maxAgeMillis <= 0L || file.lastModified() <= cutoff) {
              if (file.delete()) removed++
            }
          }
        }
        // Clean legacy cache pdf_temp directory if any
        val legacyCache = File(context.cacheDir, "pdf_temp")
        if (legacyCache.exists()) {
          collectFiles(legacyCache).forEach { file ->
            if (maxAgeMillis <= 0L || file.lastModified() <= cutoff) {
              if (file.delete()) removed++
            }
          }
        }
        removed
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  fun getFolderDirectory(folder: WorkspaceFolder): File {
    val dir = File(workspaceRoot, folder.dirName)
    if (!dir.exists()) {
      dir.mkdirs()
    }
    return dir
  }

  fun sanitizeFileName(raw: String, defaultExt: String = "pdf"): String {
    val cleanBase = raw
      .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
      .trim()
      .trim('.')
      .ifBlank { "student_suite_${System.currentTimeMillis()}" }
    val safeExt = defaultExt.trim().trimStart('.').ifBlank { "bin" }
    return if (cleanBase.contains('.')) {
      cleanBase.take(120)
    } else {
      "${cleanBase.take(100)}.$safeExt"
    }
  }

  fun resolveUniqueTargetFile(folder: WorkspaceFolder, desiredFileName: String): File {
    val dir = getFolderDirectory(folder).canonicalFile
    val safeName = sanitizeFileName(desiredFileName, desiredFileName.substringAfterLast('.', "bin"))
    val dotIdx = safeName.lastIndexOf('.')
    val base = if (dotIdx > 0) safeName.substring(0, dotIdx) else safeName
    val ext = if (dotIdx > 0) safeName.substring(dotIdx) else ""
    var candidate = File(dir, safeName).canonicalFile
    var counter = 1
    while (candidate.exists()) {
      candidate = File(dir, "${base}_$counter$ext").canonicalFile
      counter++
    }
    require(candidate.path.startsWith(dir.path)) { "Path escapes workspace folder" }
    return candidate
  }

  suspend fun copyFileToWorkspace(
    source: File,
    folder: WorkspaceFolder,
    desiredFileName: String = source.name,
  ): AppResult<File> =
    withContext(dispatchers.io) {
      runCatching {
        require(source.exists() && source.isFile) { "Source file does not exist" }
        val dest = resolveUniqueTargetFile(folder, desiredFileName)
        FileInputStream(source).use { inStream ->
          FileOutputStream(dest).use { outStream ->
            inStream.copyTo(outStream, bufferSize = 8192)
            outStream.flush()
          }
        }
        dest
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  suspend fun copyUriToWorkspace(
    uri: Uri,
    folder: WorkspaceFolder,
    fallbackBaseName: String = "imported",
    defaultExt: String = "bin",
  ): AppResult<ImportedSafFile> =
    withContext(dispatchers.io) {
      runCatching {
        val resolver = context.contentResolver
        val resolvedMime = resolver.getType(uri)
          ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(defaultExt)
          ?: "application/octet-stream"
        var displayName = queryDisplayName(uri)
        if (displayName.isNullOrBlank()) {
          val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime)
            ?.takeIf { it.isNotBlank() }
            ?: defaultExt
          displayName = "${fallbackBaseName}_${UUID.randomUUID().toString().take(8)}.$extFromMime"
        }
        val dest = resolveUniqueTargetFile(folder, displayName)
        resolver.openInputStream(uri)?.use { inStream ->
          FileOutputStream(dest).use { outStream ->
            inStream.copyTo(outStream, bufferSize = 8192)
            outStream.flush()
          }
        } ?: throw IllegalStateException("Unable to open selected document stream")
        ImportedSafFile(
          file = dest,
          displayName = dest.name,
          mimeType = resolvedMime,
          sizeBytes = dest.length(),
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  suspend fun copyFileToContentUri(
    sourceFile: File,
    targetUri: Uri,
  ): AppResult<Long> =
    withContext(dispatchers.io) {
      runCatching {
        require(sourceFile.exists() && sourceFile.isFile) { "Source file missing" }
        context.contentResolver.openOutputStream(targetUri)?.use { outStream ->
          FileInputStream(sourceFile).use { inStream ->
            inStream.copyTo(outStream, bufferSize = 8192)
          }
          outStream.flush()
        } ?: throw IllegalStateException("Unable to open destination URI for writing")
        sourceFile.length()
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  fun queryDisplayName(uri: Uri): String? {
    if (uri.scheme == "file") {
      return uri.lastPathSegment
    }
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
      }
    }.getOrNull()
  }

  fun isManagedPath(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    return runCatching {
      val candidate = File(path).canonicalFile
      val root = workspaceRoot.canonicalFile
      candidate.path == root.path || candidate.path.startsWith(root.path + File.separator)
    }.getOrDefault(false)
  }

  fun toRelativeWorkspacePath(absolutePath: String): String {
    val root = workspaceRoot.canonicalFile
    val target = File(absolutePath).canonicalFile
    return if (target.path.startsWith(root.path + File.separator)) {
      target.relativeTo(root).path
    } else {
      absolutePath
    }
  }

  fun resolveWorkspacePath(pathOrRelative: String): File {
    val file = File(pathOrRelative)
    if (file.isAbsolute) return file
    return File(workspaceRoot, pathOrRelative)
  }

  fun getFileProviderUri(file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

  fun createShareFileIntent(file: File, mimeType: String, chooserTitle: String = file.name): Intent {
    val uri = getFileProviderUri(file)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, file.name)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(intent, chooserTitle)
  }

  fun createOpenFileIntent(file: File, mimeType: String): Intent {
    val uri = getFileProviderUri(file)
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, mimeType)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }

  fun createSafOpenDocumentIntent(mimeTypes: Array<String> = arrayOf("*/*")): Intent =
    Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "*/*"
      putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
    }

  fun createSafExportDocumentIntent(
    suggestedFileName: String,
    mimeType: String,
  ): Intent =
    Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = mimeType
      putExtra(Intent.EXTRA_TITLE, suggestedFileName)
    }

  suspend fun importUriToMediaFile(
    uri: Uri,
    folder: WorkspaceFolder = WorkspaceFolder.NOTES,
  ): AppResult<String> =
    withContext(dispatchers.io) {
      runCatching {
        val mediaDir = File(getFolderDirectory(folder), "media").apply {
          if (!exists()) mkdirs()
        }
        val mime = context.contentResolver.getType(uri)
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
          ?.takeIf { it.isNotBlank() }
          ?: "jpg"
        val destFile = File(mediaDir, "media_${UUID.randomUUID()}.$ext")
        val input = context.contentResolver.openInputStream(uri)
          ?: throw IllegalStateException("Unable to open selected media stream")
        input.use { inStream ->
          destFile.outputStream().use { outStream ->
            inStream.copyTo(outStream, bufferSize = 8192)
          }
        }
        destFile.absolutePath
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  suspend fun deleteMediaFileIfManaged(path: String?) {
    if (path.isNullOrBlank()) return
    withContext(dispatchers.io) {
      runCatching {
        val candidate = File(path).canonicalFile
        val root = workspaceRoot.canonicalFile
        if (candidate.path.startsWith(root.path + File.separator) && candidate.exists()) {
          candidate.delete()
        }
      }
    }
  }

  fun listManagedFiles(folder: WorkspaceFolder): List<File> =
    collectFiles(getFolderDirectory(folder))

  private fun collectFiles(dir: File): List<File> {
    if (!dir.exists() || !dir.isDirectory) return emptyList()
    val acc = mutableListOf<File>()
    dir.listFiles()?.forEach { child ->
      if (child.isFile) {
        acc.add(child)
      } else if (child.isDirectory) {
        acc.addAll(collectFiles(child))
      }
    }
    return acc
  }
}

package red.line.studentsuite.feature.files.domain

import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.Flow
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.entity.LocalFileEntity
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.core.storage.workspace.WorkspaceStorageUsage
import red.line.studentsuite.core.storage.workspace.WorkspaceSummary

enum class FileCategory(val label: LocalizedText) {
  ALL(LocalizedText("همه", "All")),
  PDF(LocalizedText("PDF", "PDF")),
  DOCUMENTS(LocalizedText("اسناد", "Documents")),
  SPREADSHEETS(LocalizedText("کاربرگ", "Spreadsheets")),
  PRESENTATIONS(LocalizedText("ارائه", "Presentations")),
  IMAGES(LocalizedText("تصاویر", "Images")),
  IMPORTED(LocalizedText("واردشده", "Imported")),
  OUTPUTS(LocalizedText("خروجی‌ها", "Outputs")),
  BACKUPS(LocalizedText("پشتیبان‌ها", "Backups")),
}

enum class FileSortOption(val label: LocalizedText) {
  DATE_DESC(LocalizedText("جدیدترین", "Newest")),
  NAME_ASC(LocalizedText("نام الفبایی", "Name (A–Z)")),
  SIZE_DESC(LocalizedText("حجم بیشتر", "Largest")),
  TYPE(LocalizedText("نوع فایل", "File Type")),
}

data class ManagedFileEntry(
  val id: String,
  val localFileId: Long? = null,
  val name: String,
  val pathOrUri: String,
  val isContentUri: Boolean = false,
  val category: FileCategory,
  val mimeType: String,
  val sizeBytes: Long,
  val updatedAtMillis: Long,
  val workspaceFolder: WorkspaceFolder? = null,
  val isImported: Boolean = false,
  val isOutput: Boolean = false,
  val isBrokenReference: Boolean = false,
  val referencedByNotesOrStudy: Boolean = false,
  val referenceReason: LocalizedText? = null,
)

data class BackupPreviewInfo(
  val fileName: String,
  val formatVersion: Int,
  val createdAtMillis: Long,
  val appVersionName: String,
  val isEncrypted: Boolean,
  val checksumValid: Boolean,
  val isVersionCompatible: Boolean,
  val itemCounts: Map<String, Int>,
  val mediaFileCount: Int,
)

data class BackupCreationResult(
  val filePath: String,
  val fileName: String,
  val sizeBytes: Long,
  val itemCountTotal: Int,
  val mediaFileCount: Int,
  val isEncrypted: Boolean,
)

data class BackupRestoreResult(
  val restoredItemTotal: Int,
  val restoredMediaCount: Int,
  val safetyBackupPath: String? = null,
)

data class FilesOverview(
  val workspaceSummary: WorkspaceSummary? = null,
  val storageUsage: WorkspaceStorageUsage? = null,
  val localFiles: List<LocalFileEntity> = emptyList(),
  val managedEntries: List<ManagedFileEntry> = emptyList(),
  val folders: List<WorkspaceFolder> = WorkspaceFolder.entries,
)

interface FilesRepository {
  fun observeLocalFiles(): Flow<List<LocalFileEntity>>

  suspend fun loadWorkspaceSummary(): AppResult<WorkspaceSummary>

  suspend fun computeStorageUsage(): AppResult<WorkspaceStorageUsage>

  suspend fun loadManagedEntries(): AppResult<List<ManagedFileEntry>>

  suspend fun importDocumentViaSaf(
    uri: Uri,
    copyIntoWorkspace: Boolean = true,
  ): AppResult<ManagedFileEntry>

  suspend fun exportFileToUri(
    entry: ManagedFileEntry,
    destinationUri: Uri,
  ): AppResult<Long>

  suspend fun renameFile(
    entry: ManagedFileEntry,
    newName: String,
  ): AppResult<ManagedFileEntry>

  suspend fun deleteFiles(
    entries: List<ManagedFileEntry>,
  ): AppResult<Int>

  suspend fun cleanTempFiles(): AppResult<Int>

  fun createShareIntent(entry: ManagedFileEntry): AppResult<Intent>

  fun createOpenExternalIntent(entry: ManagedFileEntry): AppResult<Intent>

  suspend fun createBackup(
    password: String? = null,
    appVersionName: String = "1.0.0",
    destinationUri: Uri? = null,
  ): AppResult<BackupCreationResult>

  suspend fun inspectBackup(uri: Uri): AppResult<BackupPreviewInfo>

  suspend fun restoreBackup(
    uri: Uri,
    password: String? = null,
    createSafetyBackupFirst: Boolean = true,
    appVersionName: String = "1.0.0",
  ): AppResult<BackupRestoreResult>
}

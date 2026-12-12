package red.line.studentsuite.feature.files.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.storage.workspace.WorkspaceStorageUsage
import red.line.studentsuite.core.storage.workspace.WorkspaceSummary
import red.line.studentsuite.feature.files.domain.BackupCreationResult
import red.line.studentsuite.feature.files.domain.BackupPreviewInfo
import red.line.studentsuite.feature.files.domain.BackupRestoreResult
import red.line.studentsuite.feature.files.domain.FileCategory
import red.line.studentsuite.feature.files.domain.FileSortOption
import red.line.studentsuite.feature.files.domain.FilesOverview
import red.line.studentsuite.feature.files.domain.FilesRepository
import red.line.studentsuite.feature.files.domain.ManagedFileEntry

enum class FilesSectionTab(val label: LocalizedText) {
  FILES(LocalizedText("فایل‌ها و پوشه‌ها", "Files & Folders")),
  BACKUP(LocalizedText("پشتیبان‌گیری و بازیابی", "Backup & Restore")),
}

data class FilesUiState(
  val activeTab: FilesSectionTab = FilesSectionTab.FILES,
  val overview: FilesOverview = FilesOverview(),
  val selectedCategory: FileCategory = FileCategory.ALL,
  val sortOption: FileSortOption = FileSortOption.DATE_DESC,
  val searchQuery: String = "",
  val selectedEntryIds: Set<String> = emptySet(),
  val filteredEntries: List<ManagedFileEntry> = emptyList(),
  val isBusy: Boolean = false,
  val statusMessage: LocalizedText? = null,
  val errorMessage: LocalizedText? = null,
  val backupPreview: BackupPreviewInfo? = null,
  val pendingRestoreUri: Uri? = null,
  val lastCreatedBackup: BackupCreationResult? = null,
  val lastRestoreResult: BackupRestoreResult? = null,
)

class FilesViewModel(
  private val repository: FilesRepository,
) : ViewModel() {

  private val activeTabState = MutableStateFlow(FilesSectionTab.FILES)
  private val workspaceSummaryState = MutableStateFlow<WorkspaceSummary?>(null)
  private val storageUsageState = MutableStateFlow<WorkspaceStorageUsage?>(null)
  private val managedEntriesState = MutableStateFlow<List<ManagedFileEntry>>(emptyList())
  private val categoryState = MutableStateFlow(FileCategory.ALL)
  private val sortState = MutableStateFlow(FileSortOption.DATE_DESC)
  private val searchState = MutableStateFlow("")
  private val selectionState = MutableStateFlow<Set<String>>(emptySet())
  private val busyState = MutableStateFlow(false)
  private val statusState = MutableStateFlow<LocalizedText?>(null)
  private val errorState = MutableStateFlow<LocalizedText?>(null)
  private val backupPreviewState = MutableStateFlow<BackupPreviewInfo?>(null)
  private val pendingRestoreUriState = MutableStateFlow<Uri?>(null)
  private val lastCreatedBackupState = MutableStateFlow<BackupCreationResult?>(null)
  private val lastRestoreResultState = MutableStateFlow<BackupRestoreResult?>(null)

  init {
    refreshWorkspace()
  }

  private val filterParamsFlow = combine(
    categoryState,
    sortState,
    searchState,
    selectionState,
  ) { category, sort, query, selected ->
    FilterParams(category, sort, query, selected)
  }

  private val feedbackParamsFlow = combine(
    busyState,
    statusState,
    errorState,
    backupPreviewState,
    pendingRestoreUriState,
  ) { busy, status, error, preview, pendingUri ->
    FeedbackParams(busy, status, error, preview, pendingUri)
  }

  private val backupOutcomeFlow = combine(
    lastCreatedBackupState,
    lastRestoreResultState,
  ) { created, restored ->
    created to restored
  }

  val uiState: StateFlow<FilesUiState> =
    combine(
      combine(
        activeTabState,
        workspaceSummaryState,
        storageUsageState,
        managedEntriesState,
        repository.observeLocalFiles(),
      ) { tab, summary, usage, entries, localFiles ->
        OverviewBundle(tab, summary, usage, entries, localFiles)
      },
      filterParamsFlow,
      feedbackParamsFlow,
      backupOutcomeFlow,
    ) { overviewBundle, filter, feedback, backupOutcome ->
      val filtered = filterAndSortEntries(
        entries = overviewBundle.entries,
        category = filter.category,
        sortOption = filter.sort,
        query = filter.query,
      )
      FilesUiState(
        activeTab = overviewBundle.tab,
        overview = FilesOverview(
          workspaceSummary = overviewBundle.summary,
          storageUsage = overviewBundle.usage,
          localFiles = overviewBundle.localFiles,
          managedEntries = overviewBundle.entries,
        ),
        selectedCategory = filter.category,
        sortOption = filter.sort,
        searchQuery = filter.query,
        selectedEntryIds = filter.selectedIds,
        filteredEntries = filtered,
        isBusy = feedback.busy,
        statusMessage = feedback.status,
        errorMessage = feedback.error,
        backupPreview = feedback.preview,
        pendingRestoreUri = feedback.pendingUri,
        lastCreatedBackup = backupOutcome.first,
        lastRestoreResult = backupOutcome.second,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = FilesUiState(),
    )

  fun refreshWorkspace() {
    viewModelScope.launch {
      when (val summaryRes = repository.loadWorkspaceSummary()) {
        is AppResult.Success -> workspaceSummaryState.value = summaryRes.data
        is AppResult.Error -> errorState.value = summaryRes.error.message
        AppResult.Loading -> Unit
      }
      when (val usageRes = repository.computeStorageUsage()) {
        is AppResult.Success -> storageUsageState.value = usageRes.data
        is AppResult.Error -> Unit
        AppResult.Loading -> Unit
      }
      when (val entriesRes = repository.loadManagedEntries()) {
        is AppResult.Success -> managedEntriesState.value = entriesRes.data
        is AppResult.Error -> errorState.value = entriesRes.error.message
        AppResult.Loading -> Unit
      }
    }
  }

  fun setActiveTab(tab: FilesSectionTab) {
    activeTabState.value = tab
  }

  fun setCategory(category: FileCategory) {
    categoryState.value = category
    selectionState.value = emptySet()
  }

  fun setSortOption(sort: FileSortOption) {
    sortState.value = sort
  }

  fun setSearchQuery(query: String) {
    searchState.value = query
  }

  fun toggleEntrySelection(entryId: String) {
    val current = selectionState.value.toMutableSet()
    if (!current.add(entryId)) current.remove(entryId)
    selectionState.value = current
  }

  fun selectAllVisible() {
    selectionState.value = uiState.value.filteredEntries.map { it.id }.toSet()
  }

  fun clearSelection() {
    selectionState.value = emptySet()
  }

  fun clearMessages() {
    statusState.value = null
    errorState.value = null
  }

  fun importFromSaf(uri: Uri, copyIntoWorkspace: Boolean = true) {
    viewModelScope.launch {
      busyState.value = true
      errorState.value = null
      when (val res = repository.importDocumentViaSaf(uri, copyIntoWorkspace)) {
        is AppResult.Success -> {
          statusState.value = LocalizedText(
            "فایل «${res.data.name}» با موفقیت وارد شد.",
            "Imported '${res.data.name}'.",
          )
          refreshWorkspace()
        }
        is AppResult.Error -> errorState.value = res.error.message
        AppResult.Loading -> Unit
      }
      busyState.value = false
    }
  }

  fun exportFileToUri(entry: ManagedFileEntry, destinationUri: Uri) {
    viewModelScope.launch {
      busyState.value = true
      errorState.value = null
      when (val res = repository.exportFileToUri(entry, destinationUri)) {
        is AppResult.Success -> {
          statusState.value = LocalizedText(
            "کپی فایل با موفقیت در مسیر انتخابی ذخیره شد.",
            "Saved copy to selected destination.",
          )
        }
        is AppResult.Error -> errorState.value = res.error.message
        AppResult.Loading -> Unit
      }
      busyState.value = false
    }
  }

  fun renameFile(entry: ManagedFileEntry, newName: String) {
    viewModelScope.launch {
      busyState.value = true
      errorState.value = null
      when (val res = repository.renameFile(entry, newName)) {
        is AppResult.Success -> {
          statusState.value = LocalizedText(
            "نام فایل به «${res.data.name}» تغییر یافت.",
            "Renamed file to '${res.data.name}'.",
          )
          refreshWorkspace()
        }
        is AppResult.Error -> errorState.value = res.error.message
        AppResult.Loading -> Unit
      }
      busyState.value = false
    }
  }

  fun deleteEntries(entries: List<ManagedFileEntry>) {
    viewModelScope.launch {
      busyState.value = true
      errorState.value = null
      when (val res = repository.deleteFiles(entries)) {
        is AppResult.Success -> {
          selectionState.value = emptySet()
          statusState.value = LocalizedText(
            "${res.data} فایل حذف شد.",
            "Deleted ${res.data} file(s).",
          )
          refreshWorkspace()
        }
        is AppResult.Error -> errorState.value = res.error.message
        AppResult.Loading -> Unit
      }
      busyState.value = false
    }
  }

  fun cleanTempFiles() {
    viewModelScope.launch {
      busyState.value = true
      errorState.value = null
      when (val res = repository.cleanTempFiles()) {
        is AppResult.Success -> {
          statusState.value = LocalizedText(
            "${res.data} فایل موقت پاک‌سازی شد.",
            "Cleaned ${res.data} temporary file(s).",
          )
          refreshWorkspace()
        }
        is AppResult.Error -> errorState.value = res.error.message
        AppResult.Loading -> Unit
      }
      busyState.value = false
    }
  }

  fun buildShareIntent(entry: ManagedFileEntry): Intent? =
    when (val res = repository.createShareIntent(entry)) {
      is AppResult.Success -> res.data
      is AppResult.Error -> {
        errorState.value = res.error.message
        null
      }
      AppResult.Loading -> null
    }

  fun buildOpenIntent(entry: ManagedFileEntry): Intent? =
    when (val res = repository.createOpenExternalIntent(entry)) {
      is AppResult.Success -> res.data
      is AppResult.Error -> {
        errorState.value = res.error.message
        null
      }
      AppResult.Loading -> null
    }

  fun createBackup(
    password: String?,
    appVersionName: String = "1.0.0",
    destinationUri: Uri? = null,
  ) {
    if (busyState.value) return
    viewModelScope.launch {
      busyState.value = true
      errorState.value = null
      when (val res = repository.createBackup(password, appVersionName, destinationUri)) {
        is AppResult.Success -> {
          lastCreatedBackupState.value = res.data
          statusState.value = LocalizedText(
            "نسخه پشتیبان «${res.data.fileName}» ساخته شد (${res.data.itemCountTotal} مورد).",
            "Backup '${res.data.fileName}' created (${res.data.itemCountTotal} items).",
          )
          refreshWorkspace()
        }
        is AppResult.Error -> errorState.value = res.error.message
        AppResult.Loading -> Unit
      }
      busyState.value = false
    }
  }

  fun inspectBackupUri(uri: Uri) {
    viewModelScope.launch {
      busyState.value = true
      errorState.value = null
      when (val res = repository.inspectBackup(uri)) {
        is AppResult.Success -> {
          pendingRestoreUriState.value = uri
          backupPreviewState.value = res.data
        }
        is AppResult.Error -> {
          pendingRestoreUriState.value = null
          backupPreviewState.value = null
          errorState.value = res.error.message
        }
        AppResult.Loading -> Unit
      }
      busyState.value = false
    }
  }

  fun dismissBackupPreview() {
    pendingRestoreUriState.value = null
    backupPreviewState.value = null
  }

  fun confirmRestoreBackup(
    password: String?,
    createSafetyBackupFirst: Boolean,
    appVersionName: String = "1.0.0",
  ) {
    if (busyState.value) return
    val uri = pendingRestoreUriState.value ?: return
    viewModelScope.launch {
      busyState.value = true
      errorState.value = null
      when (
        val res = repository.restoreBackup(
          uri = uri,
          password = password,
          createSafetyBackupFirst = createSafetyBackupFirst,
          appVersionName = appVersionName,
        )
      ) {
        is AppResult.Success -> {
          pendingRestoreUriState.value = null
          backupPreviewState.value = null
          lastRestoreResultState.value = res.data
          statusState.value = LocalizedText(
            "بازیابی با موفقیت انجام شد: ${res.data.restoredItemTotal} مورد و ${res.data.restoredMediaCount} رسانه.",
            "Restore succeeded: ${res.data.restoredItemTotal} records & ${res.data.restoredMediaCount} media files.",
          )
          refreshWorkspace()
        }
        is AppResult.Error -> errorState.value = res.error.message
        AppResult.Loading -> Unit
      }
      busyState.value = false
    }
  }

  private fun filterAndSortEntries(
    entries: List<ManagedFileEntry>,
    category: FileCategory,
    sortOption: FileSortOption,
    query: String,
  ): List<ManagedFileEntry> {
    val trimmedQuery = query.trim().lowercase()
    val filtered = entries.filter { entry ->
      val categoryMatch = when (category) {
        FileCategory.ALL -> true
        FileCategory.IMPORTED -> entry.category == FileCategory.IMPORTED || entry.isImported
        FileCategory.OUTPUTS -> entry.category == FileCategory.OUTPUTS || entry.isOutput
        else -> entry.category == category
      }
      val queryMatch = trimmedQuery.isEmpty() ||
        entry.name.lowercase().contains(trimmedQuery) ||
        entry.mimeType.lowercase().contains(trimmedQuery)
      categoryMatch && queryMatch
    }
    return when (sortOption) {
      FileSortOption.DATE_DESC -> filtered.sortedByDescending { it.updatedAtMillis }
      FileSortOption.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
      FileSortOption.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
      FileSortOption.TYPE -> filtered.sortedWith(compareBy({ it.category.ordinal }, { it.name.lowercase() }))
    }
  }

  private data class OverviewBundle(
    val tab: FilesSectionTab,
    val summary: WorkspaceSummary?,
    val usage: WorkspaceStorageUsage?,
    val entries: List<ManagedFileEntry>,
    val localFiles: List<red.line.studentsuite.core.database.entity.LocalFileEntity>,
  )

  private data class FilterParams(
    val category: FileCategory,
    val sort: FileSortOption,
    val query: String,
    val selectedIds: Set<String>,
  )

  private data class FeedbackParams(
    val busy: Boolean,
    val status: LocalizedText?,
    val error: LocalizedText?,
    val preview: BackupPreviewInfo?,
    val pendingUri: Uri?,
  )

  class Factory(
    private val repository: FilesRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      FilesViewModel(repository) as T
  }
}

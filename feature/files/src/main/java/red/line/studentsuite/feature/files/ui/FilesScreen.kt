package red.line.studentsuite.feature.files.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.text.DateFormat
import java.util.Date
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.files.domain.BackupCreationResult
import red.line.studentsuite.feature.files.domain.FileCategory
import red.line.studentsuite.feature.files.domain.FileSortOption
import red.line.studentsuite.feature.files.domain.ManagedFileEntry

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilesScreen(
  uiState: FilesUiState,
  viewModel: FilesViewModel,
  onOpenPdfInViewer: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var importCopyMode by remember { mutableStateOf(true) }
  var entryForSafExport by remember { mutableStateOf<ManagedFileEntry?>(null) }
  var backupForSafExport by remember { mutableStateOf<BackupCreationResult?>(null) }
  var entryToRename by remember { mutableStateOf<ManagedFileEntry?>(null) }
  var renameDraft by remember { mutableStateOf("") }
  var entriesToDelete by remember { mutableStateOf<List<ManagedFileEntry>?>(null) }

  val safImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri: Uri? ->
    if (uri != null) {
      viewModel.importFromSaf(uri, copyIntoWorkspace = importCopyMode)
    }
  }

  val safExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("*/*"),
  ) { destUri: Uri? ->
    val targetEntry = entryForSafExport
    if (destUri != null && targetEntry != null) {
      viewModel.exportFileToUri(targetEntry, destUri)
    }
    entryForSafExport = null
  }

  val backupExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
  ) { destUri: Uri? ->
    val backup = backupForSafExport
    if (destUri != null && backup != null) {
      val backupEntry = ManagedFileEntry(
        id = backup.filePath,
        name = backup.fileName,
        pathOrUri = backup.filePath,
        category = FileCategory.BACKUPS,
        mimeType = "application/octet-stream",
        sizeBytes = backup.sizeBytes,
        updatedAtMillis = System.currentTimeMillis(),
      )
      viewModel.exportFileToUri(backupEntry, destUri)
    }
    backupForSafExport = null
  }

  val backupPickLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri: Uri? ->
    if (uri != null) {
      viewModel.inspectBackupUri(uri)
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("files_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    TabRow(
      selectedTabIndex = uiState.activeTab.ordinal,
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 840.dp),
    ) {
      FilesSectionTab.entries.forEach { tab ->
        Tab(
          selected = uiState.activeTab == tab,
          onClick = { viewModel.setActiveTab(tab) },
          text = { Text(localized(tab.label)) },
          modifier = Modifier.testTag("files_tab_${tab.name.lowercase()}"),
        )
      }
    }

    if (uiState.isBusy) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 840.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        SectionHeader(
          title = LocalizedText("مدیریت فایل و پشتیبان‌گیری", "File Manager & Backup"),
          subtitle = LocalizedText(
            "دسترسی امن SAF، دسته‌بندی فایل‌ها و پشتیبان رمزنگاری‌شده آفلاین",
            "Scoped SAF storage, categorization & AES-256 encrypted offline backup",
          ),
        )
      }

      uiState.errorMessage?.let { err ->
        item {
          StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = localized(err),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = viewModel::clearMessages) {
                Text(localized(LocalizedText("بستن", "Dismiss")))
              }
            }
          }
        }
      }

      uiState.statusMessage?.let { status ->
        item {
          StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = localized(status),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = viewModel::clearMessages) {
                Text(localized(LocalizedText("بستن", "Dismiss")))
              }
            }
          }
        }
      }

      if (uiState.activeTab == FilesSectionTab.BACKUP) {
        item {
          BackupRestoreSection(
            isBusy = uiState.isBusy,
            lastCreatedBackup = uiState.lastCreatedBackup,
            lastRestoreResult = uiState.lastRestoreResult,
            onCreateBackup = { pwd -> viewModel.createBackup(password = pwd) },
            onSaveBackupCopyViaSaf = { created ->
              backupForSafExport = created
              backupExportLauncher.launch(created.fileName)
            },
            onPickBackupToRestore = {
              backupPickLauncher.launch(arrayOf("*/*"))
            },
          )
        }
      } else {
        // Storage Usage + Temp Cleanup Card
        item {
          val usage = uiState.overview.storageUsage
          StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = localized(
                      LocalizedText(
                        "فضای مدیریت‌شده: ${formatReadableBytes(usage?.managedBytes ?: 0L)} (${usage?.managedFileCount ?: 0} فایل)",
                        "Managed storage: ${formatReadableBytes(usage?.managedBytes ?: 0L)} (${usage?.managedFileCount ?: 0} files)",
                      ),
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = localized(
                      LocalizedText(
                        "حافظه موقت/کش: ${formatReadableBytes(usage?.tempBytes ?: 0L)} (${usage?.tempFileCount ?: 0} فایل)",
                        "Temp/cache: ${formatReadableBytes(usage?.tempBytes ?: 0L)} (${usage?.tempFileCount ?: 0} files)",
                      ),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(
                  onClick = viewModel::refreshWorkspace,
                  modifier = Modifier.testTag("files_refresh_button"),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = localized(LocalizedText("بروزرسانی", "Refresh")))
                }
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = {
                    importCopyMode = true
                    safImportLauncher.launch(arrayOf("*/*"))
                  },
                  modifier = Modifier.testTag("files_import_copy_button"),
                ) {
                  Icon(Icons.Rounded.FileOpen, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(localized(LocalizedText("وارد کردن فایل (SAF)", "Import Copy (SAF)")))
                }
                OutlinedButton(
                  onClick = {
                    importCopyMode = false
                    safImportLauncher.launch(arrayOf("*/*"))
                  },
                  modifier = Modifier.testTag("files_link_uri_button"),
                ) {
                  Icon(Icons.Rounded.AddLink, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(localized(LocalizedText("پیوند مرجع خارجی", "Link External URI")))
                }
                OutlinedButton(
                  onClick = viewModel::cleanTempFiles,
                  modifier = Modifier.testTag("files_clean_temp_button"),
                ) {
                  Icon(Icons.Rounded.CleaningServices, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(localized(LocalizedText("پاک‌سازی موقت", "Clean Temp")))
                }
              }
            }
          }
        }

        // Search & Sort & Categories
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = uiState.searchQuery,
              onValueChange = viewModel::setSearchQuery,
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
              label = { Text(localized(LocalizedText("جستجوی نام یا نوع فایل...", "Search file name or type..."))) },
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("files_search_input"),
            )

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FileCategory.entries.forEach { category ->
                FilterChip(
                  selected = uiState.selectedCategory == category,
                  onClick = { viewModel.setCategory(category) },
                  label = { Text(localized(category.label)) },
                  modifier = Modifier.testTag("files_category_${category.name.lowercase()}"),
                )
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = localized(LocalizedText("مرتب‌سازی:", "Sort:")),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              FileSortOption.entries.forEach { sort ->
                FilterChip(
                  selected = uiState.sortOption == sort,
                  onClick = { viewModel.setSortOption(sort) },
                  label = { Text(localized(sort.label)) },
                  modifier = Modifier.testTag("files_sort_${sort.name.lowercase()}"),
                )
              }
            }
          }
        }

        // Multi-select action bar
        if (uiState.selectedEntryIds.isNotEmpty()) {
          item {
            val selectedItems = uiState.filteredEntries.filter { it.id in uiState.selectedEntryIds }
            StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = localized(
                    LocalizedText(
                      "${selectedItems.size} فایل انتخاب شده",
                      "${selectedItems.size} selected",
                    ),
                  ),
                  style = MaterialTheme.typography.titleSmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  TextButton(onClick = viewModel::selectAllVisible) {
                    Text(localized(LocalizedText("همه", "All")))
                  }
                  TextButton(onClick = viewModel::clearSelection) {
                    Text(localized(LocalizedText("لغو", "Clear")))
                  }
                  Button(
                    onClick = { entriesToDelete = selectedItems },
                    modifier = Modifier.testTag("files_delete_selected_button"),
                  ) {
                    Text(localized(LocalizedText("حذف", "Delete")))
                  }
                }
              }
            }
          }
        }

        if (uiState.filteredEntries.isEmpty()) {
          item {
            EmptyStatePanel(
              icon = Icons.Rounded.FolderCopy,
              title = LocalizedText("فایلی در این دسته یافت نشد", "No Files Match Filter"),
              description = LocalizedText(
                "با دکمه‌های بالا فایل جدید وارد کنید یا دسته‌بندی دیگری را انتخاب کنید.",
                "Import a file using SAF or switch category/search filters.",
              ),
            )
          }
        } else {
          items(uiState.filteredEntries, key = { it.id }) { entry ->
            FileEntryCard(
              entry = entry,
              selected = entry.id in uiState.selectedEntryIds,
              onToggleSelect = { viewModel.toggleEntrySelection(entry.id) },
              onOpen = {
                if (entry.category == FileCategory.PDF && !entry.isContentUri && !entry.isBrokenReference) {
                  onOpenPdfInViewer(entry.pathOrUri)
                } else {
                  viewModel.buildOpenIntent(entry)?.let { intent ->
                    runCatching { context.startActivity(intent) }
                  }
                }
              },
              onShare = {
                viewModel.buildShareIntent(entry)?.let { intent ->
                  runCatching { context.startActivity(intent) }
                }
              },
              onExportSaf = {
                entryForSafExport = entry
                safExportLauncher.launch(entry.name)
              },
              onRename = {
                entryToRename = entry
                renameDraft = entry.name
              },
              onDelete = {
                entriesToDelete = listOf(entry)
              },
            )
          }
        }
      }
    }
  }

  uiState.backupPreview?.let { preview ->
    BackupRestorePreviewDialog(
      preview = preview,
      isBusy = uiState.isBusy,
      onConfirmRestore = { pwd, createSafety ->
        viewModel.confirmRestoreBackup(password = pwd, createSafetyBackupFirst = createSafety)
      },
      onDismiss = viewModel::dismissBackupPreview,
    )
  }

  entryToRename?.let { target ->
    AlertDialog(
      onDismissRequest = { entryToRename = null },
      title = { Text(localized(LocalizedText("تغییر نام فایل", "Rename File"))) },
      text = {
        OutlinedTextField(
          value = renameDraft,
          onValueChange = { renameDraft = it },
          label = { Text(localized(LocalizedText("نام جدید", "New File Name"))) },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("files_rename_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.renameFile(target, renameDraft)
            entryToRename = null
          },
          enabled = renameDraft.isNotBlank(),
          modifier = Modifier.testTag("files_rename_confirm_button"),
        ) {
          Text(localized(LocalizedText("ذخیره", "Save")))
        }
      },
      dismissButton = {
        TextButton(onClick = { entryToRename = null }) {
          Text(localized(LocalizedText("انصراف", "Cancel")))
        }
      },
    )
  }

  entriesToDelete?.let { targets ->
    val protected = targets.firstOrNull { it.referencedByNotesOrStudy }
    AlertDialog(
      onDismissRequest = { entriesToDelete = null },
      title = { Text(localized(LocalizedText("حذف فایل", "Delete File(s)"))) },
      text = {
        if (protected != null) {
          Text(
            localized(
              LocalizedText(
                "فایل «${protected.name}» در ${protected.referenceReason?.fa ?: "جزوه یا فلش‌کارت"} استفاده شده است و حذف آن مجاز نیست.",
                "'${protected.name}' is referenced in ${protected.referenceReason?.en ?: "Notes/Study"} and cannot be deleted.",
              ),
            ),
            color = MaterialTheme.colorScheme.error,
          )
        } else {
          Text(
            localized(
              LocalizedText(
                "آیا از حذف ${targets.size} فایل انتخاب‌شده مطمئن هستید؟",
                "Delete ${targets.size} selected file(s) permanently?",
              ),
            ),
          )
        }
      },
      confirmButton = {
        if (protected == null) {
          Button(
            onClick = {
              viewModel.deleteEntries(targets)
              entriesToDelete = null
            },
            modifier = Modifier.testTag("files_delete_confirm_button"),
          ) {
            Text(localized(LocalizedText("حذف", "Delete")))
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { entriesToDelete = null }) {
          Text(localized(LocalizedText("بستن", "Cancel")))
        }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FileEntryCard(
  entry: ManagedFileEntry,
  selected: Boolean,
  onToggleSelect: () -> Unit,
  onOpen: () -> Unit,
  onShare: () -> Unit,
  onExportSaf: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
) {
  val icon = when (entry.category) {
    FileCategory.PDF -> Icons.Rounded.PictureAsPdf
    FileCategory.IMAGES -> Icons.Rounded.Image
    FileCategory.SPREADSHEETS -> Icons.Rounded.TableChart
    FileCategory.PRESENTATIONS -> Icons.Rounded.Slideshow
    FileCategory.BACKUPS -> Icons.Rounded.Backup
    else -> Icons.Rounded.Description
  }
  val dateStr = remember(entry.updatedAtMillis) {
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
      .format(Date(entry.updatedAtMillis))
  }

  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Checkbox(
          checked = selected,
          onCheckedChange = { onToggleSelect() },
        )
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = entry.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${localized(entry.category.label)} • ${formatReadableBytes(entry.sizeBytes)} • $dateStr",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (entry.isBrokenReference || entry.referencedByNotesOrStudy) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (entry.isBrokenReference) {
            AssistChip(
              onClick = {},
              leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null) },
              label = { Text(localized(LocalizedText("مرجع خارجی خراب", "Broken External URI"))) },
            )
          }
          if (entry.referencedByNotesOrStudy) {
            AssistChip(
              onClick = {},
              leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
              label = {
                Text(
                  localized(
                    LocalizedText(
                      "متصل به ${entry.referenceReason?.fa ?: "دفترچه/مطالعه"}",
                      "Linked to ${entry.referenceReason?.en ?: "Notes/Study"}",
                    ),
                  ),
                )
              },
            )
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        TextButton(onClick = onOpen) {
          Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text(localized(LocalizedText("باز کردن", "Open")))
        }
        TextButton(onClick = onShare) {
          Icon(Icons.Rounded.Share, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text(localized(LocalizedText("اشتراک", "Share")))
        }
        TextButton(onClick = onExportSaf) {
          Icon(Icons.Rounded.SaveAlt, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text(localized(LocalizedText("ذخیره کپی", "Save Copy")))
        }
        if (!entry.isContentUri) {
          TextButton(onClick = onRename) {
            Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text(localized(LocalizedText("تغییر نام", "Rename")))
          }
        }
        TextButton(onClick = onDelete) {
          Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text(localized(LocalizedText("حذف", "Delete")))
        }
      }
    }
  }
}

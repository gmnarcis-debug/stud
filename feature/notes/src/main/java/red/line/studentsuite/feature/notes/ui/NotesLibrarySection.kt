package red.line.studentsuite.feature.notes.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.notes.domain.NoteCourseRef
import red.line.studentsuite.feature.notes.domain.NoteSemesterRef
import red.line.studentsuite.feature.notes.domain.NotebookFolderFilter
import red.line.studentsuite.feature.notes.domain.NotebookItem
import red.line.studentsuite.feature.notes.domain.NotebookSortOption

private val NotebookCoverColors = listOf(
  0xFF4F46E5L,
  0xFF7C3AEDL,
  0xFF0284C7L,
  0xFF10B981L,
  0xFFF59E0BL,
  0xFFE11D48L,
)

@Composable
fun NotesLibrarySection(
  uiState: NotesUiState,
  onSetFolderFilter: (NotebookFolderFilter) -> Unit,
  onSetSortOption: (NotebookSortOption) -> Unit,
  onSetCourseFilter: (Long?) -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onOpenNotebook: (Long, Long?) -> Unit,
  onSaveNotebook: (NotebookItem, Boolean) -> Unit,
  onSetArchived: (Long, Boolean) -> Unit,
  onSoftDelete: (Long) -> Unit,
  onRestore: (Long) -> Unit,
  onPermanentDelete: (Long) -> Unit,
  onMoveNotebook: (NotebookItem, Int) -> Unit,
  onImportCoverUri: suspend (android.net.Uri) -> String?,
) {
  var showEditorDialog by remember { mutableStateOf(false) }
  var editingNotebook by remember { mutableStateOf<NotebookItem?>(null) }
  val dateFormatter = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    SectionHeader(
      title = LocalizedText("دفترچه و جزوه‌نویسی", "Notes & Notebooks"),
      subtitle = LocalizedText("جزوه‌های چندصفحه‌ای، جست‌وجو و ذخیره خودکار", "Multi-page rich notebooks with auto-save"),
      trailing = {
        Button(
          onClick = {
            editingNotebook = null
            showEditorDialog = true
          },
          modifier = Modifier.testTag("create_notebook_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(localized(LocalizedText("دفترچه جدید", "New Notebook")))
        }
      },
    )

    // Global Search across notebooks and pages
    OutlinedTextField(
      value = uiState.searchQuery,
      onValueChange = onSearchQueryChanged,
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      placeholder = { Text(localized(LocalizedText("جست‌وجو در تمام دفترچه‌ها و صفحات...", "Search all notebooks and pages..."))) },
      singleLine = true,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("notes_global_search_input"),
    )

    if (uiState.searchQuery.isNotBlank()) {
      StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = localized(LocalizedText("نتایج جست‌وجو (${uiState.searchHits.size})", "Search Hits (${uiState.searchHits.size})")),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        if (uiState.searchHits.isEmpty()) {
          Text(
            text = localized(LocalizedText("موردی یافت نشد.", "No matching pages found.")),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          uiState.searchHits.forEach { hit ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .clickable { onOpenNotebook(hit.notebookId, hit.pageId) }
                .testTag("search_hit_${hit.pageId}"),
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(
                  text = "${hit.notebookTitle} • ${hit.pageTitle}",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                )
                if (hit.snippet.isNotBlank()) {
                  Text(
                    text = hit.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    }

    // Folder Filter & Sort
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      NotebookFolderFilter.entries.forEach { folder ->
        FilterChip(
          selected = uiState.folderFilter == folder,
          onClick = { onSetFolderFilter(folder) },
          label = { Text(localized(folder.label)) },
          modifier = Modifier.testTag("notes_folder_${folder.name}"),
        )
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      NotebookSortOption.entries.forEach { sort ->
        FilterChip(
          selected = uiState.sortOption == sort,
          onClick = { onSetSortOption(sort) },
          label = { Text(localized(sort.label)) },
        )
      }
      if (uiState.snapshot.courses.isNotEmpty()) {
        FilterChip(
          selected = uiState.selectedCourseId == null,
          onClick = { onSetCourseFilter(null) },
          label = { Text(localized(LocalizedText("همه دروس", "All Courses"))) },
        )
        uiState.snapshot.courses.forEach { c ->
          FilterChip(
            selected = uiState.selectedCourseId == c.id,
            onClick = { onSetCourseFilter(c.id) },
            label = { Text(c.name) },
          )
        }
      }
    }

    if (uiState.visibleNotebooks.isEmpty()) {
      EmptyStatePanel(
        icon = Icons.Rounded.AutoStories,
        title = localizedEmptyTitle(uiState.folderFilter),
        description = LocalizedText(
          "برای شروع جزوه‌نویسی یک دفترچه جدید بسازید و درس مربوطه را انتخاب کنید.",
          "Create a notebook linked to a course to start writing multi-page notes.",
        ),
      )
    } else {
      uiState.visibleNotebooks.forEach { nb ->
        val courseName = uiState.snapshot.courses.firstOrNull { it.id == nb.courseId }?.name
        val semesterName = uiState.snapshot.semesters.firstOrNull { it.id == nb.semesterId }?.name

        StudentSuiteCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("notebook_card_${nb.id}"),
          onClick = if (!nb.isDeleted) {
            { onOpenNotebook(nb.id, null) }
          } else {
            null
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (!nb.coverImagePath.isNullOrBlank()) {
              LocalWorkspaceImage(
                path = nb.coverImagePath,
                contentDescription = nb.title,
                modifier = Modifier
                  .size(56.dp, 72.dp)
                  .clip(RoundedCornerShape(10.dp)),
              )
            } else {
              Box(
                modifier = Modifier
                  .size(16.dp, 64.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(Color(nb.colorHex)),
              )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = nb.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (nb.description.isNotBlank()) {
                Text(
                  text = nb.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              } else if (nb.contentPreview.isNotBlank()) {
                Text(
                  text = nb.contentPreview,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(Modifier.height(4.dp))
              Text(
                text = buildString {
                  append(localized(LocalizedText("${nb.pageCount} صفحه", "${nb.pageCount} pages")))
                  if (!courseName.isNullOrBlank()) append(" • $courseName")
                  if (!semesterName.isNullOrBlank()) append(" • $semesterName")
                  append(" • ${dateFormatter.format(Date(nb.updatedAtMillis))}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            if (nb.isDeleted) {
              IconButton(
                onClick = { onRestore(nb.id) },
                modifier = Modifier.testTag("restore_notebook_${nb.id}"),
              ) {
                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = localized(LocalizedText("بازیابی", "Restore")))
              }
              IconButton(onClick = { onPermanentDelete(nb.id) }) {
                Icon(
                  Icons.Rounded.DeleteForever,
                  contentDescription = localized(LocalizedText("حذف دائم", "Delete Forever")),
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            } else {
              Column {
                if (uiState.sortOption == NotebookSortOption.CUSTOM_ORDER) {
                  Row {
                    IconButton(onClick = { onMoveNotebook(nb, -1) }, modifier = Modifier.size(32.dp)) {
                      Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = { onMoveNotebook(nb, 1) }, modifier = Modifier.size(32.dp)) {
                      Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                    }
                  }
                }
                Row {
                  IconButton(
                    onClick = {
                      editingNotebook = nb
                      showEditorDialog = true
                    },
                    modifier = Modifier.size(34.dp),
                  ) {
                    Icon(Icons.Rounded.Edit, contentDescription = localized(LocalizedText("ویرایش", "Edit")), modifier = Modifier.size(18.dp))
                  }
                  IconButton(
                    onClick = { onSetArchived(nb.id, !nb.isArchived) },
                    modifier = Modifier.size(34.dp).testTag("archive_notebook_${nb.id}"),
                  ) {
                    Icon(
                      if (nb.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                      contentDescription = localized(LocalizedText("بایگانی", "Archive")),
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  IconButton(
                    onClick = { onSoftDelete(nb.id) },
                    modifier = Modifier.size(34.dp).testTag("delete_notebook_${nb.id}"),
                  ) {
                    Icon(
                      Icons.Rounded.Delete,
                      contentDescription = localized(LocalizedText("حذف", "Delete")),
                      tint = MaterialTheme.colorScheme.error,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showEditorDialog) {
    NotebookMetaDialog(
      initial = editingNotebook,
      courses = uiState.snapshot.courses,
      semesters = uiState.snapshot.semesters,
      onImportCoverUri = onImportCoverUri,
      onDismiss = { showEditorDialog = false },
      onConfirm = { nb ->
        onSaveNotebook(nb, editingNotebook == null)
        showEditorDialog = false
      },
    )
  }
}

private fun localizedEmptyTitle(filter: NotebookFolderFilter): LocalizedText = when (filter) {
  NotebookFolderFilter.ACTIVE -> LocalizedText("هنوز دفترچه‌ای ساخته نشده", "No Active Notebooks")
  NotebookFolderFilter.ARCHIVED -> LocalizedText("بایگانی خالی است", "Archive Is Empty")
  NotebookFolderFilter.TRASH -> LocalizedText("سطل بازیابی خالی است", "Trash Is Empty")
}

@Composable
private fun NotebookMetaDialog(
  initial: NotebookItem?,
  courses: List<NoteCourseRef>,
  semesters: List<NoteSemesterRef>,
  onImportCoverUri: suspend (android.net.Uri) -> String?,
  onDismiss: () -> Unit,
  onConfirm: (NotebookItem) -> Unit,
) {
  val scope = rememberCoroutineScope()
  var title by remember { mutableStateOf(initial?.title ?: "") }
  var description by remember { mutableStateOf(initial?.description ?: "") }
  var courseId by remember { mutableStateOf(initial?.courseId) }
  var semesterId by remember { mutableStateOf(initial?.semesterId) }
  var colorHex by remember { mutableLongStateOf(initial?.colorHex ?: NotebookCoverColors.first()) }
  var coverImagePath by remember { mutableStateOf(initial?.coverImagePath) }

  val coverPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      scope.launch {
        coverImagePath = onImportCoverUri(uri)
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        localized(
          if (initial == null) LocalizedText("ساخت دفترچه جدید", "Create Notebook")
          else LocalizedText("ویرایش دفترچه", "Edit Notebook"),
        ),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(localized(LocalizedText("عنوان دفترچه *", "Notebook Title *"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("notebook_title_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text(localized(LocalizedText("توضیحات", "Description"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (courses.isNotEmpty()) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            courses.forEach { c ->
              FilterChip(
                selected = courseId == c.id,
                onClick = { courseId = if (courseId == c.id) null else c.id },
                label = { Text(c.name) },
              )
            }
          }
        }
        if (semesters.isNotEmpty()) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            semesters.forEach { s ->
              FilterChip(
                selected = semesterId == s.id,
                onClick = { semesterId = if (semesterId == s.id) null else s.id },
                label = { Text(s.name) },
              )
            }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          NotebookCoverColors.forEach { c ->
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(c))
                .border(
                  width = if (colorHex == c) 3.dp else 0.dp,
                  color = MaterialTheme.colorScheme.onSurface,
                  shape = CircleShape,
                )
                .clickable { colorHex = c },
            )
          }
        }
        OutlinedButton(
          onClick = {
            coverPicker.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            localized(
              if (coverImagePath == null) LocalizedText("انتخاب تصویر جلد", "Choose Cover Image")
              else LocalizedText("تغییر تصویر جلد (انتخاب شد)", "Change Cover Image (Selected)"),
            ),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (title.isNotBlank()) {
            onConfirm(
              NotebookItem(
                id = initial?.id ?: 0L,
                courseId = courseId,
                semesterId = semesterId,
                title = title.trim(),
                description = description.trim(),
                contentPreview = initial?.contentPreview.orEmpty(),
                pageCount = initial?.pageCount ?: 1,
                colorHex = colorHex,
                coverImagePath = coverImagePath,
                sortOrder = initial?.sortOrder ?: 0,
                isArchived = initial?.isArchived ?: false,
                isDeleted = initial?.isDeleted ?: false,
                deletedAtMillis = initial?.deletedAtMillis,
                createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis(),
                updatedAtMillis = System.currentTimeMillis(),
              ),
            )
          }
        },
        modifier = Modifier.testTag("confirm_notebook_button"),
      ) {
        Text(localized(LocalizedText("ذخیره", "Save")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}

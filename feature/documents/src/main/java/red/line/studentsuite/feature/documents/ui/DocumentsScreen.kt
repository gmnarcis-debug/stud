package red.line.studentsuite.feature.documents.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.export.domain.AcademicDocumentType
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.feature.documents.domain.DocumentSortOption

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentsScreen(
  uiState: DocumentsUiState,
  viewModel: DocumentsViewModel,
  onOpenPdfInViewer: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  if (uiState.isEditorOpen) {
    DocumentsEditorSection(
      uiState = uiState,
      viewModel = viewModel,
      onOpenPdfInViewer = onOpenPdfInViewer,
      modifier = modifier,
    )
    return
  }

  var showTemplatePicker by remember { mutableStateOf(false) }

  val importDocxLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri: Uri? ->
    if (uri != null) {
      viewModel.importDocxUri(uri)
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("documents_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (uiState.isExporting) {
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
          title = LocalizedText("اسناد، تحقیق و مقاله", "Word Documents & Papers"),
          subtitle = LocalizedText(
            "تحقیق، مقاله علمی، گزارش آزمایشگاه و نامه رسمی با خروجی DOCX و PDF",
            "Research papers, articles, lab reports & letters with real DOCX & PDF export",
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
              Text(localized(err), color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
              TextButton(onClick = viewModel::clearMessages) {
                Text(localized(LocalizedText("بستن", "Dismiss")))
              }
            }
          }
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { showTemplatePicker = true },
            modifier = Modifier
              .weight(1f)
              .testTag("docs_new_document_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(localized(LocalizedText("سند جدید", "New Document")))
          }
          OutlinedButton(
            onClick = {
              importDocxLauncher.launch(arrayOf(ExportFormat.DOCX.mimeType, "application/octet-stream"))
            },
            modifier = Modifier
              .weight(1f)
              .testTag("docs_import_docx_button"),
          ) {
            Icon(Icons.Rounded.FileOpen, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(localized(LocalizedText("باز کردن DOCX", "Import DOCX")))
          }
        }
      }

      item {
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = uiState.searchQuery,
              onValueChange = viewModel::onSearchQueryChanged,
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
              label = { Text(localized(LocalizedText("جست‌وجو در اسناد ذخیره‌شده", "Search saved documents"))) },
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("docs_library_search"),
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              DocumentSortOption.entries.forEach { sort ->
                FilterChip(
                  selected = uiState.sortOption == sort,
                  onClick = { viewModel.onSortOptionChanged(sort) },
                  label = { Text(localized(sort.label)) },
                )
              }
            }
          }
        }
      }

      val list = uiState.filteredProjects
      if (list.isEmpty()) {
        item {
          EmptyStatePanel(
            icon = Icons.Rounded.Description,
            title = LocalizedText("هنوز سندی ساخته نشده است", "No Documents Yet"),
            description = LocalizedText(
              "روی «سند جدید» بزنید تا با یکی از قالب‌های تحقیق، مقاله، گزارش یا نامه رسمی شروع کنید.",
              "Tap New Document to start from an academic research, article, report, or letter template.",
            ),
          )
        }
      } else {
        items(list, key = { it.id }) { project ->
          StudentSuiteCard(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { viewModel.openProject(project) }
              .testTag("docs_project_card_${project.id}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = project.title.ifBlank { localized(LocalizedText("سند بدون عنوان", "Untitled Document")) },
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "${localized(LocalizedText(project.documentType.labelFa, project.documentType.labelEn))} • ${project.chapters.size} ${localized(LocalizedText("بخش", "sections"))}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
                if (project.courseName.isNotBlank() || project.studentName.isNotBlank()) {
                  Text(
                    text = listOf(project.courseName, project.studentName).filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Row {
                IconButton(onClick = { viewModel.duplicateProject(project.id) }) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = localized(LocalizedText("کپی سند", "Duplicate")))
                }
                IconButton(onClick = { viewModel.deleteProject(project.id) }) {
                  Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = localized(LocalizedText("حذف سند", "Delete")),
                    tint = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
          }
        }
      }

      item {
        Spacer(Modifier.height(16.dp))
      }
    }
  }

  if (showTemplatePicker) {
    AlertDialog(
      onDismissRequest = { showTemplatePicker = false },
      title = { Text(localized(LocalizedText("انتخاب نوع و قالب سند", "Choose Document Template"))) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          AcademicDocumentType.entries.forEach { type ->
            OutlinedButton(
              onClick = {
                showTemplatePicker = false
                viewModel.createNewFromTemplate(type)
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("docs_template_${type.name.lowercase()}"),
            ) {
              Text(localized(LocalizedText(type.labelFa, type.labelEn)))
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showTemplatePicker = false }) {
          Text(localized(LocalizedText("انصراف", "Cancel")))
        }
      },
    )
  }
}

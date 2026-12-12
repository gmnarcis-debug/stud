package red.line.studentsuite.feature.documents.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.export.domain.AcademicDocumentType
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.PdfOrientation
import red.line.studentsuite.core.export.domain.PdfPageSize
import red.line.studentsuite.core.export.pdf.PdfPrintHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DocumentsEditorSection(
  uiState: DocumentsUiState,
  viewModel: DocumentsViewModel,
  onOpenPdfInViewer: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current

  BackHandler { viewModel.closeEditor() }

  val savePdfCopyLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri: Uri? ->
    if (uri != null) viewModel.copyExportedToUri(uri)
  }

  val saveDocxCopyLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(ExportFormat.DOCX.mimeType),
  ) { uri: Uri? ->
    if (uri != null) viewModel.copyExportedToUri(uri)
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("documents_editor_screen"),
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
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = viewModel::closeEditor,
              modifier = Modifier.testTag("docs_editor_back_button"),
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = localized(LocalizedText("بازگشت به لیست اسناد", "Back to Documents")),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = uiState.title.ifBlank { localized(LocalizedText("ویرایش سند", "Edit Document")) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = localized(LocalizedText("ذخیره خودکار محلی فعال است", "Local autosave active")),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(
              onClick = viewModel::flushAutoSaveNow,
              modifier = Modifier.testTag("docs_save_now_button"),
            ) {
              Icon(Icons.Rounded.Save, contentDescription = localized(LocalizedText("ذخیره فوری", "Save now")))
            }
          }
          Spacer(Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            AcademicDocumentType.entries.forEach { type ->
              FilterChip(
                selected = uiState.documentType == type,
                onClick = { viewModel.setDocumentType(type) },
                label = { Text(localized(LocalizedText(type.labelFa, type.labelEn))) },
              )
            }
          }
        }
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

      uiState.statusMessage?.let { msg ->
        item {
          StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(localized(msg), color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::clearMessages) {
                  Text(localized(LocalizedText("بستن", "Dismiss")))
                }
              }
              uiState.exportedFilePath?.let { path ->
                val file = File(path)
                val isDocx = uiState.exportedFormat == ExportFormat.DOCX || path.endsWith(".docx", ignoreCase = true)
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  if (!isDocx) {
                    OutlinedButton(onClick = { onOpenPdfInViewer(path) }) {
                      Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                      Spacer(Modifier.width(4.dp))
                      Text(localized(LocalizedText("مشاهده", "Open")))
                    }
                  }
                  OutlinedButton(
                    onClick = {
                      val base = uiState.title.ifBlank { "document" }
                      if (isDocx) {
                        saveDocxCopyLauncher.launch("$base.docx")
                      } else {
                        savePdfCopyLauncher.launch("$base.pdf")
                      }
                    },
                  ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(localized(LocalizedText("ذخیره با SAF", "Save Copy")))
                  }
                  OutlinedButton(
                    onClick = {
                      viewModel.buildShareIntent()?.let { intent ->
                        runCatching { context.startActivity(intent) }
                      }
                    },
                  ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(localized(LocalizedText("اشتراک", "Share")))
                  }
                  if (!isDocx) {
                    OutlinedButton(
                      onClick = {
                        PdfPrintHelper.printPdfFile(context, file, uiState.title.ifBlank { file.nameWithoutExtension })
                      },
                    ) {
                      Icon(Icons.Rounded.Print, contentDescription = null)
                      Spacer(Modifier.width(4.dp))
                      Text(localized(LocalizedText("چاپ", "Print")))
                    }
                  }
                }
              }
            }
          }
        }
      }

      item {
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = localized(LocalizedText("مشخصات سند و صفحه عنوان", "Document Metadata & Title Page")),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            OutlinedTextField(
              value = uiState.title,
              onValueChange = viewModel::updateTitle,
              label = { Text(localized(LocalizedText("عنوان سند *", "Document Title *"))) },
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("docs_title_input"),
            )
            if (uiState.documentType == AcademicDocumentType.LETTER || uiState.documentType == AcademicDocumentType.REPORT) {
              OutlinedTextField(
                value = uiState.recipientLine,
                onValueChange = viewModel::updateRecipientLine,
                label = { Text(localized(LocalizedText("مخاطب نامه / واحد دریافت‌کننده", "Recipient / Department"))) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
            OutlinedTextField(
              value = uiState.subtitle,
              onValueChange = viewModel::updateSubtitle,
              label = { Text(localized(LocalizedText("زیرعنوان (اختیاری)", "Subtitle (Optional)"))) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = uiState.studentName,
              onValueChange = viewModel::updateStudentName,
              label = { Text(localized(LocalizedText("نام دانشجو / نویسنده", "Student / Author Name"))) },
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("docs_student_input"),
            )
            OutlinedTextField(
              value = uiState.professorName,
              onValueChange = viewModel::updateProfessorName,
              label = { Text(localized(LocalizedText("نام استاد راهنما / درس", "Professor Name"))) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = uiState.courseName,
              onValueChange = viewModel::updateCourseName,
              label = { Text(localized(LocalizedText("نام درس", "Course Name"))) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = uiState.universityName,
              onValueChange = viewModel::updateUniversityName,
              label = { Text(localized(LocalizedText("نام دانشگاه / دانشکده", "University / Faculty"))) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = uiState.academicYear,
              onValueChange = viewModel::updateAcademicYear,
              label = { Text(localized(LocalizedText("نیمسال / سال تحصیلی", "Academic Term / Year"))) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            if (uiState.documentType != AcademicDocumentType.LETTER) {
              OutlinedTextField(
                value = uiState.abstractText,
                onValueChange = viewModel::updateAbstractText,
                label = { Text(localized(LocalizedText("چکیده (Abstract)", "Abstract"))) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = localized(LocalizedText("درج خودکار فهرست مطالب", "Include Auto Table of Contents")),
                  style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                  checked = uiState.includeTableOfContents,
                  onCheckedChange = viewModel::setIncludeToc,
                )
              }
            }
          }
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = localized(LocalizedText("فصل‌ها و بدنه متن", "Chapters & Sections")),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          OutlinedButton(
            onClick = viewModel::addChapter,
            modifier = Modifier.testTag("docs_add_chapter_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text(localized(LocalizedText("افزودن بخش", "Add Section")))
          }
        }
      }

      itemsIndexed(uiState.chapters, key = { _, ch -> ch.id }) { idx, chapter ->
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = localized(LocalizedText("بخش ${idx + 1}", "Section ${idx + 1}")),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              Row {
                IconButton(onClick = { viewModel.moveChapter(chapter.id, -1) }, enabled = idx > 0) {
                  Icon(Icons.Rounded.ArrowUpward, contentDescription = localized(LocalizedText("بالا", "Up")))
                }
                IconButton(onClick = { viewModel.moveChapter(chapter.id, 1) }, enabled = idx < uiState.chapters.lastIndex) {
                  Icon(Icons.Rounded.ArrowDownward, contentDescription = localized(LocalizedText("پایین", "Down")))
                }
                if (uiState.chapters.size > 1) {
                  IconButton(onClick = { viewModel.removeChapter(chapter.id) }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = localized(LocalizedText("حذف بخش", "Delete")))
                  }
                }
              }
            }
            OutlinedTextField(
              value = chapter.title,
              onValueChange = { viewModel.updateChapter(chapter.id, it, chapter.bodyText) },
              label = { Text(localized(LocalizedText("عنوان بخش", "Section Heading"))) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = chapter.bodyText,
              onValueChange = { viewModel.updateChapter(chapter.id, chapter.title, it) },
              label = { Text(localized(LocalizedText("متن (خط با - برای بولت، ## برای زیرعنوان)", "Body (- for bullet, ## for subheading)"))) },
              minLines = 3,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      item {
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = localized(LocalizedText("پاورقی‌ها و منابع", "Footnotes & References")),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            OutlinedTextField(
              value = uiState.footnotesText,
              onValueChange = viewModel::updateFootnotesText,
              label = { Text(localized(LocalizedText("پاورقی‌ها (هر مورد در یک خط)", "Footnotes (one per line)"))) },
              minLines = 2,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = uiState.referencesText,
              onValueChange = viewModel::updateReferencesText,
              label = { Text(localized(LocalizedText("منابع و مآخذ (هر منبع در یک خط)", "References (one per line)"))) },
              minLines = 2,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      item {
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = localized(LocalizedText("تنظیمات صفحه و خروجی استاندارد", "Page Setup & Export")),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              PdfPageSize.entries.forEach { size ->
                FilterChip(
                  selected = uiState.pageSize == size,
                  onClick = { viewModel.setPageSize(size) },
                  label = { Text(size.name) },
                )
              }
              PdfOrientation.entries.forEach { orient ->
                FilterChip(
                  selected = uiState.orientation == orient,
                  onClick = { viewModel.setOrientation(orient) },
                  label = { Text(localized(orient.label)) },
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = { viewModel.exportDocument(ExportFormat.DOCX) },
                enabled = !uiState.isExporting,
                modifier = Modifier
                  .weight(1f)
                  .testTag("docs_export_docx_button"),
              ) {
                Icon(Icons.Rounded.Description, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(localized(LocalizedText("خروجی DOCX", "Export DOCX")))
              }
              OutlinedButton(
                onClick = { viewModel.exportDocument(ExportFormat.PDF) },
                enabled = !uiState.isExporting,
                modifier = Modifier
                  .weight(1f)
                  .testTag("docs_export_pdf_button"),
              ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(localized(LocalizedText("خروجی PDF", "Export PDF")))
              }
            }
          }
        }
      }
    }
  }
}

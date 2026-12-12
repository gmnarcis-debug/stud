package red.line.studentsuite.feature.pdf.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.pdf.domain.PdfLibraryItem

@Composable
fun PdfViewerSection(
  uiState: PdfUiState,
  onPickSafPdf: () -> Unit,
  onSelectWorkspacePdf: (PdfLibraryItem) -> Unit,
  onGoToPage: (Int) -> Unit,
  onZoomChange: (Float) -> Unit,
  onRotateView: () -> Unit,
  onToggleFullscreen: (Boolean) -> Unit,
  onSaveSafCopy: (PdfLibraryItem) -> Unit,
  onSharePdf: (PdfLibraryItem) -> Unit,
  onPrintPdf: (PdfLibraryItem) -> Unit,
) {
  var showGoToDialog by remember { mutableStateOf(false) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("pdf_viewer_section")) {
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = localized(LocalizedText("باز کردن PDF", "Open PDF Document")),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Button(
          onClick = onPickSafPdf,
          modifier = Modifier.testTag("pdf_open_saf_button"),
        ) {
          Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(localized(LocalizedText("انتخاب از حافظه", "Pick File")))
        }
      }

      if (uiState.libraryPdfs.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Text(
          text = localized(LocalizedText("فایل‌های PDF موجود در فضا:", "Workspace PDFs:")),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          uiState.libraryPdfs.forEach { pdf ->
            FilterChip(
              selected = uiState.openedPdf?.path == pdf.path,
              onClick = { onSelectWorkspacePdf(pdf) },
              label = {
                Text(
                  text = "${pdf.name} (${pdf.pageCount}ص)",
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
            )
          }
        }
      }
    }

    val opened = uiState.openedPdf
    if (opened == null) {
      EmptyStatePanel(
        icon = Icons.Rounded.PictureAsPdf,
        title = LocalizedText("هنوز فایلی برای مطالعه باز نشده", "No PDF Opened Yet"),
        description = LocalizedText(
          "یک فایل PDF را از حافظه دستگاه انتخاب کنید یا از فایل‌های ساخته‌شده در بخش‌های جزوه و اسکنر استفاده نمایید.",
          "Pick any PDF via system picker or select one generated from Notes or the Document Scanner.",
        ),
      )
    } else {
      StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = opened.name,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = localized(
                LocalizedText(
                  "صفحه ${uiState.viewerPageIndex + 1} از ${opened.pageCount} • ${(opened.sizeBytes / 1024).coerceAtLeast(1)} KB",
                  "Page ${uiState.viewerPageIndex + 1} of ${opened.pageCount} • ${(opened.sizeBytes / 1024).coerceAtLeast(1)} KB",
                ),
              ),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Row {
            IconButton(onClick = { onSaveSafCopy(opened) }) {
              Icon(Icons.Rounded.SaveAlt, contentDescription = localized(LocalizedText("ذخیره در دستگاه", "Save Copy")))
            }
            IconButton(onClick = { onSharePdf(opened) }) {
              Icon(Icons.Rounded.Share, contentDescription = localized(LocalizedText("اشتراک‌گذاری", "Share")))
            }
            IconButton(onClick = { onPrintPdf(opened) }) {
              Icon(Icons.Rounded.Print, contentDescription = localized(LocalizedText("چاپ", "Print")))
            }
            IconButton(onClick = { onToggleFullscreen(true) }) {
              Icon(Icons.Rounded.Fullscreen, contentDescription = localized(LocalizedText("تمام‌صفحه", "Fullscreen")))
            }
          }
        }

        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = { onGoToPage(uiState.viewerPageIndex - 1) },
            enabled = uiState.viewerPageIndex > 0,
          ) {
            Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(localized(LocalizedText("قبلی", "Prev")))
          }
          OutlinedButton(onClick = { showGoToDialog = true }) {
            Text("${uiState.viewerPageIndex + 1} / ${opened.pageCount}")
          }
          OutlinedButton(
            onClick = { onGoToPage(uiState.viewerPageIndex + 1) },
            enabled = uiState.viewerPageIndex + 1 < opened.pageCount,
          ) {
            Text(localized(LocalizedText("بعدی", "Next")))
            Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = null, modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = { onZoomChange(-0.25f) }) {
            Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out")
          }
          Text(
            text = "${(uiState.viewerZoomScale * 100).toInt()}%",
            style = MaterialTheme.typography.labelMedium,
          )
          IconButton(onClick = { onZoomChange(0.25f) }) {
            Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in")
          }
          IconButton(onClick = onRotateView) {
            Icon(Icons.Rounded.RotateRight, contentDescription = localized(LocalizedText("چرخش نما", "Rotate View")))
          }
        }

        Spacer(Modifier.height(10.dp))
        ViewerPageCanvas(
          uiState = uiState,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 340.dp, max = 520.dp),
        )
      }
    }
  }

  if (showGoToDialog && uiState.openedPdf != null) {
    var input by remember { mutableStateOf((uiState.viewerPageIndex + 1).toString()) }
    AlertDialog(
      onDismissRequest = { showGoToDialog = false },
      title = { Text(localized(LocalizedText("رفتن به صفحه", "Go to Page"))) },
      text = {
        OutlinedTextField(
          value = input,
          onValueChange = { input = it.filter { ch -> ch.isDigit() } },
          label = { Text("1 .. ${uiState.openedPdf.pageCount}") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val page = input.toIntOrNull()
            if (page != null) onGoToPage(page - 1)
            showGoToDialog = false
          },
        ) {
          Text(localized(LocalizedText("برو", "Go")))
        }
      },
      dismissButton = {
        TextButton(onClick = { showGoToDialog = false }) {
          Text(localized(LocalizedText("انصراف", "Cancel")))
        }
      },
    )
  }

  if (uiState.isFullscreen && uiState.openedPdf != null) {
    Dialog(
      onDismissRequest = { onToggleFullscreen(false) },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
      ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${uiState.openedPdf.name} • ${uiState.viewerPageIndex + 1}/${uiState.openedPdf.pageCount}",
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onGoToPage(uiState.viewerPageIndex - 1) }, enabled = uiState.viewerPageIndex > 0) {
              Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous")
            }
            IconButton(onClick = { onGoToPage(uiState.viewerPageIndex + 1) }, enabled = uiState.viewerPageIndex + 1 < uiState.openedPdf.pageCount) {
              Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next")
            }
            IconButton(onClick = { onZoomChange(0.25f) }) {
              Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in")
            }
            IconButton(onClick = { onZoomChange(-0.25f) }) {
              Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out")
            }
            IconButton(onClick = { onToggleFullscreen(false) }) {
              Icon(Icons.Rounded.Close, contentDescription = localized(LocalizedText("بستن تمام‌صفحه", "Close Fullscreen")))
            }
          }
          ViewerPageCanvas(
            uiState = uiState,
            modifier = Modifier.fillMaxSize().weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun ViewerPageCanvas(
  uiState: PdfUiState,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(Color(0xFFE2E8F0)),
    contentAlignment = Alignment.Center,
  ) {
    val bmp = uiState.currentPageBitmap
    when {
      uiState.isRenderingPage -> CircularProgressIndicator()
      bmp != null && !bmp.isRecycled -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(12.dp),
          contentAlignment = Alignment.Center,
        ) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "PDF Page ${uiState.viewerPageIndex + 1}",
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxWidth()
              .graphicsLayer(
                scaleX = uiState.viewerZoomScale,
                scaleY = uiState.viewerZoomScale,
                rotationZ = uiState.viewerRotationDegrees.toFloat(),
              ),
          )
        }
      }
      else -> {
        Text(
          text = localized(LocalizedText("در انتظار بارگذاری صفحه...", "Waiting to render page...")),
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFF475569),
        )
      }
    }
  }
}

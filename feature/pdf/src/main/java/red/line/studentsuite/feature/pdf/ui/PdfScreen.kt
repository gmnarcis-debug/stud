package red.line.studentsuite.feature.pdf.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.pdf.domain.NormalizedCornerPoint
import red.line.studentsuite.feature.pdf.domain.PdfCompressionPreset
import red.line.studentsuite.feature.pdf.domain.PdfLibraryItem
import red.line.studentsuite.feature.pdf.domain.PdfOperationKind
import red.line.studentsuite.feature.pdf.domain.PdfSubTool
import red.line.studentsuite.feature.pdf.domain.ScanFilterMode

@Composable
fun PdfScreen(
  uiState: PdfUiState,
  onSelectTab: (PdfSubTool) -> Unit,
  onImportPdfUri: (Uri, Boolean) -> Unit,
  onOpenPdfInViewer: (PdfLibraryItem) -> Unit,
  onGoToViewerPage: (Int) -> Unit,
  onViewerZoom: (Float) -> Unit,
  onViewerRotate: () -> Unit,
  onToggleFullscreen: (Boolean) -> Unit,
  onSelectOperation: (PdfOperationKind) -> Unit,
  onSelectTargetPdfForOps: (PdfLibraryItem) -> Unit,
  onAddToMergeQueue: (String) -> Unit,
  onMoveMergeItem: (Int, Int) -> Unit,
  onRemoveMergeItem: (Int) -> Unit,
  onExecuteMerge: (String) -> Unit,
  onExecuteSplitRange: (Int, Int, String) -> Unit,
  onExecuteExtractPages: (List<Int>, String) -> Unit,
  onExecuteDeletePages: (Set<Int>, String) -> Unit,
  onExecuteReorderPages: (List<Int>, String) -> Unit,
  onExecuteRotatePages: (Set<Int>, Int, String) -> Unit,
  onImportImagesForPdf: (List<Uri>) -> Unit,
  onClearSelectedImagesForPdf: () -> Unit,
  onExecuteImagesToPdf: (String, Boolean) -> Unit,
  onSetCompressionPreset: (PdfCompressionPreset) -> Unit,
  onSetCompressRasterFallback: (Boolean) -> Unit,
  onExecuteCompress: (String) -> Unit,
  onCapturedScanFile: (java.io.File) -> Unit,
  onImportScanImages: (List<Uri>) -> Unit,
  onSelectScanDraft: (Int) -> Unit,
  onRemoveScanDraft: (Int) -> Unit,
  onUpdateScanCorner: (Int, NormalizedCornerPoint) -> Unit,
  onUpdateScanBrightnessContrast: (Float, Float) -> Unit,
  onSetScanFilterMode: (ScanFilterMode) -> Unit,
  onRotateActiveScan90: () -> Unit,
  onReprocessActiveScan: () -> Unit,
  onCompileScansToPdf: (String) -> Unit,
  onSaveOutputToSaf: (String, Uri) -> Unit,
  onCreateShareIntent: (String) -> Intent,
  onCreateOpenExternalIntent: (String) -> Intent,
  onPrintPdf: (String) -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var pendingSafExportPath by remember { mutableStateOf<String?>(null) }

  val safOpenPdfLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      onImportPdfUri(uri, uiState.activeTab == PdfSubTool.VIEWER)
    }
  }

  val safSavePdfLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri ->
    val path = pendingSafExportPath
    if (uri != null && path != null) {
      onSaveOutputToSaf(path, uri)
    }
    pendingSafExportPath = null
  }

  val multiImagePickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30),
  ) { uris ->
    if (uris.isNotEmpty()) {
      onImportImagesForPdf(uris)
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("pdf_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 860.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        SectionHeader(
          title = LocalizedText("ابزارهای PDF و اسکنر", "PDF Toolkit & Scanner"),
          subtitle = LocalizedText("مشاهده‌گر، ویرایش صفحه، کاهش حجم و اسکن اسناد", "Offline viewer, page tools, compression & scanner"),
        )
      }

      if (uiState.isBusy) {
        item {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
      }

      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PdfSubTool.entries.forEach { tab ->
            FilterChip(
              selected = uiState.activeTab == tab,
              onClick = { onSelectTab(tab) },
              label = { Text(localized(tab.label)) },
              modifier = Modifier.testTag("pdf_tab_${tab.name}"),
            )
          }
        }
      }

      uiState.errorMessage?.let { err ->
        item {
          StudentSuiteCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.errorContainer,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Text(
                text = localized(err),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
              )
              OutlinedButton(onClick = onDismissNotice) {
                Text(localized(LocalizedText("بستن", "Dismiss")))
              }
            }
          }
        }
      }

      uiState.lastOutputPdf?.let { outPdf ->
        item {
          StudentSuiteCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
          ) {
            Text(
              text = localized(LocalizedText("خروجی آماده شد: ${outPdf.name}", "Output Ready: ${outPdf.name}")),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = localized(LocalizedText("${outPdf.pageCount} صفحه • ${formatBytesShort(outPdf.sizeBytes)}", "${outPdf.pageCount} pages • ${formatBytesShort(outPdf.sizeBytes)}")),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(onClick = { onOpenPdfInViewer(outPdf) }) {
                Text(localized(LocalizedText("مشاهده", "Open Viewer")))
              }
              OutlinedButton(
                onClick = {
                  pendingSafExportPath = outPdf.path
                  safSavePdfLauncher.launch(outPdf.name)
                },
              ) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(localized(LocalizedText("ذخیره در حافظه", "Save Copy")))
              }
              IconButton(onClick = { runCatching { context.startActivity(onCreateShareIntent(outPdf.path)) } }) {
                Icon(Icons.Rounded.Share, contentDescription = localized(LocalizedText("اشتراک‌گذاری", "Share")))
              }
              IconButton(onClick = { onPrintPdf(outPdf.path) }) {
                Icon(Icons.Rounded.Print, contentDescription = localized(LocalizedText("چاپ", "Print")))
              }
              IconButton(onClick = { runCatching { context.startActivity(onCreateOpenExternalIntent(outPdf.path)) } }) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = localized(LocalizedText("باز کردن با برنامه دیگر", "Open External")))
              }
            }
          }
        }
      }

      item {
        when (uiState.activeTab) {
          PdfSubTool.VIEWER -> {
            PdfViewerSection(
              uiState = uiState,
              onPickSafPdf = { safOpenPdfLauncher.launch(arrayOf("application/pdf")) },
              onSelectWorkspacePdf = onOpenPdfInViewer,
              onGoToPage = onGoToViewerPage,
              onZoomChange = onViewerZoom,
              onRotateView = onViewerRotate,
              onToggleFullscreen = onToggleFullscreen,
              onSaveSafCopy = { item ->
                pendingSafExportPath = item.path
                safSavePdfLauncher.launch(item.name)
              },
              onSharePdf = { item ->
                runCatching { context.startActivity(onCreateShareIntent(item.path)) }
              },
              onPrintPdf = { item -> onPrintPdf(item.path) },
            )
          }

          PdfSubTool.OPERATIONS -> {
            PdfOperationsSection(
              uiState = uiState,
              onSelectOperation = onSelectOperation,
              onSelectTargetPdf = onSelectTargetPdfForOps,
              onPickSafPdfForMerge = { safOpenPdfLauncher.launch(arrayOf("application/pdf")) },
              onAddToMergeQueue = onAddToMergeQueue,
              onMoveMergeItem = onMoveMergeItem,
              onRemoveMergeItem = onRemoveMergeItem,
              onExecuteMerge = onExecuteMerge,
              onExecuteSplitRange = onExecuteSplitRange,
              onExecuteExtractPages = onExecuteExtractPages,
              onExecuteDeletePages = onExecuteDeletePages,
              onExecuteReorderPages = onExecuteReorderPages,
              onExecuteRotatePages = onExecuteRotatePages,
              onPickImagesForPdf = {
                multiImagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              },
              onClearSelectedImages = onClearSelectedImagesForPdf,
              onExecuteImagesToPdf = onExecuteImagesToPdf,
              onSetCompressionPreset = onSetCompressionPreset,
              onSetCompressRasterFallback = onSetCompressRasterFallback,
              onExecuteCompress = onExecuteCompress,
            )
          }

          PdfSubTool.SCANNER -> {
            PdfScannerSection(
              uiState = uiState,
              onCapturedImageFile = onCapturedScanFile,
              onImportScanImages = onImportScanImages,
              onSelectDraft = onSelectScanDraft,
              onRemoveDraft = onRemoveScanDraft,
              onUpdateCorner = onUpdateScanCorner,
              onUpdateBrightnessContrast = onUpdateScanBrightnessContrast,
              onSetFilterMode = onSetScanFilterMode,
              onRotate90 = onRotateActiveScan90,
              onApplyProcessing = onReprocessActiveScan,
              onCompileToPdf = onCompileScansToPdf,
            )
          }
        }
      }

      item { Spacer(Modifier.height(16.dp)) }
    }
  }
}

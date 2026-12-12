package red.line.studentsuite.feature.pdf.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.io.File
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.pdf.domain.PdfCompressionPreset
import red.line.studentsuite.feature.pdf.domain.PdfLibraryItem
import red.line.studentsuite.feature.pdf.domain.PdfOperationKind

@Composable
fun PdfOperationsSection(
  uiState: PdfUiState,
  onSelectOperation: (PdfOperationKind) -> Unit,
  onSelectTargetPdf: (PdfLibraryItem) -> Unit,
  onPickSafPdfForMerge: () -> Unit,
  onAddToMergeQueue: (String) -> Unit,
  onMoveMergeItem: (Int, Int) -> Unit,
  onRemoveMergeItem: (Int) -> Unit,
  onExecuteMerge: (String) -> Unit,
  onExecuteSplitRange: (Int, Int, String) -> Unit,
  onExecuteExtractPages: (List<Int>, String) -> Unit,
  onExecuteDeletePages: (Set<Int>, String) -> Unit,
  onExecuteReorderPages: (List<Int>, String) -> Unit,
  onExecuteRotatePages: (Set<Int>, Int, String) -> Unit,
  onPickImagesForPdf: () -> Unit,
  onClearSelectedImages: () -> Unit,
  onExecuteImagesToPdf: (String, Boolean) -> Unit,
  onSetCompressionPreset: (PdfCompressionPreset) -> Unit,
  onSetCompressRasterFallback: (Boolean) -> Unit,
  onExecuteCompress: (String) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("pdf_operations_section")) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PdfOperationKind.entries.forEach { op ->
        FilterChip(
          selected = uiState.selectedOperation == op,
          onClick = { onSelectOperation(op) },
          label = { Text(localized(op.label)) },
          modifier = Modifier.testTag("pdf_op_chip_${op.name}"),
        )
      }
    }

    if (uiState.selectedOperation != PdfOperationKind.MERGE && uiState.selectedOperation != PdfOperationKind.IMAGES_TO_PDF) {
      TargetPdfSelectorCard(
        pdfs = uiState.libraryPdfs,
        selected = uiState.targetPdfForOps,
        onSelect = onSelectTargetPdf,
      )
    }

    when (uiState.selectedOperation) {
      PdfOperationKind.MERGE -> {
        var outName by remember { mutableStateOf("merged_document") }
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = localized(LocalizedText("ادغام چند فایل PDF", "Merge Multiple PDFs")),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPickSafPdfForMerge) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text(localized(LocalizedText("افزودن از حافظه", "Add from Storage")))
            }
          }
          if (uiState.libraryPdfs.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              uiState.libraryPdfs.forEach { pdf ->
                FilterChip(
                  selected = uiState.mergeQueuePaths.contains(pdf.path),
                  onClick = { onAddToMergeQueue(pdf.path) },
                  label = { Text("+ ${pdf.name}") },
                )
              }
            }
          }
          Spacer(Modifier.height(8.dp))
          uiState.mergeQueuePaths.forEachIndexed { idx, path ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("${idx + 1}. ${File(path).name}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
              IconButton(onClick = { onMoveMergeItem(idx, -1) }, enabled = idx > 0) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = { onMoveMergeItem(idx, 1) }, enabled = idx < uiState.mergeQueuePaths.lastIndex) {
                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = { onRemoveMergeItem(idx) }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
              }
            }
          }
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = outName,
            onValueChange = { outName = it },
            label = { Text(localized(LocalizedText("نام فایل خروجی", "Output File Name"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = { onExecuteMerge(outName) },
            enabled = uiState.mergeQueuePaths.size >= 2 && !uiState.isBusy,
            modifier = Modifier.fillMaxWidth().testTag("pdf_merge_execute_button"),
          ) {
            Icon(Icons.Rounded.Merge, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(localized(LocalizedText("ادغام و ساخت کپی جدید", "Merge into New PDF")))
          }
        }
      }

      PdfOperationKind.SPLIT_RANGE -> {
        val target = uiState.targetPdfForOps
        var fromText by remember(target) { mutableStateOf("1") }
        var toText by remember(target) { mutableStateOf((target?.pageCount ?: 1).toString()) }
        var outName by remember(target) { mutableStateOf("${target?.name?.substringBeforeLast('.') ?: "doc"}_split") }
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = localized(LocalizedText("تقسیم بر اساس بازه صفحات", "Split by Page Range")),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = fromText,
              onValueChange = { fromText = it.filter { c -> c.isDigit() } },
              label = { Text(localized(LocalizedText("از صفحه", "From Page"))) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = toText,
              onValueChange = { toText = it.filter { c -> c.isDigit() } },
              label = { Text(localized(LocalizedText("تا صفحه", "To Page"))) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = outName,
            onValueChange = { outName = it },
            label = { Text(localized(LocalizedText("نام فایل خروجی", "Output Name"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = {
              val s = fromText.toIntOrNull() ?: 1
              val e = toText.toIntOrNull() ?: s
              onExecuteSplitRange(s, e, outName)
            },
            enabled = target != null && !uiState.isBusy,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(localized(LocalizedText("جدا کردن بازه", "Split Range")))
          }
        }
      }

      PdfOperationKind.EXTRACT_PAGES, PdfOperationKind.DELETE_PAGES -> {
        val target = uiState.targetPdfForOps
        val isDelete = uiState.selectedOperation == PdfOperationKind.DELETE_PAGES
        var spec by remember(target, isDelete) { mutableStateOf("1") }
        var outName by remember(target, isDelete) {
          mutableStateOf("${target?.name?.substringBeforeLast('.') ?: "doc"}_${if (isDelete) "deleted" else "extracted"}")
        }
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = localized(
              if (isDelete) LocalizedText("حذف صفحات انتخابی", "Delete Selected Pages")
              else LocalizedText("استخراج صفحات دلخواه", "Extract Selected Pages"),
            ),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(6.dp))
          if (target != null) {
            Text(
              text = localized(LocalizedText("تعداد کل صفحات: ${target.pageCount} (مثلاً: 1, 3, 4-6)", "Total pages: ${target.pageCount} (e.g. 1, 3, 4-6)")),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = spec,
            onValueChange = { spec = it },
            label = { Text(localized(LocalizedText("شماره صفحات", "Page Numbers"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = outName,
            onValueChange = { outName = it },
            label = { Text(localized(LocalizedText("نام خروجی", "Output Name"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = {
              val parsed = parsePageSpec(spec, target?.pageCount ?: 1)
              if (isDelete) {
                onExecuteDeletePages(parsed.toSet(), outName)
              } else {
                onExecuteExtractPages(parsed, outName)
              }
            },
            enabled = target != null && !uiState.isBusy,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              localized(
                if (isDelete) LocalizedText("حذف صفحات و ساخت کپی", "Delete & Save New Copy")
                else LocalizedText("استخراج صفحات", "Extract Pages"),
              ),
            )
          }
        }
      }

      PdfOperationKind.REORDER_PAGES -> {
        val target = uiState.targetPdfForOps
        var pageOrder by remember(target) {
          mutableStateOf(
            if (target != null && target.pageCount > 0) (1..target.pageCount).toList() else emptyList(),
          )
        }
        LaunchedEffect(target?.path, target?.pageCount) {
          pageOrder = if (target != null && target.pageCount > 0) (1..target.pageCount).toList() else emptyList()
        }
        var outName by remember(target) { mutableStateOf("${target?.name?.substringBeforeLast('.') ?: "doc"}_reordered") }
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = localized(LocalizedText("تغییر ترتیب صفحات", "Reorder PDF Pages")),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(8.dp))
          pageOrder.forEachIndexed { idx, pgNum ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = localized(LocalizedText("موقعیت ${idx + 1}: صفحه اصلی $pgNum", "Position ${idx + 1}: Original Page $pgNum")),
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = {
                  if (idx > 0) {
                    pageOrder = pageOrder.toMutableList().apply {
                      val x = removeAt(idx)
                      add(idx - 1, x)
                    }
                  }
                },
                enabled = idx > 0,
              ) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Up", modifier = Modifier.size(18.dp))
              }
              IconButton(
                onClick = {
                  if (idx < pageOrder.lastIndex) {
                    pageOrder = pageOrder.toMutableList().apply {
                      val x = removeAt(idx)
                      add(idx + 1, x)
                    }
                  }
                },
                enabled = idx < pageOrder.lastIndex,
              ) {
                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Down", modifier = Modifier.size(18.dp))
              }
            }
          }
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = outName,
            onValueChange = { outName = it },
            label = { Text(localized(LocalizedText("نام خروجی", "Output Name"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = { onExecuteReorderPages(pageOrder, outName) },
            enabled = target != null && pageOrder.isNotEmpty() && !uiState.isBusy,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(localized(LocalizedText("ذخیره ترتیب جدید", "Save Reordered PDF")))
          }
        }
      }

      PdfOperationKind.ROTATE_PAGES -> {
        val target = uiState.targetPdfForOps
        var targetPagesSpec by remember(target) { mutableStateOf("") }
        var rotationDeg by remember { mutableIntStateOf(90) }
        var outName by remember(target) { mutableStateOf("${target?.name?.substringBeforeLast('.') ?: "doc"}_rotated") }
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = localized(LocalizedText("چرخش صفحات", "Rotate PDF Pages")),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(90, 180, 270).forEach { deg ->
              FilterChip(
                selected = rotationDeg == deg,
                onClick = { rotationDeg = deg },
                label = { Text("${deg}°") },
              )
            }
          }
          Spacer(Modifier.height(6.dp))
          OutlinedTextField(
            value = targetPagesSpec,
            onValueChange = { targetPagesSpec = it },
            label = { Text(localized(LocalizedText("صفحات (خالی = همه صفحات، مثلاً 1,2)", "Pages (empty = all, e.g. 1,2)"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = outName,
            onValueChange = { outName = it },
            label = { Text(localized(LocalizedText("نام خروجی", "Output Name"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = {
              val pages = if (targetPagesSpec.isBlank()) {
                emptySet()
              } else {
                parsePageSpec(targetPagesSpec, target?.pageCount ?: 1).toSet()
              }
              onExecuteRotatePages(pages, rotationDeg, outName)
            },
            enabled = target != null && !uiState.isBusy,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(localized(LocalizedText("اعمال چرخش و ذخیره", "Rotate & Save")))
          }
        }
      }

      PdfOperationKind.IMAGES_TO_PDF -> {
        var outName by remember { mutableStateOf("images_bundle") }
        var fitA4 by remember { mutableStateOf(true) }
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = localized(LocalizedText("تبدیل تصاویر به PDF", "Convert Images to PDF")),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPickImagesForPdf, modifier = Modifier.testTag("pdf_pick_images_button")) {
              Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(localized(LocalizedText("انتخاب تصاویر", "Select Images")))
            }
            if (uiState.selectedImagePaths.isNotEmpty()) {
              OutlinedButton(onClick = onClearSelectedImages) {
                Text(localized(LocalizedText("پاک کردن (${uiState.selectedImagePaths.size})", "Clear (${uiState.selectedImagePaths.size})")))
              }
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = fitA4, onCheckedChange = { fitA4 = it })
            Text(localized(LocalizedText("تنظیم در اندازه استاندارد A4", "Fit pages cleanly to A4")))
          }
          OutlinedTextField(
            value = outName,
            onValueChange = { outName = it },
            label = { Text(localized(LocalizedText("نام PDF خروجی", "Output PDF Name"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = { onExecuteImagesToPdf(outName, fitA4) },
            enabled = uiState.selectedImagePaths.isNotEmpty() && !uiState.isBusy,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(localized(LocalizedText("ساخت فایل PDF از ${uiState.selectedImagePaths.size} تصویر", "Build PDF from ${uiState.selectedImagePaths.size} images")))
          }
        }
      }

      PdfOperationKind.COMPRESS -> {
        val target = uiState.targetPdfForOps
        var outName by remember(target) { mutableStateOf("${target?.name?.substringBeforeLast('.') ?: "doc"}_compressed") }
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = localized(LocalizedText("کاهش حجم هوشمند PDF", "Compress PDF File")),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(6.dp))
          if (target != null) {
            Text(
              text = localized(LocalizedText("حجم فعلی: ${formatBytesShort(target.sizeBytes)}", "Original size: ${formatBytesShort(target.sizeBytes)}")),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PdfCompressionPreset.entries.forEach { preset ->
              FilterChip(
                selected = uiState.compressionPreset == preset,
                onClick = { onSetCompressionPreset(preset) },
                label = { Text(localized(preset.label)) },
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
              checked = uiState.compressRasterFallback,
              onCheckedChange = onSetCompressRasterFallback,
            )
            Text(
              text = localized(
                LocalizedText(
                  "تبدیل صفحات برداری به تصویر در صورت نبود تصویر فشرده‌شدنی (کاهش متن قابل انتخاب)",
                  "Rasterize vector pages if no heavy images exist (trades selectable text for size)",
                ),
              ),
              style = MaterialTheme.typography.bodySmall,
            )
          }
          OutlinedTextField(
            value = outName,
            onValueChange = { outName = it },
            label = { Text(localized(LocalizedText("نام فایل فشرده", "Compressed File Name"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = { onExecuteCompress(outName) },
            enabled = target != null && !uiState.isBusy,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(localized(LocalizedText("شروع کاهش حجم", "Compress PDF")))
          }

          uiState.lastCompressOutcome?.let { outcome ->
            Spacer(Modifier.height(10.dp))
            val r = outcome.report
            val pct = if (r.originalBytes > 0) ((r.savedBytes * 100.0) / r.originalBytes).toInt() else 0
            Text(
              text = localized(
                LocalizedText(
                  "نتیجه: قبل ${formatBytesShort(r.originalBytes)} ← بعد ${formatBytesShort(r.compressedBytes)} ($pct٪ کاهش • ${r.recompressedImages} تصویر بهینه‌سازی شد)",
                  "Result: ${formatBytesShort(r.originalBytes)} -> ${formatBytesShort(r.compressedBytes)} ($pct% saved • ${r.recompressedImages} images recompressed)",
                ),
              ),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
            )
            outcome.technicalNotice?.let { notice ->
              Spacer(Modifier.height(4.dp))
              Text(
                text = localized(notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TargetPdfSelectorCard(
  pdfs: List<PdfLibraryItem>,
  selected: PdfLibraryItem?,
  onSelect: (PdfLibraryItem) -> Unit,
) {
  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = localized(LocalizedText("انتخاب فایل PDF هدف", "Select Target PDF")),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(6.dp))
    if (pdfs.isEmpty()) {
      Text(
        text = localized(LocalizedText("فایلی در فضا نیست؛ ابتدا از بخش مشاهده‌گر یا اسکنر فایل اضافه کنید.", "No PDFs in workspace yet. Open from storage or scan one first.")),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        pdfs.forEach { pdf ->
          FilterChip(
            selected = selected?.path == pdf.path,
            onClick = { onSelect(pdf) },
            label = { Text("${pdf.name} (${pdf.pageCount}ص)") },
          )
        }
      }
    }
  }
}

internal fun parsePageSpec(spec: String, maxPages: Int): List<Int> {
  val result = mutableListOf<Int>()
  spec.split(',', '،', ' ').forEach { token ->
    val t = token.trim()
    if (t.contains('-')) {
      val parts = t.split('-')
      val a = parts.getOrNull(0)?.trim()?.toIntOrNull()
      val b = parts.getOrNull(1)?.trim()?.toIntOrNull()
      if (a != null && b != null) {
        val lo = minOf(a, b).coerceIn(1, maxPages.coerceAtLeast(1))
        val hi = maxOf(a, b).coerceIn(1, maxPages.coerceAtLeast(1))
        for (p in lo..hi) {
          if (p !in result) result.add(p)
        }
      }
    } else {
      val n = t.toIntOrNull()
      if (n != null && n in 1..maxPages.coerceAtLeast(1) && n !in result) {
        result.add(n)
      }
    }
  }
  return result
}

internal fun formatBytesShort(bytes: Long): String =
  when {
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "${(bytes / 1024L)} KB"
    else -> "$bytes B"
  }

package red.line.studentsuite.feature.spreadsheet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.xlsx.FormulaEvaluationResult
import red.line.studentsuite.core.export.xlsx.SpreadsheetFormulaEvaluator
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetChartSpec
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetFilterMode
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetSheet
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetWorkbook

@Composable
internal fun SheetChartPreviewCard(
  chart: SpreadsheetChartSpec,
  sheet: SpreadsheetSheet,
  evalMap: Map<Pair<Int, Int>, FormulaEvaluationResult>,
  onDelete: () -> Unit,
) {
  val (cats, vals) = remember(chart, sheet.cells, evalMap) {
    SpreadsheetWorkbook.resolveChartData(sheet, evalMap, chart.categoriesRange, chart.valuesRange)
  }
  val palette = listOf(Color(0xFF4F46E5), Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFEC4899))
  val safeVals = vals.map { it.coerceAtLeast(0.0) }.ifEmpty { listOf(1.0) }

  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("${chart.title} (${chart.chartKind.name})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        TextButton(onClick = onDelete) {
          Text(localized(LocalizedText("حذف", "Remove")), color = MaterialTheme.colorScheme.error)
        }
      }
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(120.dp),
      ) {
        when (chart.chartKind) {
          ExportChartKind.BAR -> {
            val maxV = (safeVals.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
            val slotW = size.width / safeVals.size.coerceAtLeast(1)
            val barW = slotW * 0.56f
            safeVals.forEachIndexed { idx, v ->
              val barH = ((v / maxV).toFloat()) * (size.height * 0.88f)
              val x = idx * slotW + (slotW - barW) / 2f
              drawRect(palette[idx % palette.size], topLeft = Offset(x, size.height - barH), size = Size(barW, barH))
            }
          }
          ExportChartKind.LINE -> {
            val maxV = (safeVals.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
            val path = Path()
            safeVals.forEachIndexed { idx, v ->
              val x = if (safeVals.size == 1) size.width / 2f else idx * (size.width / (safeVals.size - 1))
              val y = size.height - ((v / maxV).toFloat() * size.height * 0.85f) - 6f
              if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
              drawCircle(palette[0], radius = 5f, center = Offset(x, y))
            }
            drawPath(path, color = palette[0], style = Stroke(width = 3.5f))
          }
          ExportChartKind.PIE -> {
            val total = safeVals.sum().takeIf { it > 0.0 } ?: 1.0
            val side = minOf(size.width, size.height) * 0.88f
            val left = (size.width - side) / 2f
            val top = (size.height - side) / 2f
            var angle = -90f
            safeVals.forEachIndexed { idx, v ->
              val sweep = ((v / total) * 360.0).toFloat()
              drawArc(palette[idx % palette.size], angle, sweep, useCenter = true, topLeft = Offset(left, top), size = Size(side, side))
              angle += sweep
            }
          }
        }
      }
      Text(
        text = cats.zip(vals).joinToString(" • ") { (c, v) -> "$c: ${FormulaEvaluationResult.formatDisplayNumber(v)}" },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SortFilterDialog(
  colName: String,
  currentMode: SpreadsheetFilterMode,
  currentQuery: String,
  onSortAsc: (Boolean) -> Unit,
  onSortDesc: (Boolean) -> Unit,
  onApplyFilter: (SpreadsheetFilterMode, String) -> Unit,
  onClearFilter: () -> Unit,
  onDismiss: () -> Unit,
) {
  var keepHeader by remember { mutableStateOf(true) }
  var mode by remember { mutableStateOf(if (currentMode == SpreadsheetFilterMode.NONE) SpreadsheetFilterMode.CONTAINS else currentMode) }
  var query by remember { mutableStateOf(currentQuery) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(localized(LocalizedText("مرتب‌سازی و فیلتر ستون $colName", "Sort & Filter Column $colName"))) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text(localized(LocalizedText("حفظ ردیف اول به‌عنوان عنوان", "Keep Row 1 as Header")), style = MaterialTheme.typography.bodySmall)
          Switch(checked = keepHeader, onCheckedChange = { keepHeader = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { onSortAsc(keepHeader); onDismiss() }, modifier = Modifier.weight(1f)) {
            Text(localized(LocalizedText("صعودی (A→Z)", "Sort Asc")))
          }
          OutlinedButton(onClick = { onSortDesc(keepHeader); onDismiss() }, modifier = Modifier.weight(1f)) {
            Text(localized(LocalizedText("نزولی (Z→A)", "Sort Desc")))
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          SpreadsheetFilterMode.entries.filter { it != SpreadsheetFilterMode.NONE }.forEach { m ->
            FilterChip(
              selected = mode == m,
              onClick = { mode = m },
              label = { Text(localized(m.label)) },
            )
          }
        }
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text(localized(LocalizedText("مقدار فیلتر", "Filter value"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onApplyFilter(mode, query); onDismiss() }) {
        Text(localized(LocalizedText("اعمال فیلتر", "Apply Filter")))
      }
    },
    dismissButton = {
      Row {
        TextButton(onClick = { onClearFilter(); onDismiss() }) {
          Text(localized(LocalizedText("پاک کردن فیلتر", "Clear Filter")))
        }
        TextButton(onClick = onDismiss) {
          Text(localized(LocalizedText("بستن", "Close")))
        }
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChartBuilderDialog(
  onAddChart: (String, ExportChartKind, String, String) -> Unit,
  onDismiss: () -> Unit,
) {
  var title by remember { mutableStateOf("نمودار داده‌ها") }
  var kind by remember { mutableStateOf(ExportChartKind.BAR) }
  var catRange by remember { mutableStateOf("A2:A5") }
  var valRange by remember { mutableStateOf("B2:B5") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(localized(LocalizedText("افزودن نمودار از سلول‌ها", "Insert Chart from Cells"))) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(localized(LocalizedText("عنوان نمودار", "Chart Title"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ExportChartKind.entries.forEach { k ->
            FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.name) })
          }
        }
        OutlinedTextField(
          value = catRange,
          onValueChange = { catRange = it },
          label = { Text(localized(LocalizedText("محدوده برچسب‌ها (مثلاً A2:A5)", "Categories Range (e.g. A2:A5)"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = valRange,
          onValueChange = { valRange = it },
          label = { Text(localized(LocalizedText("محدوده مقادیر عددی (مثلاً B2:B5)", "Values Range (e.g. B2:B5)"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onAddChart(title, kind, catRange, valRange); onDismiss() }) {
        Text(localized(LocalizedText("ساخت نمودار", "Add Chart")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("انصراف", "Cancel")))
      }
    },
  )
}

@Composable
internal fun MergeAndSizeDialog(
  selectedColName: String,
  selectedRowOneBased: Int,
  initialWidthChars: Double,
  initialHeightPt: Double,
  onMergeRange: (String) -> Unit,
  onClearMerge: () -> Unit,
  onUpdateSize: (Double, Double) -> Unit,
  onDismiss: () -> Unit,
) {
  var rangeText by remember { mutableStateOf("${selectedColName}${selectedRowOneBased}:${SpreadsheetFormulaEvaluator.colIndexToName(1)}$selectedRowOneBased") }
  var widthChars by remember { mutableDoubleStateOf(initialWidthChars) }
  var heightPt by remember { mutableDoubleStateOf(initialHeightPt) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(localized(LocalizedText("ادغام سلول‌ها و اندازه ستون/ردیف", "Merge & Column/Row Size"))) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(localized(LocalizedText("عرض ستون $selectedColName: ${widthChars.toInt()}", "Column $selectedColName Width: ${widthChars.toInt()}")))
        Slider(
          value = widthChars.toFloat(),
          onValueChange = { widthChars = it.toDouble() },
          valueRange = 8f..40f,
        )
        Text(localized(LocalizedText("ارتفاع ردیف $selectedRowOneBased: ${heightPt.toInt()}pt", "Row $selectedRowOneBased Height: ${heightPt.toInt()}pt")))
        Slider(
          value = heightPt.toFloat(),
          onValueChange = { heightPt = it.toDouble() },
          valueRange = 18f..72f,
        )
        OutlinedTextField(
          value = rangeText,
          onValueChange = { rangeText = it },
          label = { Text(localized(LocalizedText("محدوده ادغام (مثلاً A1:C1)", "Merge Range (e.g. A1:C1)"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { onMergeRange(rangeText); onDismiss() }, modifier = Modifier.weight(1f)) {
            Text(localized(LocalizedText("ادغام محدوده", "Merge")))
          }
          OutlinedButton(onClick = { onClearMerge(); onDismiss() }, modifier = Modifier.weight(1f)) {
            Text(localized(LocalizedText("لغو ادغام", "Unmerge")))
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onUpdateSize(widthChars, heightPt); onDismiss() }) {
        Text(localized(LocalizedText("ذخیره اندازه", "Apply Size")))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(localized(LocalizedText("بستن", "Close")))
      }
    },
  )
}

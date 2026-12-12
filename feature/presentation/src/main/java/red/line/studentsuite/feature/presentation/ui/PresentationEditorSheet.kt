package red.line.studentsuite.feature.presentation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.SlideShapeKind
import red.line.studentsuite.feature.presentation.domain.PresentationElement
import red.line.studentsuite.feature.presentation.domain.PresentationElementKind

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PresentationElementInspector(
  element: PresentationElement,
  onUpdate: ((PresentationElement) -> PresentationElement) -> Unit,
  onMoveLayer: (Int) -> Unit,
  onDelete: () -> Unit,
  onPickImage: () -> Unit,
) {
  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = localized(
            LocalizedText(
              "ویرایش المان (${element.kind.name})",
              "Edit Element (${element.kind.name})",
            ),
          ),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Row {
          IconButton(onClick = { onMoveLayer(-1) }) {
            Icon(Icons.Rounded.ArrowDownward, contentDescription = localized(LocalizedText("عقب‌تر (لایه)", "Send Backward")))
          }
          IconButton(onClick = { onMoveLayer(1) }) {
            Icon(Icons.Rounded.ArrowUpward, contentDescription = localized(LocalizedText("جلوتر (لایه)", "Bring Forward")))
          }
          IconButton(onClick = onDelete, modifier = Modifier.testTag("pres_delete_element_button")) {
            Icon(
              Icons.Rounded.DeleteOutline,
              contentDescription = localized(LocalizedText("حذف المان", "Delete Element")),
              tint = MaterialTheme.colorScheme.error,
            )
          }
        }
      }

      when (element.kind) {
        PresentationElementKind.TEXT -> {
          OutlinedTextField(
            value = element.text,
            onValueChange = { txt -> onUpdate { it.copy(text = txt) } },
            label = { Text(localized(LocalizedText("متن باکس", "Text Content"))) },
            minLines = 2,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("pres_element_text_input"),
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = element.bold,
              onClick = { onUpdate { it.copy(bold = !it.bold) } },
              leadingIcon = { Icon(Icons.Rounded.FormatBold, contentDescription = null) },
              label = { Text("Bold") },
            )
            FilterChip(
              selected = element.italic,
              onClick = { onUpdate { it.copy(italic = !it.italic) } },
              leadingIcon = { Icon(Icons.Rounded.FormatItalic, contentDescription = null) },
              label = { Text("Italic") },
            )
            PdfTextAlignmentHint.entries.forEach { align ->
              FilterChip(
                selected = element.alignment == align,
                onClick = { onUpdate { it.copy(alignment = align) } },
                label = { Text(align.name) },
              )
            }
          }
          Text(
            text = localized(LocalizedText("اندازه قلم: ${element.fontSizePt.toInt()}pt", "Font Size: ${element.fontSizePt.toInt()}pt")),
            style = MaterialTheme.typography.labelMedium,
          )
          Slider(
            value = element.fontSizePt,
            onValueChange = { sz -> onUpdate { it.copy(fontSizePt = sz) } },
            valueRange = 12f..44f,
          )
        }

        PresentationElementKind.IMAGE -> {
          Button(onClick = onPickImage, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Image, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(localized(LocalizedText("انتخاب یا تعویض تصویر از گالری", "Pick / Replace Image")))
          }
          OutlinedTextField(
            value = element.caption,
            onValueChange = { cap -> onUpdate { it.copy(caption = cap) } },
            label = { Text(localized(LocalizedText("توضیح تصویر", "Caption"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        PresentationElementKind.TABLE -> {
          val serialized = element.tableRows.joinToString("\n") { it.joinToString(" | ") }
          OutlinedTextField(
            value = serialized,
            onValueChange = { raw ->
              val rows = raw.lines().filter { it.isNotBlank() }.map { line ->
                line.split("|").map { it.trim() }.ifEmpty { listOf("") }
              }.ifEmpty { listOf(listOf("ستون ۱", "ستون ۲")) }
              onUpdate { it.copy(tableRows = rows) }
            },
            label = { Text(localized(LocalizedText("ردیف‌های جدول (ستون‌ها با | جدا شوند)", "Table rows (separate columns with |)"))) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        PresentationElementKind.CHART -> {
          OutlinedTextField(
            value = element.chartTitle,
            onValueChange = { t -> onUpdate { it.copy(chartTitle = t) } },
            label = { Text(localized(LocalizedText("عنوان نمودار", "Chart Title"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ExportChartKind.entries.forEach { kind ->
              FilterChip(
                selected = element.chartKind == kind,
                onClick = { onUpdate { it.copy(chartKind = kind) } },
                label = { Text(kind.name) },
              )
            }
          }
          OutlinedTextField(
            value = element.chartCategories.joinToString(", "),
            onValueChange = { raw ->
              val cats = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
              if (cats.isNotEmpty()) onUpdate { it.copy(chartCategories = cats) }
            },
            label = { Text(localized(LocalizedText("دسته‌ها (با ویرگول جدا کنید)", "Categories (comma-separated)"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = element.chartValues.joinToString(", "),
            onValueChange = { raw ->
              val vals = raw.split(",").mapNotNull { it.trim().toDoubleOrNull() }
              if (vals.isNotEmpty()) onUpdate { it.copy(chartValues = vals) }
            },
            label = { Text(localized(LocalizedText("مقادیر عددی (با ویرگول)", "Numeric values (comma-separated)"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        PresentationElementKind.SHAPE -> {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SlideShapeKind.entries.forEach { sk ->
              FilterChip(
                selected = element.shapeKind == sk,
                onClick = { onUpdate { it.copy(shapeKind = sk) } },
                label = { Text(sk.name) },
              )
            }
          }
          OutlinedTextField(
            value = element.text,
            onValueChange = { txt -> onUpdate { it.copy(text = txt) } },
            label = { Text(localized(LocalizedText("متن داخل شکل (اختیاری)", "Text inside shape"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      // Position & Size geometry controls (X, Y, Width, Height)
      Text(
        text = localized(LocalizedText("موقعیت و اندازه روی اسلاید", "Position & Size on Slide")),
        style = MaterialTheme.typography.labelLarge,
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.weight(1f)) {
          Text("X: ${(element.xFraction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
          Slider(
            value = element.xFraction,
            onValueChange = { x -> onUpdate { it.copy(xFraction = x.coerceIn(0f, 0.85f)) } },
            valueRange = 0f..0.85f,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text("Y: ${(element.yFraction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
          Slider(
            value = element.yFraction,
            onValueChange = { y -> onUpdate { it.copy(yFraction = y.coerceIn(0f, 0.85f)) } },
            valueRange = 0f..0.85f,
          )
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.weight(1f)) {
          Text(localized(LocalizedText("عرض: ${(element.widthFraction * 100).toInt()}%", "Width: ${(element.widthFraction * 100).toInt()}%")), style = MaterialTheme.typography.labelSmall)
          Slider(
            value = element.widthFraction,
            onValueChange = { w -> onUpdate { it.copy(widthFraction = w.coerceIn(0.10f, 0.96f)) } },
            valueRange = 0.10f..0.96f,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(localized(LocalizedText("ارتفاع: ${(element.heightFraction * 100).toInt()}%", "Height: ${(element.heightFraction * 100).toInt()}%")), style = MaterialTheme.typography.labelSmall)
          Slider(
            value = element.heightFraction,
            onValueChange = { h -> onUpdate { it.copy(heightFraction = h.coerceIn(0.08f, 0.92f)) } },
            valueRange = 0.08f..0.92f,
          )
        }
      }
    }
  }
}

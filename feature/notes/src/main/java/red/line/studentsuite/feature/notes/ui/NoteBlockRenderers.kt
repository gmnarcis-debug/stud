package red.line.studentsuite.feature.notes.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.theme.JetBrainsMonoFontFamily
import red.line.studentsuite.core.designsystem.theme.PlusJakartaSansFontFamily
import red.line.studentsuite.core.designsystem.theme.VazirmatnFontFamily
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.notes.domain.CalloutKind
import red.line.studentsuite.feature.notes.domain.NoteBlock
import red.line.studentsuite.feature.notes.domain.NoteFontChoice
import red.line.studentsuite.feature.notes.domain.NoteListStyle
import red.line.studentsuite.feature.notes.domain.NoteTextAlignment
import red.line.studentsuite.feature.notes.domain.NoteTextDirection
import red.line.studentsuite.feature.notes.domain.NoteTextStyle

@Composable
fun NoteBlockCard(
  block: NoteBlock,
  indexInPage: Int,
  numberedIndex: Int?,
  isSelected: Boolean,
  searchQuery: String,
  onSelect: () -> Unit,
  onUpdate: (NoteBlock) -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onDelete: () -> Unit,
) {
  val matchesSearch = searchQuery.isNotBlank() && when (block) {
    is NoteBlock.TextBlock -> block.text.contains(searchQuery, ignoreCase = true)
    is NoteBlock.FormulaBlock -> block.expression.contains(searchQuery, ignoreCase = true)
    is NoteBlock.CalloutBlock -> block.text.contains(searchQuery, ignoreCase = true)
    is NoteBlock.TableBlock -> block.rows.flatten().any { it.contains(searchQuery, ignoreCase = true) }
    is NoteBlock.ImageBlock -> block.caption.contains(searchQuery, ignoreCase = true)
    is NoteBlock.DateStampBlock -> block.label.contains(searchQuery, ignoreCase = true)
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.medium)
      .clickable { onSelect() }
      .testTag("note_block_$indexInPage"),
    shape = MaterialTheme.shapes.medium,
    color = if (matchesSearch) {
      MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
    } else {
      MaterialTheme.colorScheme.surface
    },
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    ),
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onMoveUp, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Rounded.ArrowUpward, contentDescription = localized(LocalizedText("بالا", "Move up")), modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onMoveDown, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Rounded.ArrowDownward, contentDescription = localized(LocalizedText("پایین", "Move down")), modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
          Icon(
            Icons.Rounded.Close,
            contentDescription = localized(LocalizedText("حذف بخش", "Remove block")),
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
          )
        }
      }

      when (block) {
        is NoteBlock.TextBlock -> TextBlockEditor(
          block = block,
          numberedIndex = numberedIndex,
          onFocus = onSelect,
          onChange = { updated -> onUpdate(updated) },
        )
        is NoteBlock.TableBlock -> TableBlockEditor(
          block = block,
          onChange = { updated -> onUpdate(updated) },
        )
        is NoteBlock.ImageBlock -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          LocalWorkspaceImage(
            path = block.localPath,
            contentDescription = block.caption.ifBlank { "Note image" },
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxWidth()
              .height(210.dp)
              .clip(MaterialTheme.shapes.small),
          )
          OutlinedTextField(
            value = block.caption,
            onValueChange = { onUpdate(block.copy(caption = it)) },
            label = { Text(localized(LocalizedText("توضیح تصویر", "Caption"))) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        is NoteBlock.FormulaBlock -> Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Rounded.Functions, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text(
                text = localized(LocalizedText("فرمول ریاضی", "Math Formula")),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
              )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              OutlinedTextField(
                value = block.expression,
                onValueChange = { onUpdate(block.copy(expression = it)) },
                placeholder = { Text("e.g. ∑ (xᵢ - μ)² / N = σ²") },
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
        is NoteBlock.CalloutBlock -> {
          val bg = when (block.kind) {
            CalloutKind.TIP -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            CalloutKind.WARNING -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            CalloutKind.DEFINITION -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
          }
          val icon = when (block.kind) {
            CalloutKind.TIP -> Icons.Rounded.Lightbulb
            CalloutKind.WARNING -> Icons.Rounded.Warning
            CalloutKind.DEFINITION -> Icons.Rounded.Book
          }
          Surface(
            shape = MaterialTheme.shapes.small,
            color = bg,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                CalloutKind.entries.forEach { k ->
                  FilterChip(
                    selected = block.kind == k,
                    onClick = { onUpdate(block.copy(kind = k)) },
                    label = { Text(localized(k.label)) },
                  )
                }
              }
              OutlinedTextField(
                value = block.text,
                onValueChange = { onUpdate(block.copy(text = it)) },
                placeholder = { Text(localized(LocalizedText("متن کادر...", "Callout text..."))) },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
        is NoteBlock.DateStampBlock -> Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(
              text = block.label,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TextBlockEditor(
  block: NoteBlock.TextBlock,
  numberedIndex: Int?,
  onFocus: () -> Unit,
  onChange: (NoteBlock.TextBlock) -> Unit,
) {
  val fontFamily = when (block.fontChoice) {
    NoteFontChoice.SYSTEM_PERSIAN -> VazirmatnFontFamily
    NoteFontChoice.LATIN_SANS -> PlusJakartaSansFontFamily
    NoteFontChoice.MONOSPACE -> JetBrainsMonoFontFamily
  }
  val effectiveSizeSp = when (block.style) {
    NoteTextStyle.HEADING -> maxOf(block.fontSizeSp, 22)
    NoteTextStyle.SUBHEADING -> maxOf(block.fontSizeSp, 18)
    NoteTextStyle.BODY -> block.fontSizeSp
  }
  val effectiveWeight = when {
    block.bold || block.style == NoteTextStyle.HEADING -> FontWeight.Bold
    block.style == NoteTextStyle.SUBHEADING -> FontWeight.SemiBold
    else -> FontWeight.Normal
  }
  val decorations = buildList {
    if (block.underline) add(TextDecoration.Underline)
    if (block.strikethrough) add(TextDecoration.LineThrough)
  }
  val decoration = if (decorations.isEmpty()) TextDecoration.None else TextDecoration.combine(decorations)
  val textColor = if (block.textColorHex != 0L) Color(block.textColorHex) else MaterialTheme.colorScheme.onSurface
  val textAlign = when (block.alignment) {
    NoteTextAlignment.START -> TextAlign.Start
    NoteTextAlignment.CENTER -> TextAlign.Center
    NoteTextAlignment.END -> TextAlign.End
  }

  val layoutDir = when (block.direction) {
    NoteTextDirection.RTL -> LayoutDirection.Rtl
    NoteTextDirection.LTR -> LayoutDirection.Ltr
    NoteTextDirection.AUTO -> LocalLayoutDirection.current
  }

  CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = (block.indentLevel * 16).dp),
      verticalAlignment = Alignment.Top,
    ) {
      if (block.listStyle == NoteListStyle.BULLET) {
        Text(
          text = "•",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(end = 8.dp, top = 2.dp),
        )
      } else if (block.listStyle == NoteListStyle.NUMBERED && numberedIndex != null) {
        Text(
          text = "$numberedIndex.",
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(end = 8.dp, top = 2.dp),
        )
      }

      Box(modifier = Modifier.weight(1f)) {
        if (block.text.isEmpty()) {
          Text(
            text = localized(
              when (block.style) {
                NoteTextStyle.HEADING -> LocalizedText("عنوان اصلی را بنویسید...", "Write a heading...")
                NoteTextStyle.SUBHEADING -> LocalizedText("زیرعنوان را بنویسید...", "Write a subheading...")
                NoteTextStyle.BODY -> LocalizedText("متن جزوه (فارسی یا انگلیسی)...", "Write lecture notes...")
              },
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            fontSize = effectiveSizeSp.sp,
            fontFamily = fontFamily,
          )
        }
        BasicTextField(
          value = block.text,
          onValueChange = {
            onFocus()
            onChange(block.copy(text = it))
          },
          textStyle = MaterialTheme.typography.bodyLarge.copy(
            fontFamily = fontFamily,
            fontSize = effectiveSizeSp.sp,
            fontWeight = effectiveWeight,
            fontStyle = if (block.italic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = decoration,
            color = textColor,
            textAlign = textAlign,
          ),
          cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("editor_text_input_${block.id}"),
        )
      }
    }
  }
}

@Composable
private fun TableBlockEditor(
  block: NoteBlock.TableBlock,
  onChange: (NoteBlock.TableBlock) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    block.rows.forEachIndexed { rIdx, row ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        row.forEachIndexed { cIdx, cell ->
          Box(
            modifier = Modifier
              .weight(1f)
              .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
              .background(
                if (rIdx == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surface,
                RoundedCornerShape(6.dp),
              )
              .padding(6.dp),
          ) {
            BasicTextField(
              value = cell,
              onValueChange = { newVal ->
                val nextRows = block.rows.mapIndexed { ri, r ->
                  if (ri != rIdx) r else r.mapIndexed { ci, c -> if (ci == cIdx) newVal else c }
                }
                onChange(block.copy(rows = nextRows))
              },
              textStyle = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
              ),
              cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TextButton(
        onClick = {
          val cols = block.rows.firstOrNull()?.size ?: 2
          onChange(block.copy(rows = block.rows + listOf(List(cols) { "" })))
        },
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(localized(LocalizedText("ردیف", "Row")))
      }
      TextButton(
        onClick = {
          onChange(block.copy(rows = block.rows.map { it + "" }))
        },
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(localized(LocalizedText("ستون", "Col")))
      }
    }
  }
}

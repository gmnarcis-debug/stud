package red.line.studentsuite.feature.spreadsheet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DecimalFormat
import kotlin.math.abs
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.SpreadsheetCellDataType
import red.line.studentsuite.core.export.xlsx.FormulaEvaluationResult
import red.line.studentsuite.core.export.xlsx.SpreadsheetFormulaEvaluator
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetCell
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetSheet

private val CurrencyFmt = DecimalFormat("#,##0.##")

@Composable
internal fun VirtualizedSpreadsheetGrid(
  sheet: SpreadsheetSheet,
  visibleRows: List<Int>,
  selectedRow: Int,
  selectedCol: Int,
  evaluatedMap: Map<Pair<Int, Int>, FormulaEvaluationResult>,
  searchMatches: List<Pair<Int, Int>>,
  onSelectCell: (Int, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val horizScroll = rememberScrollState()
  val rowNumColW = 48.dp
  val headerBg = MaterialTheme.colorScheme.surfaceVariant
  val borderColor = MaterialTheme.colorScheme.outlineVariant
  val selectedBorder = MaterialTheme.colorScheme.primary
  val matchBg = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)

  fun colWidthDp(col: Int): Dp {
    val chars = sheet.columnWidthsChars[col] ?: 13.0
    return (chars * 8.2).dp.coerceIn(56.dp, 260.dp)
  }

  fun rowHeightDp(row: Int): Dp {
    val pt = sheet.rowHeightsPt[row] ?: 26.0
    return (pt * 1.45).dp.coerceIn(32.dp, 120.dp)
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .border(1.dp, borderColor)
      .testTag("spreadsheet_virtual_grid"),
  ) {
    // Synchronized Column Header Row (A, B, C...)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(horizScroll)
        .background(headerBg),
    ) {
      Box(
        modifier = Modifier
          .width(rowNumColW)
          .height(34.dp)
          .border(0.5.dp, borderColor),
        contentAlignment = Alignment.Center,
      ) {
        Text("#", fontSize = 11.sp, fontWeight = FontWeight.Bold)
      }
      for (c in 0 until sheet.colCount) {
        val isColSelected = c == selectedCol
        Box(
          modifier = Modifier
            .width(colWidthDp(c))
            .height(34.dp)
            .background(if (isColSelected) selectedBorder.copy(alpha = 0.14f) else headerBg)
            .border(0.5.dp, borderColor)
            .clickable { onSelectCell(selectedRow, c) },
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = SpreadsheetFormulaEvaluator.colIndexToName(c),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (isColSelected) selectedBorder else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Virtualized Rows via LazyColumn (does NOT compose off-screen rows)
    LazyColumn(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f),
    ) {
      items(visibleRows, key = { it }) { rowIdx ->
        val rHeight = rowHeightDp(rowIdx)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(horizScroll),
        ) {
          val isRowSelected = rowIdx == selectedRow
          Box(
            modifier = Modifier
              .width(rowNumColW)
              .height(rHeight)
              .background(if (isRowSelected) selectedBorder.copy(alpha = 0.14f) else headerBg)
              .border(0.5.dp, borderColor)
              .clickable { onSelectCell(rowIdx, selectedCol) },
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "${rowIdx + 1}",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = if (isRowSelected) selectedBorder else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          for (colIdx in 0 until sheet.colCount) {
            val cell = sheet.cellAt(rowIdx, colIdx)
            val eval = evaluatedMap[rowIdx to colIdx]
            val isSelected = rowIdx == selectedRow && colIdx == selectedCol
            val isMatch = (rowIdx to colIdx) in searchMatches
            val merged = sheet.mergedRanges.firstOrNull {
              rowIdx in it.startRow..it.endRow && colIdx in it.startCol..it.endCol
            }
            val displayStr = formatCellDisplay(cell, eval)
            val cellBg = when {
              cell != null && cell.backgroundColorHex != 0L -> Color(cell.backgroundColorHex)
              isMatch -> matchBg
              else -> Color.Transparent
            }
            val textAlign = when (cell?.alignment) {
              PdfTextAlignmentHint.CENTER -> TextAlign.Center
              PdfTextAlignmentHint.END -> TextAlign.End
              PdfTextAlignmentHint.START, null -> TextAlign.Start
            }
            Box(
              modifier = Modifier
                .width(colWidthDp(colIdx))
                .height(rHeight)
                .background(cellBg)
                .border(
                  width = if (isSelected) 2.dp else 0.5.dp,
                  color = if (isSelected) selectedBorder else borderColor,
                )
                .clickable { onSelectCell(rowIdx, colIdx) }
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("sheet_cell_${rowIdx}_${colIdx}"),
              contentAlignment = when (cell?.alignment) {
                PdfTextAlignmentHint.CENTER -> Alignment.Center
                PdfTextAlignmentHint.END -> Alignment.CenterEnd
                else -> Alignment.CenterStart
              },
            ) {
              Text(
                text = displayStr,
                fontSize = (cell?.fontSizePt ?: 11).sp,
                fontWeight = if (cell?.bold == true) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (cell?.italic == true) FontStyle.Italic else FontStyle.Normal,
                color = when {
                  eval?.isError == true -> MaterialTheme.colorScheme.error
                  cell != null && cell.backgroundColorHex != 0L -> Color(0xFF0F172A)
                  else -> MaterialTheme.colorScheme.onSurface
                },
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
              )
              if (cell?.locked == true && sheet.isProtected) {
                Icon(
                  imageVector = Icons.Rounded.Lock,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.outline,
                  modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(1.dp)
                    .width(10.dp)
                    .height(10.dp),
                )
              } else if (merged != null && merged.startRow == rowIdx && merged.startCol == colIdx) {
                Text(
                  text = "⊞",
                  fontSize = 8.sp,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.align(Alignment.TopEnd),
                )
              }
            }
          }
        }
      }
    }
  }
}

private fun formatCellDisplay(
  cell: SpreadsheetCell?,
  eval: FormulaEvaluationResult?,
): String {
  if (cell == null) return ""
  if (eval != null && eval.isError) return eval.errorCode ?: "#ERR"
  val raw = cell.rawInput
  return when {
    raw.trimStart().startsWith("=") || cell.dataType == SpreadsheetCellDataType.FORMULA ->
      eval?.displayText.orEmpty()
    cell.dataType == SpreadsheetCellDataType.CURRENCY -> {
      val num = eval?.numericValue
      if (num != null) CurrencyFmt.format(num) else raw
    }
    cell.dataType == SpreadsheetCellDataType.PERCENT -> {
      val num = eval?.numericValue
      if (num != null) {
        val pct = if (abs(num) <= 1.0 && !raw.trim().endsWith("%")) num * 100.0 else if (raw.trim().endsWith("%")) num * 100.0 else num
        "${FormulaEvaluationResult.formatDisplayNumber(pct)}%"
      } else {
        raw
      }
    }
    else -> eval?.displayText?.ifBlank { raw } ?: raw
  }
}

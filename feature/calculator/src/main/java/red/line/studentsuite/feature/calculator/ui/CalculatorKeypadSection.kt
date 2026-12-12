package red.line.studentsuite.feature.calculator.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.JetBrainsMonoFontFamily
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.calculator.domain.AngleUnit
import red.line.studentsuite.feature.calculator.domain.CalculationHistoryEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorKeypadSection(
  uiState: CalculatorUiState,
  onAppend: (String) -> Unit,
  onExpressionChanged: (String) -> Unit,
  onToggleSign: () -> Unit,
  onBackspace: () -> Unit,
  onClearAll: () -> Unit,
  onEvaluate: () -> Unit,
  onToggleScientific: () -> Unit,
  onToggleAngleUnit: () -> Unit,
  onToggleInverseTrig: () -> Unit,
  onShowHistory: (Boolean) -> Unit,
  onReuseHistory: (CalculationHistoryEntry) -> Unit,
  onDeleteHistoryItem: (Long) -> Unit,
  onClearHistory: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Display Card
    StudentSuiteCard(
      modifier = Modifier.fillMaxWidth(),
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = uiState.angleUnit == AngleUnit.DEG,
            onClick = onToggleAngleUnit,
            label = { Text(if (uiState.angleUnit == AngleUnit.DEG) "DEG" else "RAD") },
            modifier = Modifier.testTag("calc_angle_chip"),
          )
          FilterChip(
            selected = uiState.isScientificMode,
            onClick = onToggleScientific,
            leadingIcon = {
              Icon(imageVector = Icons.Rounded.Science, contentDescription = null)
            },
            label = {
              Text(
                localized(
                  if (uiState.isScientificMode) {
                    LocalizedText("علمی", "Scientific")
                  } else {
                    LocalizedText("معمولی", "Basic")
                  },
                ),
              )
            },
            modifier = Modifier.testTag("calc_mode_chip"),
          )
        }
        IconButton(
          onClick = { onShowHistory(true) },
          modifier = Modifier.testTag("calc_history_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = localized(LocalizedText("تاریخچه محاسبات", "Calculation history")),
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        OutlinedTextField(
          value = uiState.expression,
          onValueChange = onExpressionChanged,
          placeholder = {
            Text(
              text = "0",
              modifier = Modifier.fillMaxWidth(),
              textAlign = TextAlign.End,
            )
          },
          textStyle = MaterialTheme.typography.titleLarge.copy(
            fontFamily = JetBrainsMonoFontFamily,
            textAlign = TextAlign.End,
          ),
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("calc_expression_input"),
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (uiState.livePreview.isNotBlank()) {
          Text(
            text = "= ${uiState.livePreview}",
            style = MaterialTheme.typography.bodyLarge,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        if (uiState.errorMessage != null) {
          Text(
            text = localized(uiState.errorMessage),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("calc_error_text"),
          )
        }

        Text(
          text = uiState.resultText,
          style = MaterialTheme.typography.displaySmall,
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
          textAlign = TextAlign.End,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("calc_result_text"),
        )
      }
    }

    // Scientific Keypad Panel
    AnimatedVisibility(visible = uiState.isScientificMode) {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val trigSin = if (uiState.useInverseTrig) "asin(" else "sin("
          val trigCos = if (uiState.useInverseTrig) "acos(" else "cos("
          val trigTan = if (uiState.useInverseTrig) "atan(" else "tan("

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SciKey(
              label = if (uiState.useInverseTrig) "INV*" else "INV",
              highlighted = uiState.useInverseTrig,
              onClick = onToggleInverseTrig,
              modifier = Modifier.weight(1f),
            )
            SciKey(label = trigSin.dropLast(1), onClick = { onAppend(trigSin) }, modifier = Modifier.weight(1f))
            SciKey(label = trigCos.dropLast(1), onClick = { onAppend(trigCos) }, modifier = Modifier.weight(1f))
            SciKey(label = trigTan.dropLast(1), onClick = { onAppend(trigTan) }, modifier = Modifier.weight(1f))
            SciKey(label = "π", onClick = { onAppend("π") }, modifier = Modifier.weight(1f))
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SciKey(label = "sinh", onClick = { onAppend("sinh(") }, modifier = Modifier.weight(1f))
            SciKey(label = "cosh", onClick = { onAppend("cosh(") }, modifier = Modifier.weight(1f))
            SciKey(label = "tanh", onClick = { onAppend("tanh(") }, modifier = Modifier.weight(1f))
            SciKey(label = "ln", onClick = { onAppend("ln(") }, modifier = Modifier.weight(1f))
            SciKey(label = "log", onClick = { onAppend("log10(") }, modifier = Modifier.weight(1f))
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SciKey(label = "√", onClick = { onAppend("sqrt(") }, modifier = Modifier.weight(1f))
            SciKey(label = "∛", onClick = { onAppend("cbrt(") }, modifier = Modifier.weight(1f))
            SciKey(label = "x²", onClick = { onAppend("^2") }, modifier = Modifier.weight(1f))
            SciKey(label = "x³", onClick = { onAppend("^3") }, modifier = Modifier.weight(1f))
            SciKey(label = "xʸ", onClick = { onAppend("^") }, modifier = Modifier.weight(1f))
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SciKey(label = "1/x", onClick = { onAppend("1/(") }, modifier = Modifier.weight(1f))
            SciKey(label = "|x|", onClick = { onAppend("abs(") }, modifier = Modifier.weight(1f))
            SciKey(label = "x!", onClick = { onAppend("!") }, modifier = Modifier.weight(1f))
            SciKey(label = "e", onClick = { onAppend("e") }, modifier = Modifier.weight(1f))
            SciKey(label = "mod", onClick = { onAppend(" mod ") }, modifier = Modifier.weight(1f))
          }
        }
      }
    }

    // Standard Keypad
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ActionKey(label = "AC", onClick = onClearAll, modifier = Modifier.weight(1f).testTag("calc_btn_ac"))
          ActionKey(label = "(", onClick = { onAppend("(") }, modifier = Modifier.weight(1f))
          ActionKey(label = ")", onClick = { onAppend(")") }, modifier = Modifier.weight(1f))
          ActionKey(label = "%", onClick = { onAppend("%") }, modifier = Modifier.weight(1f))
          OperatorKey(label = "÷", onClick = { onAppend("/") }, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DigitKey(label = "7", onClick = { onAppend("7") }, modifier = Modifier.weight(1f))
          DigitKey(label = "8", onClick = { onAppend("8") }, modifier = Modifier.weight(1f))
          DigitKey(label = "9", onClick = { onAppend("9") }, modifier = Modifier.weight(1f))
          OperatorKey(label = "×", onClick = { onAppend("*") }, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DigitKey(label = "4", onClick = { onAppend("4") }, modifier = Modifier.weight(1f))
          DigitKey(label = "5", onClick = { onAppend("5") }, modifier = Modifier.weight(1f))
          DigitKey(label = "6", onClick = { onAppend("6") }, modifier = Modifier.weight(1f))
          OperatorKey(label = "−", onClick = { onAppend("-") }, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DigitKey(label = "1", onClick = { onAppend("1") }, modifier = Modifier.weight(1f))
          DigitKey(label = "2", onClick = { onAppend("2") }, modifier = Modifier.weight(1f))
          DigitKey(label = "3", onClick = { onAppend("3") }, modifier = Modifier.weight(1f))
          OperatorKey(label = "+", onClick = { onAppend("+") }, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DigitKey(label = "±", onClick = onToggleSign, modifier = Modifier.weight(1f))
          DigitKey(label = "0", onClick = { onAppend("0") }, modifier = Modifier.weight(1f))
          DigitKey(label = ".", onClick = { onAppend(".") }, modifier = Modifier.weight(1f))
          FilledTonalButton(
            onClick = onBackspace,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            modifier = Modifier.weight(1f).testTag("calc_btn_backspace"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Backspace,
              contentDescription = localized(LocalizedText("حذف", "Backspace")),
            )
          }
          Button(
            onClick = onEvaluate,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            modifier = Modifier.weight(1.2f).testTag("calc_btn_equals"),
          ) {
            Text("=", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }

  if (uiState.isHistoryVisible) {
    ModalBottomSheet(onDismissRequest = { onShowHistory(false) }) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = localized(LocalizedText("تاریخچه محاسبات", "Calculation History")),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          if (uiState.history.isNotEmpty()) {
            TextButton(
              onClick = onClearHistory,
              modifier = Modifier.testTag("calc_clear_history_btn"),
            ) {
              Icon(imageVector = Icons.Rounded.DeleteSweep, contentDescription = null)
              Spacer(modifier = Modifier.width(4.dp))
              Text(localized(LocalizedText("پاک‌کردن همه", "Clear All")))
            }
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (uiState.history.isEmpty()) {
          Text(
            text = localized(LocalizedText("هنوز محاسبه‌ای در تاریخچه ذخیره نشده است.", "No saved calculations yet.")),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 24.dp),
          )
        } else {
          val formatter = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
          LazyColumn(
            modifier = Modifier.fillMaxWidth().height(340.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(uiState.history, key = { it.id }) { item ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onReuseHistory(item) },
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${item.expression} (${item.angleUnit.name})",
                      style = MaterialTheme.typography.bodyMedium,
                      fontFamily = JetBrainsMonoFontFamily,
                    )
                    Text(
                      text = "= ${item.result}",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      fontFamily = JetBrainsMonoFontFamily,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = formatter.format(Date(item.createdAtMillis)),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(onClick = { onDeleteHistoryItem(item.id) }) {
                    Icon(
                      imageVector = Icons.Rounded.Delete,
                      contentDescription = localized(LocalizedText("حذف مورد", "Delete item")),
                    )
                  }
                }
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }
}

@Composable
private fun SciKey(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
) {
  FilledTonalButton(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
    colors = if (highlighted) {
      ButtonDefaults.filledTonalButtonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      )
    } else {
      ButtonDefaults.filledTonalButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    modifier = modifier,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      maxLines = 1,
      overflow = TextOverflow.Clip,
    )
  }
}

@Composable
private fun DigitKey(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  FilledTonalButton(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    contentPadding = PaddingValues(vertical = 14.dp),
    colors = ButtonDefaults.filledTonalButtonColors(
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
    ),
    modifier = modifier.testTag("calc_btn_$label"),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun OperatorKey(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  FilledTonalButton(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    contentPadding = PaddingValues(vertical = 14.dp),
    colors = ButtonDefaults.filledTonalButtonColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer,
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
    modifier = modifier.testTag("calc_btn_$label"),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
private fun ActionKey(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  FilledTonalButton(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    contentPadding = PaddingValues(vertical = 14.dp),
    colors = ButtonDefaults.filledTonalButtonColors(
      containerColor = MaterialTheme.colorScheme.secondaryContainer,
      contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ),
    modifier = modifier,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
    )
  }
}

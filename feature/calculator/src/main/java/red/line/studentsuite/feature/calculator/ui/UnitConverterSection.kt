package red.line.studentsuite.feature.calculator.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.JetBrainsMonoFontFamily
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.calculator.domain.DataStandardBase
import red.line.studentsuite.feature.calculator.domain.UnitCategory

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnitConverterSection(
  uiState: CalculatorUiState,
  onSelectCategory: (UnitCategory) -> Unit,
  onSelectDataBase: (DataStandardBase) -> Unit,
  onSelectFromUnit: (String) -> Unit,
  onSelectToUnit: (String) -> Unit,
  onSwapUnits: () -> Unit,
  onInputValueChanged: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      UnitCategory.entries.forEach { category ->
        FilterChip(
          selected = uiState.unitCategory == category,
          onClick = { onSelectCategory(category) },
          label = { Text(localized(category.title)) },
          modifier = Modifier.testTag("unit_cat_${category.name}"),
        )
      }
    }

    val baseNote = uiState.unitCategory.baseNote
    if (uiState.unitCategory == UnitCategory.DIGITAL_DATA && baseNote != null) {
      StudentSuiteCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
      ) {
        Text(
          text = localized(baseNote),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DataStandardBase.entries.forEach { base ->
            FilterChip(
              selected = uiState.dataBase == base,
              onClick = { onSelectDataBase(base) },
              label = { Text(localized(base.label)) },
              modifier = Modifier.testTag("data_base_${base.name}"),
            )
          }
        }
      }
    }

    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      OutlinedTextField(
        value = uiState.unitInputValue,
        onValueChange = onInputValueChanged,
        label = { Text(localized(LocalizedText("مقدار ورودی", "Input Value"))) },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("unit_input_field"),
      )

      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = localized(LocalizedText("از واحد:", "From Unit:")),
        style = MaterialTheme.typography.labelLarge,
      )
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        uiState.availableUnits.forEach { unit ->
          FilterChip(
            selected = uiState.fromUnitId == unit.id,
            onClick = { onSelectFromUnit(unit.id) },
            label = { Text("${localized(unit.label)} (${unit.symbol})") },
          )
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
      ) {
        IconButton(
          onClick = onSwapUnits,
          modifier = Modifier.testTag("unit_swap_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.SwapHoriz,
            contentDescription = localized(LocalizedText("جابجایی واحدها", "Swap units")),
          )
        }
      }

      Text(
        text = localized(LocalizedText("به واحد:", "To Unit:")),
        style = MaterialTheme.typography.labelLarge,
      )
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        uiState.availableUnits.forEach { unit ->
          FilterChip(
            selected = uiState.toUnitId == unit.id,
            onClick = { onSelectToUnit(unit.id) },
            label = { Text("${localized(unit.label)} (${unit.symbol})") },
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))
      val toSymbol = uiState.availableUnits.firstOrNull { it.id == uiState.toUnitId }?.symbol.orEmpty()
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = localized(LocalizedText("نتیجه تبدیل", "Converted Result")),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = if (uiState.unitOutputValue.isBlank()) "—" else "${uiState.unitOutputValue} $toSymbol",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("unit_output_text"),
          )
        }
      }
    }
  }
}

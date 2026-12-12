package red.line.studentsuite.feature.calculator.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.designsystem.theme.localized

@Composable
fun CalculatorScreen(
  uiState: CalculatorUiState,
  onSelectTab: (CalculatorTab) -> Unit,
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
  onReuseHistory: (red.line.studentsuite.feature.calculator.domain.CalculationHistoryEntry) -> Unit,
  onDeleteHistoryItem: (Long) -> Unit,
  onClearHistory: () -> Unit,
  onStatsInputChanged: (String) -> Unit,
  onAnalyzeStats: () -> Unit,
  onLoadSampleStats: () -> Unit,
  onSelectUnitCategory: (red.line.studentsuite.feature.calculator.domain.UnitCategory) -> Unit,
  onSelectDataBase: (red.line.studentsuite.feature.calculator.domain.DataStandardBase) -> Unit,
  onSelectFromUnit: (String) -> Unit,
  onSelectToUnit: (String) -> Unit,
  onSwapUnits: () -> Unit,
  onUnitInputChanged: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("calculator_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 860.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        SingleChoiceSegmentedButtonRow(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        ) {
          CalculatorTab.entries.forEachIndexed { index, tab ->
            SegmentedButton(
              selected = uiState.activeTab == tab,
              onClick = { onSelectTab(tab) },
              shape = SegmentedButtonDefaults.itemShape(
                index = index,
                count = CalculatorTab.entries.size,
              ),
              modifier = Modifier.testTag("calc_tab_${tab.name}"),
            ) {
              Text(localized(tab.label))
            }
          }
        }
      }

      item {
        when (uiState.activeTab) {
          CalculatorTab.CALCULATOR -> CalculatorKeypadSection(
            uiState = uiState,
            onAppend = onAppend,
            onExpressionChanged = onExpressionChanged,
            onToggleSign = onToggleSign,
            onBackspace = onBackspace,
            onClearAll = onClearAll,
            onEvaluate = onEvaluate,
            onToggleScientific = onToggleScientific,
            onToggleAngleUnit = onToggleAngleUnit,
            onToggleInverseTrig = onToggleInverseTrig,
            onShowHistory = onShowHistory,
            onReuseHistory = onReuseHistory,
            onDeleteHistoryItem = onDeleteHistoryItem,
            onClearHistory = onClearHistory,
          )
          CalculatorTab.STATISTICS -> StatisticsSection(
            uiState = uiState,
            onInputChanged = onStatsInputChanged,
            onAnalyze = onAnalyzeStats,
            onLoadSample = onLoadSampleStats,
          )
          CalculatorTab.CONVERTER -> UnitConverterSection(
            uiState = uiState,
            onSelectCategory = onSelectUnitCategory,
            onSelectDataBase = onSelectDataBase,
            onSelectFromUnit = onSelectFromUnit,
            onSelectToUnit = onSelectToUnit,
            onSwapUnits = onSwapUnits,
            onInputValueChanged = onUnitInputChanged,
          )
        }
      }
    }
  }
}

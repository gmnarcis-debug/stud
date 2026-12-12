package red.line.studentsuite.feature.calculator.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.feature.calculator.domain.AngleUnit
import red.line.studentsuite.feature.calculator.domain.CalculationHistoryEntry
import red.line.studentsuite.feature.calculator.domain.CalculatorRepository
import red.line.studentsuite.feature.calculator.domain.DataStandardBase
import red.line.studentsuite.feature.calculator.domain.EvaluationResult
import red.line.studentsuite.feature.calculator.domain.MeasurementUnit
import red.line.studentsuite.feature.calculator.domain.ScientificExpressionEvaluator
import red.line.studentsuite.feature.calculator.domain.StatisticsEngine
import red.line.studentsuite.feature.calculator.domain.StatisticsResult
import red.line.studentsuite.feature.calculator.domain.StatisticsSummary
import red.line.studentsuite.feature.calculator.domain.UnitCategory
import red.line.studentsuite.feature.calculator.domain.UnitConverterEngine

enum class CalculatorTab(val label: LocalizedText) {
  CALCULATOR(LocalizedText("ماشین‌حساب", "Calculator")),
  STATISTICS(LocalizedText("آمار", "Statistics")),
  CONVERTER(LocalizedText("تبدیل واحد", "Units")),
}

data class CalculatorUiState(
  val activeTab: CalculatorTab = CalculatorTab.CALCULATOR,
  val expression: String = "",
  val livePreview: String = "",
  val resultText: String = "0",
  val errorMessage: LocalizedText? = null,
  val isScientificMode: Boolean = true,
  val angleUnit: AngleUnit = AngleUnit.DEG,
  val useInverseTrig: Boolean = false,
  val history: List<CalculationHistoryEntry> = emptyList(),
  val isHistoryVisible: Boolean = false,
  // Statistics state
  val statsInput: String = "",
  val statsSummary: StatisticsSummary? = null,
  val statsError: LocalizedText? = null,
  // Unit converter state
  val unitCategory: UnitCategory = UnitCategory.LENGTH,
  val dataBase: DataStandardBase = DataStandardBase.DECIMAL_1000,
  val availableUnits: List<MeasurementUnit> = UnitConverterEngine().getUnits(UnitCategory.LENGTH),
  val fromUnitId: String = "m",
  val toUnitId: String = "km",
  val unitInputValue: String = "1000",
  val unitOutputValue: String = "1",
)

class CalculatorViewModel(
  private val repository: CalculatorRepository,
  private val evaluator: ScientificExpressionEvaluator = ScientificExpressionEvaluator(),
  private val statisticsEngine: StatisticsEngine = StatisticsEngine(),
  private val unitConverter: UnitConverterEngine = UnitConverterEngine(),
) : ViewModel() {

  private val internalState = MutableStateFlow(CalculatorUiState())

  val uiState: StateFlow<CalculatorUiState> =
    combine(internalState, repository.observeHistory()) { state, history ->
      state.copy(history = history)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = CalculatorUiState(),
    )

  fun selectTab(tab: CalculatorTab) {
    internalState.update { it.copy(activeTab = tab) }
  }

  fun toggleScientificMode() {
    internalState.update { it.copy(isScientificMode = !it.isScientificMode) }
  }

  fun toggleAngleUnit() {
    internalState.update { state ->
      val next = if (state.angleUnit == AngleUnit.DEG) AngleUnit.RAD else AngleUnit.DEG
      val preview = computePreview(state.expression, next)
      state.copy(angleUnit = next, livePreview = preview)
    }
  }

  fun toggleInverseTrig() {
    internalState.update { it.copy(useInverseTrig = !it.useInverseTrig) }
  }

  fun setHistoryVisible(visible: Boolean) {
    internalState.update { it.copy(isHistoryVisible = visible) }
  }

  fun onExpressionChanged(newExpression: String) {
    internalState.update { state ->
      state.copy(
        expression = newExpression,
        errorMessage = null,
        livePreview = computePreview(newExpression, state.angleUnit),
      )
    }
  }

  fun appendToken(token: String) {
    internalState.update { state ->
      val updated = state.expression + token
      state.copy(
        expression = updated,
        errorMessage = null,
        livePreview = computePreview(updated, state.angleUnit),
      )
    }
  }

  fun applyUnaryWrapper(prefix: String, suffix: String = ")") {
    internalState.update { state ->
      val current = state.expression
      val updated = if (current.isBlank()) {
        prefix
      } else if (prefix.startsWith("1/(") || prefix.endsWith("^2") || prefix.endsWith("^3")) {
        if (prefix.endsWith("^2") || prefix.endsWith("^3")) {
          "($current)$prefix"
        } else {
          "$prefix$current$suffix"
        }
      } else {
        current + prefix
      }
      state.copy(
        expression = updated,
        errorMessage = null,
        livePreview = computePreview(updated, state.angleUnit),
      )
    }
  }

  fun toggleSign() {
    internalState.update { state ->
      val expr = state.expression.trim()
      val updated = when {
        expr.isEmpty() -> "-"
        expr.startsWith("-(") && expr.endsWith(")") && isWrappedByFirstParen(expr, 1) ->
          expr.drop(2).dropLast(1)
        expr.startsWith("-") && expr.drop(1).none { it in "+-*/^%!()×÷−–" } &&
          !expr.contains(" mod ") -> expr.drop(1)
        else -> "-($expr)"
      }
      state.copy(
        expression = updated,
        errorMessage = null,
        livePreview = computePreview(updated, state.angleUnit),
      )
    }
  }

  fun backspace() {
    internalState.update { state ->
      if (state.expression.isEmpty()) return@update state
      val updated = state.expression.dropLast(1)
      state.copy(
        expression = updated,
        errorMessage = null,
        livePreview = computePreview(updated, state.angleUnit),
      )
    }
  }

  fun clearAll() {
    internalState.update {
      it.copy(
        expression = "",
        livePreview = "",
        resultText = "0",
        errorMessage = null,
      )
    }
  }

  fun evaluate() {
    val state = internalState.value
    val expr = state.expression.ifBlank { state.resultText }
    when (val res = evaluator.evaluate(expr, state.angleUnit)) {
      is EvaluationResult.Success -> {
        internalState.update {
          it.copy(
            resultText = res.formatted,
            livePreview = "",
            errorMessage = null,
          )
        }
        if (state.expression.isNotBlank()) {
          viewModelScope.launch {
            repository.saveHistory(
              expression = state.expression,
              result = res.formatted,
              angleUnit = state.angleUnit,
            )
          }
        }
      }
      is EvaluationResult.Error -> {
        internalState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun reuseHistoryEntry(entry: CalculationHistoryEntry) {
    internalState.update {
      it.copy(
        expression = entry.expression,
        resultText = entry.result,
        angleUnit = entry.angleUnit,
        livePreview = "",
        errorMessage = null,
        isHistoryVisible = false,
      )
    }
  }

  fun deleteHistoryEntry(id: Long) {
    viewModelScope.launch { repository.deleteHistoryItem(id) }
  }

  fun clearHistory() {
    viewModelScope.launch { repository.clearHistory() }
  }

  // Statistics
  fun onStatsInputChanged(input: String) {
    internalState.update { it.copy(statsInput = input, statsError = null) }
  }

  fun analyzeStatistics() {
    val input = internalState.value.statsInput
    when (val res = statisticsEngine.analyze(input)) {
      is StatisticsResult.Success -> {
        internalState.update { it.copy(statsSummary = res.summary, statsError = null) }
      }
      is StatisticsResult.Error -> {
        internalState.update { it.copy(statsSummary = null, statsError = res.message) }
      }
    }
  }

  fun loadSampleStatistics() {
    val sample = "14, 16.5, 18, 18, 19.25, 15, 17, 18.5, 20"
    internalState.update { it.copy(statsInput = sample) }
    analyzeStatistics()
  }

  // Unit Converter
  fun selectUnitCategory(category: UnitCategory) {
    val units = unitConverter.getUnits(category, internalState.value.dataBase)
    val from = units.first().id
    val to = units.getOrNull(1)?.id ?: from
    val output = unitConverter.convert(
      rawValue = internalState.value.unitInputValue,
      category = category,
      fromUnitId = from,
      toUnitId = to,
      dataBase = internalState.value.dataBase,
    ) ?: ""
    internalState.update {
      it.copy(
        unitCategory = category,
        availableUnits = units,
        fromUnitId = from,
        toUnitId = to,
        unitOutputValue = output,
      )
    }
  }

  fun selectDataBase(base: DataStandardBase) {
    val units = unitConverter.getUnits(internalState.value.unitCategory, base)
    val output = unitConverter.convert(
      rawValue = internalState.value.unitInputValue,
      category = internalState.value.unitCategory,
      fromUnitId = internalState.value.fromUnitId,
      toUnitId = internalState.value.toUnitId,
      dataBase = base,
    ) ?: ""
    internalState.update {
      it.copy(
        dataBase = base,
        availableUnits = units,
        unitOutputValue = output,
      )
    }
  }

  fun selectFromUnit(unitId: String) {
    val state = internalState.value
    val output = unitConverter.convert(
      rawValue = state.unitInputValue,
      category = state.unitCategory,
      fromUnitId = unitId,
      toUnitId = state.toUnitId,
      dataBase = state.dataBase,
    ) ?: ""
    internalState.update { it.copy(fromUnitId = unitId, unitOutputValue = output) }
  }

  fun selectToUnit(unitId: String) {
    val state = internalState.value
    val output = unitConverter.convert(
      rawValue = state.unitInputValue,
      category = state.unitCategory,
      fromUnitId = state.fromUnitId,
      toUnitId = unitId,
      dataBase = state.dataBase,
    ) ?: ""
    internalState.update { it.copy(toUnitId = unitId, unitOutputValue = output) }
  }

  fun swapUnits() {
    val state = internalState.value
    val newFrom = state.toUnitId
    val newTo = state.fromUnitId
    val output = unitConverter.convert(
      rawValue = state.unitInputValue,
      category = state.unitCategory,
      fromUnitId = newFrom,
      toUnitId = newTo,
      dataBase = state.dataBase,
    ) ?: ""
    internalState.update {
      it.copy(
        fromUnitId = newFrom,
        toUnitId = newTo,
        unitOutputValue = output,
      )
    }
  }

  fun onUnitInputChanged(input: String) {
    val state = internalState.value
    val output = unitConverter.convert(
      rawValue = input,
      category = state.unitCategory,
      fromUnitId = state.fromUnitId,
      toUnitId = state.toUnitId,
      dataBase = state.dataBase,
    ) ?: ""
    internalState.update { it.copy(unitInputValue = input, unitOutputValue = output) }
  }

  /** True when the '(' at [openIndex] is closed by the very last character of [expr]. */
  private fun isWrappedByFirstParen(expr: String, openIndex: Int): Boolean {
    var depth = 0
    for (idx in openIndex until expr.length) {
      when (expr[idx]) {
        '(' -> depth++
        ')' -> {
          depth--
          if (depth == 0) return idx == expr.length - 1
        }
      }
    }
    return false
  }

  private fun computePreview(expression: String, angleUnit: AngleUnit): String {
    if (expression.isBlank()) return ""
    return when (val res = evaluator.evaluate(expression, angleUnit)) {
      is EvaluationResult.Success -> if (res.formatted == expression) "" else res.formatted
      is EvaluationResult.Error -> ""
    }
  }

  class Factory(
    private val repository: CalculatorRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      CalculatorViewModel(repository) as T
  }
}

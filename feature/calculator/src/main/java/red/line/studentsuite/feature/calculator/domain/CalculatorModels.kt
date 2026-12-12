package red.line.studentsuite.feature.calculator.domain

import kotlinx.coroutines.flow.Flow
import red.line.studentsuite.core.common.result.AppResult

data class CalculationHistoryEntry(
  val id: Long,
  val expression: String,
  val result: String,
  val angleUnit: AngleUnit,
  val createdAtMillis: Long,
)

interface CalculatorRepository {
  fun observeHistory(): Flow<List<CalculationHistoryEntry>>

  suspend fun saveHistory(
    expression: String,
    result: String,
    angleUnit: AngleUnit,
  ): AppResult<Unit>

  suspend fun deleteHistoryItem(id: Long): AppResult<Unit>

  suspend fun clearHistory(): AppResult<Unit>
}

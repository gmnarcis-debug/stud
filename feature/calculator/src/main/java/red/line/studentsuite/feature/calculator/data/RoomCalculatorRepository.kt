package red.line.studentsuite.feature.calculator.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.dao.CalculatorHistoryDao
import red.line.studentsuite.core.database.entity.CalculationHistoryEntity
import red.line.studentsuite.feature.calculator.domain.AngleUnit
import red.line.studentsuite.feature.calculator.domain.CalculationHistoryEntry
import red.line.studentsuite.feature.calculator.domain.CalculatorRepository

class RoomCalculatorRepository(
  private val historyDao: CalculatorHistoryDao,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : CalculatorRepository {

  override fun observeHistory(): Flow<List<CalculationHistoryEntry>> =
    historyDao.observeHistory().map { list ->
      list.map { entity ->
        CalculationHistoryEntry(
          id = entity.id,
          expression = entity.expression,
          result = entity.result,
          angleUnit = if (entity.angleUnit == AngleUnit.RAD.name) AngleUnit.RAD else AngleUnit.DEG,
          createdAtMillis = entity.createdAtMillis,
        )
      }
    }

  override suspend fun saveHistory(
    expression: String,
    result: String,
    angleUnit: AngleUnit,
  ): AppResult<Unit> =
    withContext(dispatchers.io) {
      runCatching {
        historyDao.insertHistory(
          CalculationHistoryEntity(
            expression = expression,
            result = result,
            angleUnit = angleUnit.name,
          ),
        )
      }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(AppError.Database(cause = it)) },
      )
    }

  override suspend fun deleteHistoryItem(id: Long): AppResult<Unit> =
    withContext(dispatchers.io) {
      runCatching { historyDao.deleteById(id) }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(AppError.Database(cause = it)) },
      )
    }

  override suspend fun clearHistory(): AppResult<Unit> =
    withContext(dispatchers.io) {
      runCatching { historyDao.clearAll() }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(AppError.Database(cause = it)) },
      )
    }
}

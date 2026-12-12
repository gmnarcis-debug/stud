package red.line.studentsuite.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.StudentTool
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.dao.RecentActivityDao
import red.line.studentsuite.core.database.dao.WorkspaceContentDao
import red.line.studentsuite.core.database.entity.RecentActivityEntity

data class WorkspaceStats(
  val noteCount: Int = 0,
  val courseCount: Int = 0,
  val pendingTaskCount: Int = 0,
  val fileCount: Int = 0,
)

interface LocalActivityRepository {
  fun observeRecentActivities(limit: Int = 8): Flow<List<RecentActivityEntity>>

  fun observeWorkspaceStats(): Flow<WorkspaceStats>

  suspend fun recordToolOpened(tool: StudentTool): AppResult<Unit>

  suspend fun clearRecentActivities(): AppResult<Unit>
}

class RoomLocalActivityRepository(
  private val recentActivityDao: RecentActivityDao,
  private val workspaceContentDao: WorkspaceContentDao,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : LocalActivityRepository {

  override fun observeRecentActivities(limit: Int): Flow<List<RecentActivityEntity>> =
    recentActivityDao.observeRecentActivities(limit)

  override fun observeWorkspaceStats(): Flow<WorkspaceStats> =
    combine(
      workspaceContentDao.observeNoteCount(),
      workspaceContentDao.observeCourseCount(),
      workspaceContentDao.observePendingTaskCount(),
      workspaceContentDao.observeFileCount(),
    ) { notes, courses, tasks, files ->
      WorkspaceStats(
        noteCount = notes,
        courseCount = courses,
        pendingTaskCount = tasks,
        fileCount = files,
      )
    }

  override suspend fun recordToolOpened(tool: StudentTool): AppResult<Unit> =
    withContext(dispatchers.io) {
      runCatching {
        recentActivityDao.insertActivity(
          RecentActivityEntity(
            toolId = tool.id,
            titleFa = tool.title.fa,
            titleEn = tool.title.en,
            subtitleFa = "باز شده در فضای کاری محلی",
            subtitleEn = "Opened in local workspace",
          ),
        )
      }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = {
          AppResult.Error(
            AppError.Database(
              message = LocalizedText(
                fa = "ثبت فعالیت در پایگاه‌داده انجام نشد",
                en = "Could not record activity in local database",
              ),
              cause = it,
            ),
          )
        },
      )
    }

  override suspend fun clearRecentActivities(): AppResult<Unit> =
    withContext(dispatchers.io) {
      runCatching { recentActivityDao.clearAll() }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(AppError.Database(cause = it)) },
      )
    }
}

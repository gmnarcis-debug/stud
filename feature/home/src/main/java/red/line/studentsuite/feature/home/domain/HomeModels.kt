package red.line.studentsuite.feature.home.domain

import kotlinx.coroutines.flow.Flow
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.StudentTool
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.entity.RecentActivityEntity
import red.line.studentsuite.core.database.repository.WorkspaceStats
import red.line.studentsuite.core.security.domain.VipEntitlementState

data class HomeDashboardSnapshot(
  val stats: WorkspaceStats = WorkspaceStats(),
  val recentActivities: List<RecentActivityEntity> = emptyList(),
  val vipState: VipEntitlementState = VipEntitlementState(),
  val quickAccessTools: List<StudentTool> = StudentTool.entries.filter { it.isQuickAccess },
  val popularTools: List<StudentTool> = listOf(
    StudentTool.PDF,
    StudentTool.PLANNER,
    StudentTool.STUDY,
    StudentTool.CALCULATOR,
    StudentTool.FILES,
  ),
)

interface HomeRepository {
  fun observeDashboard(): Flow<HomeDashboardSnapshot>

  suspend fun recordToolLaunch(tool: StudentTool): AppResult<Unit>

  suspend fun clearRecentActivities(): AppResult<Unit>

  fun greetingForHour(hourOfDay: Int): LocalizedText
}

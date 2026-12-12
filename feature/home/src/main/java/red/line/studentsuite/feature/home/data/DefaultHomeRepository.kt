package red.line.studentsuite.feature.home.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.StudentTool
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.repository.LocalActivityRepository
import red.line.studentsuite.core.security.domain.BillingGateway
import red.line.studentsuite.feature.home.domain.HomeDashboardSnapshot
import red.line.studentsuite.feature.home.domain.HomeRepository

class DefaultHomeRepository(
  private val activityRepository: LocalActivityRepository,
  private val billingGateway: BillingGateway,
) : HomeRepository {

  override fun observeDashboard(): Flow<HomeDashboardSnapshot> =
    combine(
      activityRepository.observeWorkspaceStats(),
      activityRepository.observeRecentActivities(limit = 6),
      billingGateway.entitlementState,
    ) { stats, activities, vipState ->
      HomeDashboardSnapshot(
        stats = stats,
        recentActivities = activities,
        vipState = vipState,
      )
    }

  override suspend fun recordToolLaunch(tool: StudentTool): AppResult<Unit> =
    activityRepository.recordToolOpened(tool)

  override suspend fun clearRecentActivities(): AppResult<Unit> =
    activityRepository.clearRecentActivities()

  override fun greetingForHour(hourOfDay: Int): LocalizedText =
    when (hourOfDay) {
      in 5..11 -> LocalizedText("صبح بخیر، دانشجوی پرتلاش", "Good morning, Scholar")
      in 12..16 -> LocalizedText("ظهر بخیر، وقت یادگیری و تمرکز", "Good afternoon, Ready to study")
      in 17..20 -> LocalizedText("عصر بخیر، مرور و جمع‌بندی دروس", "Good evening, Time to review")
      else -> LocalizedText("شب بخیر، فضای مطالعه آرام و آفلاین", "Good night, Quiet offline workspace")
    }
}

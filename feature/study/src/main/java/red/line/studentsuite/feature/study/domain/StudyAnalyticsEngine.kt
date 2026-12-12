package red.line.studentsuite.feature.study.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import red.line.studentsuite.core.common.model.LocalizedText

object StudyAnalyticsEngine {
  fun buildSummary(
    snapshot: StudySnapshot,
    dailyGoalMinutes: Int,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): StudyAnalyticsSummary {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val safeGoal = dailyGoalMinutes.coerceIn(15, 720)

    val completedSessions = snapshot.studySessions.filter { it.isCompleted || it.actualMinutes > 0 }
    val minutesByDate = mutableMapOf<LocalDate, Int>()
    completedSessions.forEach { session ->
      val stamp = session.completedAtMillis ?: session.startedAtMillis
      val date = Instant.ofEpochMilli(stamp).atZone(zoneId).toLocalDate()
      minutesByDate[date] = (minutesByDate[date] ?: 0) + session.actualMinutes.coerceAtLeast(0)
    }

    val todayMinutes = minutesByDate[today] ?: 0
    val weeklySeries = (6 downTo 0).map { offset ->
      val date = today.minusDays(offset.toLong())
      DailyStudyPoint(
        dayOffsetFromToday = offset,
        dayLabel = shortDayLabel(date.dayOfWeek),
        minutes = minutesByDate[date] ?: 0,
      )
    }
    val weeklyTotal = weeklySeries.sumOf { it.minutes }

    val totalLoggedMinutes = completedSessions.sumOf { it.actualMinutes.coerceAtLeast(0) }
    val courseMap = snapshot.courses.associateBy { it.id }
    val byCourse = completedSessions.groupBy { it.courseId }
    val breakdown = byCourse.entries
      .map { (courseId, sessions) ->
        val mins = sessions.sumOf { it.actualMinutes.coerceAtLeast(0) }
        val course = courseId?.let { courseMap[it] }
        CourseStudySummary(
          courseId = courseId,
          courseName = if (course != null) {
            LocalizedText(course.name, course.name)
          } else {
            LocalizedText("مطالعه آزاد", "General Study")
          },
          colorHex = course?.colorHex ?: 0xFF7C3AEDL,
          totalMinutes = mins,
          completedSessions = sessions.size,
          shareFraction = if (totalLoggedMinutes > 0) mins.toFloat() / totalLoggedMinutes else 0f,
        )
      }
      .sortedByDescending { it.totalMinutes }

    val dueCardsCount = snapshot.flashcards.count { it.isDue(nowMillis) }
    val quizAvg = if (snapshot.quizAttempts.isNotEmpty()) {
      snapshot.quizAttempts.sumOf { it.scorePercentage } / snapshot.quizAttempts.size
    } else {
      0.0
    }

    return StudyAnalyticsSummary(
      todayMinutes = todayMinutes,
      weeklyTotalMinutes = weeklyTotal,
      dailyGoalMinutes = safeGoal,
      dailyGoalProgress = (todayMinutes.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f),
      completedSessionsCount = completedSessions.size,
      dueCardsCount = dueCardsCount,
      quizAveragePercentage = quizAvg,
      weeklySeries = weeklySeries,
      courseBreakdown = breakdown,
    )
  }

  private fun shortDayLabel(dayOfWeek: DayOfWeek): LocalizedText = when (dayOfWeek) {
    DayOfWeek.SATURDAY -> LocalizedText("ش", "Sat")
    DayOfWeek.SUNDAY -> LocalizedText("ی", "Sun")
    DayOfWeek.MONDAY -> LocalizedText("د", "Mon")
    DayOfWeek.TUESDAY -> LocalizedText("س", "Tue")
    DayOfWeek.WEDNESDAY -> LocalizedText("چ", "Wed")
    DayOfWeek.THURSDAY -> LocalizedText("پ", "Thu")
    DayOfWeek.FRIDAY -> LocalizedText("ج", "Fri")
  }
}

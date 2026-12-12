package red.line.studentsuite.feature.planner.domain

data class ScheduleConflict(
  val existingSchedule: ClassScheduleItem,
  val overlapStartMinutes: Int,
  val overlapEndMinutes: Int,
)

class ScheduleConflictDetector {

  fun findConflicts(
    candidate: ClassScheduleItem,
    existingSchedules: List<ClassScheduleItem>,
  ): List<ScheduleConflict> {
    if (candidate.endMinutes <= candidate.startMinutes) return emptyList()

    return existingSchedules.mapNotNull { existing ->
      if (candidate.id != 0L && existing.id == candidate.id) return@mapNotNull null
      if (existing.dayOfWeek != candidate.dayOfWeek) return@mapNotNull null
      if (existing.endMinutes <= existing.startMinutes) return@mapNotNull null

      val overlapStart = maxOf(candidate.startMinutes, existing.startMinutes)
      val overlapEnd = minOf(candidate.endMinutes, existing.endMinutes)
      if (overlapStart < overlapEnd) {
        ScheduleConflict(
          existingSchedule = existing,
          overlapStartMinutes = overlapStart,
          overlapEndMinutes = overlapEnd,
        )
      } else {
        null
      }
    }
  }

  fun findAllConflicts(schedules: List<ClassScheduleItem>): Map<Long, List<ScheduleConflict>> {
    val result = mutableMapOf<Long, MutableList<ScheduleConflict>>()
    for (i in schedules.indices) {
      val a = schedules[i]
      for (j in i + 1 until schedules.size) {
        val b = schedules[j]
        if (a.dayOfWeek != b.dayOfWeek) continue
        val overlapStart = maxOf(a.startMinutes, b.startMinutes)
        val overlapEnd = minOf(a.endMinutes, b.endMinutes)
        if (overlapStart < overlapEnd) {
          result.getOrPut(a.id) { mutableListOf() }
            .add(ScheduleConflict(b, overlapStart, overlapEnd))
          result.getOrPut(b.id) { mutableListOf() }
            .add(ScheduleConflict(a, overlapStart, overlapEnd))
        }
      }
    }
    return result
  }
}

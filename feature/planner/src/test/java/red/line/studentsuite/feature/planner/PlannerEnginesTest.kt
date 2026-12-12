package red.line.studentsuite.feature.planner

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import red.line.studentsuite.feature.planner.domain.ClassScheduleItem
import red.line.studentsuite.feature.planner.domain.CourseItem
import red.line.studentsuite.feature.planner.domain.CourseStatus
import red.line.studentsuite.feature.planner.domain.FailedCoursePolicy
import red.line.studentsuite.feature.planner.domain.GpaCalculatorEngine
import red.line.studentsuite.feature.planner.domain.GpaConfig
import red.line.studentsuite.feature.planner.domain.GradeScale
import red.line.studentsuite.feature.planner.domain.JalaliDate
import red.line.studentsuite.feature.planner.domain.JalaliDateConverter
import red.line.studentsuite.feature.planner.domain.ScheduleConflictDetector
import red.line.studentsuite.feature.planner.domain.TargetGpaReason

class PlannerEnginesTest {

  private val gpaEngine = GpaCalculatorEngine()
  private val conflictDetector = ScheduleConflictDetector()

  @Test
  fun `gpa engine computes weighted term cumulative 20 and 100 scales and excludes dropped courses`() {
    val courses = listOf(
      CourseItem(id = 1, semesterId = 1, code = "CS1", name = "Data Structures", credits = 3, finalGrade = 18.0, status = CourseStatus.PASSED),
      CourseItem(id = 2, semesterId = 1, code = "CS2", name = "Discrete Math", credits = 4, finalGrade = 16.0, status = CourseStatus.PASSED),
      CourseItem(id = 3, semesterId = 2, code = "CS3", name = "OS", credits = 3, finalGrade = 20.0, status = CourseStatus.PASSED),
      CourseItem(id = 4, semesterId = 2, code = "CS4", name = "Dropped Lab", credits = 2, finalGrade = 5.0, status = CourseStatus.DROPPED),
      CourseItem(id = 5, semesterId = 2, code = "CS5", name = "Ongoing", credits = 3, finalGrade = null, status = CourseStatus.IN_PROGRESS),
    )

    val term1 = gpaEngine.computeTermSummary(courses, semesterId = 1)
    // (3*18 + 4*16) / 7 = 118 / 7 = 16.86
    assertEquals(16.86, term1.gpa!!, 0.001)
    assertEquals(7, term1.passedCredits)

    val cumulative = gpaEngine.computeCumulativeSummary(courses)
    // (3*18 + 4*16 + 3*20) / 10 = 178 / 10 = 17.80
    assertEquals(17.8, cumulative.gpa!!, 0.001)
    assertEquals("17.80", cumulative.formattedGpa)
    assertEquals(10, cumulative.passedCredits)
    assertEquals(3, cumulative.inProgressCredits)
    assertEquals(2, cumulative.droppedCredits)

    // 0-100 scale
    val courses100 = listOf(
      CourseItem(id = 10, name = "Physics", credits = 3, finalGrade = 90.0, status = CourseStatus.PASSED),
      CourseItem(id = 11, name = "Calculus", credits = 3, finalGrade = 80.0, status = CourseStatus.PASSED),
    )
    val summary100 = gpaEngine.computeSummary(
      courses100,
      GpaConfig(scale = GradeScale.SCALE_100, decimalPrecision = 1),
    )
    assertEquals("85.0", summary100.formattedGpa)
  }

  @Test
  fun `gpa engine handles failed and retaken courses plus target gpa solver`() {
    val withRetake = listOf(
      CourseItem(id = 1, code = "MATH1", name = "Calculus", credits = 3, finalGrade = 8.0, status = CourseStatus.FAILED),
      CourseItem(id = 2, code = "MATH1", name = "Calculus", credits = 3, finalGrade = 16.0, status = CourseStatus.PASSED),
      CourseItem(id = 3, code = "ENG1", name = "English", credits = 2, finalGrade = 18.0, status = CourseStatus.PASSED),
    )

    val replacePolicy = gpaEngine.computeSummary(
      withRetake,
      GpaConfig(failedPolicy = FailedCoursePolicy.EXCLUDE_RETAKEN_PASSED),
    )
    // (3*16 + 2*18) / 5 = 84 / 5 = 16.80
    assertEquals(16.8, replacePolicy.gpa!!, 0.001)

    val includePolicy = gpaEngine.computeSummary(
      withRetake,
      GpaConfig(failedPolicy = FailedCoursePolicy.INCLUDE_ALL),
    )
    // (3*8 + 3*16 + 2*18) / 8 = 108 / 8 = 13.50
    assertEquals(13.5, includePolicy.gpa!!, 0.001)

    // Target GPA: current 10 credits with 16.0 average, 10 remaining credits, target 17.5 -> needs 19.0
    val existing = listOf(
      CourseItem(id = 1, name = "C1", credits = 10, finalGrade = 16.0, status = CourseStatus.PASSED),
    )
    val targetOk = gpaEngine.calculateRequiredGradeForTarget(existing, remainingCredits = 10, targetGpa = 17.5)
    assertTrue(targetOk.isAchievable)
    assertEquals(19.0, targetOk.requiredGrade!!, 0.001)

    val targetImpossible = gpaEngine.calculateRequiredGradeForTarget(existing, remainingCredits = 4, targetGpa = 19.0)
    assertFalse(targetImpossible.isAchievable)
    assertEquals(TargetGpaReason.EXCEEDS_MAX_SCALE, targetImpossible.reasonKey)

    val targetInvalid = gpaEngine.calculateRequiredGradeForTarget(existing, remainingCredits = 0, targetGpa = 18.0)
    assertNull(targetInvalid.requiredGrade)
    assertEquals(TargetGpaReason.INVALID_REMAINING_CREDITS, targetInvalid.reasonKey)
  }

  @Test
  fun `jalali converter accurately converts leap and non-leap dates bidirectionally`() {
    assertEquals(JalaliDate(1403, 1, 1), JalaliDateConverter.gregorianToJalali(LocalDate.of(2024, 3, 20)))
    assertEquals(LocalDate.of(2024, 3, 20), JalaliDateConverter.jalaliToGregorian(1403, 1, 1))

    // 1403 is a leap year (1403/12/30 == 2025-03-20)
    assertTrue(JalaliDateConverter.isJalaliLeapYear(1403))
    assertEquals(30, JalaliDateConverter.jalaliMonthLength(1403, 12))
    assertEquals(JalaliDate(1403, 12, 30), JalaliDateConverter.gregorianToJalali(LocalDate.of(2025, 3, 20)))
    assertEquals(LocalDate.of(2025, 3, 20), JalaliDateConverter.jalaliToGregorian(1403, 12, 30))

    // 1402 is non-leap
    assertFalse(JalaliDateConverter.isJalaliLeapYear(1402))
    assertEquals(29, JalaliDateConverter.jalaliMonthLength(1402, 12))
    assertEquals(JalaliDate(1402, 12, 29), JalaliDateConverter.gregorianToJalali(LocalDate.of(2024, 3, 19)))

    assertEquals(JalaliDate(1404, 1, 1), JalaliDateConverter.gregorianToJalali(LocalDate.of(2025, 3, 21)))
  }

  @Test
  fun `schedule conflict detector identifies overlaps and ignores adjacent or different day slots`() {
    val existing = listOf(
      ClassScheduleItem(id = 1, courseName = "Algorithms", dayOfWeek = 0, startMinutes = 8 * 60, endMinutes = 9 * 60 + 30),
      ClassScheduleItem(id = 2, courseName = "OS", dayOfWeek = 1, startMinutes = 9 * 60, endMinutes = 11 * 60),
    )

    // Overlapping on Saturday (09:00 - 10:30 overlaps 08:00 - 09:30)
    val overlapping = ClassScheduleItem(id = 0, courseName = "DB", dayOfWeek = 0, startMinutes = 9 * 60, endMinutes = 10 * 60 + 30)
    val conflicts = conflictDetector.findConflicts(overlapping, existing)
    assertEquals(1, conflicts.size)
    assertEquals("Algorithms", conflicts.first().existingSchedule.courseName)
    assertEquals(9 * 60, conflicts.first().overlapStartMinutes)
    assertEquals(9 * 60 + 30, conflicts.first().overlapEndMinutes)

    // Adjacent 09:30 - 11:00 should NOT conflict
    val adjacent = ClassScheduleItem(id = 0, courseName = "AI", dayOfWeek = 0, startMinutes = 9 * 60 + 30, endMinutes = 11 * 60)
    assertTrue(conflictDetector.findConflicts(adjacent, existing).isEmpty())

    // Editing same item id should NOT conflict with itself
    val selfEdit = existing[0].copy(endMinutes = 9 * 60 + 45)
    assertTrue(conflictDetector.findConflicts(selfEdit, existing).isEmpty())
    assertNotNull(conflictDetector.findAllConflicts(existing))
  }
}

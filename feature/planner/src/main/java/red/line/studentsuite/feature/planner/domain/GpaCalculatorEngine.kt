package red.line.studentsuite.feature.planner.domain

import java.math.BigDecimal
import java.math.RoundingMode

enum class GradeScale(val maxGrade: Double, val passGrade: Double) {
  SCALE_20(maxGrade = 20.0, passGrade = 10.0),
  SCALE_100(maxGrade = 100.0, passGrade = 50.0),
}

enum class FailedCoursePolicy {
  INCLUDE_ALL,
  EXCLUDE_RETAKEN_PASSED,
  EXCLUDE_ALL_FAILED,
}

data class GpaConfig(
  val scale: GradeScale = GradeScale.SCALE_20,
  val decimalPrecision: Int = 2,
  val failedPolicy: FailedCoursePolicy = FailedCoursePolicy.EXCLUDE_RETAKEN_PASSED,
)

data class GpaSummary(
  val gpa: Double?,
  val formattedGpa: String,
  val countedCredits: Int,
  val passedCredits: Int,
  val failedCredits: Int,
  val inProgressCredits: Int,
  val droppedCredits: Int,
  val countedCourseCount: Int,
)

data class TargetGpaCalculation(
  val targetGpa: Double,
  val remainingCredits: Int,
  val requiredGrade: Double?,
  val formattedRequiredGrade: String,
  val isAchievable: Boolean,
  val reasonKey: TargetGpaReason,
)

enum class TargetGpaReason {
  VALID_ACHIEVABLE,
  ALREADY_EXCEEDED_ZERO_NEEDED,
  EXCEEDS_MAX_SCALE,
  INVALID_REMAINING_CREDITS,
  INVALID_TARGET_RANGE,
}

class GpaCalculatorEngine {

  fun computeSummary(
    courses: List<CourseItem>,
    config: GpaConfig = GpaConfig(),
  ): GpaSummary {
    val precision = config.decimalPrecision.coerceIn(0, 4)

    var passedCredits = 0
    var failedCredits = 0
    var inProgressCredits = 0
    var droppedCredits = 0

    val eligibleGraded = mutableListOf<CourseItem>()

    courses.forEach { course ->
      if (course.status == CourseStatus.DROPPED) {
        if (course.credits > 0) droppedCredits += course.credits
        return@forEach
      }
      if (course.credits <= 0) {
        return@forEach
      }
      val rawGrade = course.finalGrade
      if (rawGrade == null || rawGrade.isNaN() || rawGrade.isInfinite() ||
        rawGrade < 0.0 || rawGrade > config.scale.maxGrade
      ) {
        inProgressCredits += course.credits
        return@forEach
      }

      val isPassed = course.status == CourseStatus.PASSED ||
        (course.status != CourseStatus.FAILED && rawGrade >= config.scale.passGrade)
      if (isPassed) {
        passedCredits += course.credits
      } else {
        failedCredits += course.credits
      }
      eligibleGraded += course
    }

    val filteredForGpa = applyFailedPolicy(eligibleGraded, config)
    val countedCredits = filteredForGpa.sumOf { it.credits }

    if (countedCredits <= 0) {
      return GpaSummary(
        gpa = null,
        formattedGpa = "--",
        countedCredits = 0,
        passedCredits = passedCredits,
        failedCredits = failedCredits,
        inProgressCredits = inProgressCredits,
        droppedCredits = droppedCredits,
        countedCourseCount = 0,
      )
    }

    val totalWeightedPoints = filteredForGpa.sumOf { course ->
      (course.finalGrade ?: 0.0) * course.credits.toDouble()
    }
    val rawGpa = totalWeightedPoints / countedCredits.toDouble()
    val roundedGpa = roundToPrecision(rawGpa, precision)

    return GpaSummary(
      gpa = roundedGpa,
      formattedGpa = formatFixed(roundedGpa, precision),
      countedCredits = countedCredits,
      passedCredits = passedCredits,
      failedCredits = failedCredits,
      inProgressCredits = inProgressCredits,
      droppedCredits = droppedCredits,
      countedCourseCount = filteredForGpa.size,
    )
  }

  fun computeTermSummary(
    allCourses: List<CourseItem>,
    semesterId: Long?,
    config: GpaConfig = GpaConfig(),
  ): GpaSummary {
    val termCourses = if (semesterId == null) {
      allCourses
    } else {
      allCourses.filter { it.semesterId == semesterId }
    }
    return computeSummary(termCourses, config)
  }

  fun computeCumulativeSummary(
    allCourses: List<CourseItem>,
    config: GpaConfig = GpaConfig(),
  ): GpaSummary = computeSummary(allCourses, config)

  fun simulateWithHypothetical(
    existingCourses: List<CourseItem>,
    hypotheticalCourses: List<CourseItem>,
    config: GpaConfig = GpaConfig(),
  ): GpaSummary = computeSummary(existingCourses + hypotheticalCourses, config)

  fun calculateRequiredGradeForTarget(
    existingCourses: List<CourseItem>,
    remainingCredits: Int,
    targetGpa: Double,
    config: GpaConfig = GpaConfig(),
  ): TargetGpaCalculation {
    val precision = config.decimalPrecision.coerceIn(0, 4)
    if (remainingCredits <= 0) {
      return TargetGpaCalculation(
        targetGpa = targetGpa,
        remainingCredits = remainingCredits,
        requiredGrade = null,
        formattedRequiredGrade = "--",
        isAchievable = false,
        reasonKey = TargetGpaReason.INVALID_REMAINING_CREDITS,
      )
    }
    if (targetGpa < 0.0 || targetGpa > config.scale.maxGrade || targetGpa.isNaN()) {
      return TargetGpaCalculation(
        targetGpa = targetGpa,
        remainingCredits = remainingCredits,
        requiredGrade = null,
        formattedRequiredGrade = "--",
        isAchievable = false,
        reasonKey = TargetGpaReason.INVALID_TARGET_RANGE,
      )
    }

    val currentSummary = computeSummary(existingCourses, config)
    val currentCredits = currentSummary.countedCredits
    val currentPoints = (currentSummary.gpa ?: 0.0) * currentCredits.toDouble()
    val totalCredits = currentCredits + remainingCredits
    val neededTotalPoints = targetGpa * totalCredits.toDouble()
    val neededRemainingPoints = neededTotalPoints - currentPoints
    val requiredRaw = neededRemainingPoints / remainingCredits.toDouble()
    val roundedRequired = roundToPrecision(requiredRaw, precision)

    return when {
      requiredRaw <= 0.0 -> TargetGpaCalculation(
        targetGpa = targetGpa,
        remainingCredits = remainingCredits,
        requiredGrade = 0.0,
        formattedRequiredGrade = formatFixed(0.0, precision),
        isAchievable = true,
        reasonKey = TargetGpaReason.ALREADY_EXCEEDED_ZERO_NEEDED,
      )
      requiredRaw > config.scale.maxGrade -> TargetGpaCalculation(
        targetGpa = targetGpa,
        remainingCredits = remainingCredits,
        requiredGrade = roundedRequired,
        formattedRequiredGrade = formatFixed(roundedRequired, precision),
        isAchievable = false,
        reasonKey = TargetGpaReason.EXCEEDS_MAX_SCALE,
      )
      else -> TargetGpaCalculation(
        targetGpa = targetGpa,
        remainingCredits = remainingCredits,
        requiredGrade = roundedRequired,
        formattedRequiredGrade = formatFixed(roundedRequired, precision),
        isAchievable = true,
        reasonKey = TargetGpaReason.VALID_ACHIEVABLE,
      )
    }
  }

  private fun applyFailedPolicy(
    gradedCourses: List<CourseItem>,
    config: GpaConfig,
  ): List<CourseItem> {
    fun isFailed(course: CourseItem): Boolean {
      if (course.status == CourseStatus.FAILED) return true
      if (course.status == CourseStatus.PASSED) return false
      val grade = course.finalGrade ?: return false
      return grade < config.scale.passGrade
    }

    return when (config.failedPolicy) {
      FailedCoursePolicy.INCLUDE_ALL -> gradedCourses
      FailedCoursePolicy.EXCLUDE_ALL_FAILED -> gradedCourses.filterNot(::isFailed)
      FailedCoursePolicy.EXCLUDE_RETAKEN_PASSED -> {
        val passedKeys = gradedCourses
          .filterNot(::isFailed)
          .flatMap { course ->
            listOfNotNull(
              course.code.trim().lowercase().takeIf { it.isNotEmpty() }?.let { "code:$it" },
              course.name.trim().lowercase().takeIf { it.isNotEmpty() }?.let { "name:$it" },
            )
          }
          .toSet()

        gradedCourses.filterNot { course ->
          if (!isFailed(course)) {
            false
          } else {
            val codeKey = course.code.trim().lowercase().takeIf { it.isNotEmpty() }?.let { "code:$it" }
            val nameKey = course.name.trim().lowercase().takeIf { it.isNotEmpty() }?.let { "name:$it" }
            (codeKey != null && codeKey in passedKeys) || (nameKey != null && nameKey in passedKeys)
          }
        }
      }
    }
  }

  private fun roundToPrecision(value: Double, precision: Int): Double =
    BigDecimal.valueOf(value)
      .setScale(precision, RoundingMode.HALF_UP)
      .toDouble()

  private fun formatFixed(value: Double, precision: Int): String =
    BigDecimal.valueOf(value)
      .setScale(precision, RoundingMode.HALF_UP)
      .toPlainString()
}

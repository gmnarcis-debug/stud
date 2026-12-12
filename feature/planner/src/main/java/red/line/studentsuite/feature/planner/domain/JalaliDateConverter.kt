package red.line.studentsuite.feature.planner.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class JalaliDate(
  val year: Int,
  val month: Int,
  val day: Int,
) {
  fun formatNumeric(): String =
    "%04d/%02d/%02d".format(year, month, day)

  fun formatVerboseFa(): String =
    "$day ${JalaliDateConverter.jalaliMonthNameFa(month)} $year"
}

data class CalendarDayCell(
  val gregorianDate: LocalDate,
  val jalaliDate: JalaliDate,
  val inCurrentMonth: Boolean,
  val isToday: Boolean,
)

enum class CalendarDisplayMode {
  JALALI,
  GREGORIAN,
}

object JalaliDateConverter {

  private val jalaliMonthsFa = listOf(
    "فروردین", "اردیبهشت", "خرداد",
    "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر",
    "دی", "بهمن", "اسفند",
  )

  private val gregorianMonthsFa = listOf(
    "ژانویه", "فوریه", "مارس",
    "آوریل", "مه", "ژوئن",
    "ژوئیه", "اوت", "سپتامبر",
    "اکتبر", "نوامبر", "دسامبر",
  )

  private val gregorianMonthsEn = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
  )

  private val jalaliMonthsEn = listOf(
    "Farvardin", "Ordibehesht", "Khordad",
    "Tir", "Mordad", "Shahrivar",
    "Mehr", "Aban", "Azar",
    "Dey", "Bahman", "Esfand",
  )

  // Day of week: 0 = Saturday .. 6 = Friday
  private val weekdayNamesFa = listOf(
    "شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه",
  )

  private val weekdayShortFa = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")

  private val weekdayNamesEn = listOf(
    "Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday",
  )

  private val weekdayShortEn = listOf("Sa", "Su", "Mo", "Tu", "We", "Th", "Fr")

  fun jalaliMonthNameFa(month: Int): String =
    jalaliMonthsFa.getOrElse((month - 1).coerceIn(0, 11)) { "" }

  fun jalaliMonthNameEn(month: Int): String =
    jalaliMonthsEn.getOrElse((month - 1).coerceIn(0, 11)) { "" }

  fun gregorianMonthNameFa(month: Int): String =
    gregorianMonthsFa.getOrElse((month - 1).coerceIn(0, 11)) { "" }

  fun gregorianMonthNameEn(month: Int): String =
    gregorianMonthsEn.getOrElse((month - 1).coerceIn(0, 11)) { "" }

  fun weekdayNameFa(dayIndex0Sat: Int): String =
    weekdayNamesFa.getOrElse(dayIndex0Sat.coerceIn(0, 6)) { "" }

  fun weekdayNameEn(dayIndex0Sat: Int): String =
    weekdayNamesEn.getOrElse(dayIndex0Sat.coerceIn(0, 6)) { "" }

  fun weekdayShortFaList(): List<String> = weekdayShortFa
  fun weekdayShortEnList(): List<String> = weekdayShortEn

  /** Converts Java DayOfWeek (MON=1..SUN=7) to Saturday=0..Friday=6 */
  fun saturdayBasedDayOfWeek(date: LocalDate): Int =
    when (date.dayOfWeek.value) {
      6 -> 0
      7 -> 1
      1 -> 2
      2 -> 3
      3 -> 4
      4 -> 5
      5 -> 6
      else -> 0
    }

  fun gregorianToJalali(date: LocalDate): JalaliDate =
    gregorianToJalali(date.year, date.monthValue, date.dayOfMonth)

  fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
    require(gm in 1..12) { "Invalid Gregorian month: $gm" }
    require(gd in 1..31) { "Invalid Gregorian day: $gd" }
    val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) +
      ((gy2 + 399) / 400) + gd + gdm[gm - 1]
    var jy = -1595 + (33 * (days / 12053))
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
      jy += (days - 1) / 365
      days = (days - 1) % 365
    }
    val jm = if (days < 186) 1 + (days / 31) else 7 + ((days - 186) / 30)
    val jd = 1 + if (days < 186) (days % 31) else ((days - 186) % 30)
    return JalaliDate(year = jy, month = jm, day = jd)
  }

  fun jalaliToGregorian(jalali: JalaliDate): LocalDate =
    jalaliToGregorian(jalali.year, jalali.month, jalali.day)

  fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): LocalDate {
    require(jm in 1..12) { "Invalid Jalali month: $jm" }
    val maxDay = jalaliMonthLength(jy, jm)
    require(jd in 1..maxDay) { "Invalid Jalali day $jd for $jy/$jm (max $maxDay)" }
    val jyAdj = jy + 1595
    var days = -355668 + (365 * jyAdj) + ((jyAdj / 33) * 8) + (((jyAdj % 33) + 3) / 4) + jd +
      (if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186)
    var gy = 400 * (days / 146097)
    days %= 146097
    if (days > 36524) {
      gy += 100 * (--days / 36524)
      days %= 36524
      if (days >= 365) days++
    }
    gy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
      gy += (days - 1) / 365
      days = (days - 1) % 365
    }
    var gd = days + 1
    val isLeapG = (gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)
    val salA = intArrayOf(0, 31, if (isLeapG) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
    var gm = 0
    while (gm < 13 && gd > salA[gm]) {
      gd -= salA[gm]
      gm++
    }
    return LocalDate.of(gy, gm, gd)
  }

  fun isJalaliLeapYear(jy: Int): Boolean {
    val jyAdj = jy + 1595
    // Candidate leap check via exact round-trip of Esfand 30
    val days = -355668 + (365 * jyAdj) + ((jyAdj / 33) * 8) + (((jyAdj % 33) + 3) / 4) + 30 +
      ((12 - 7) * 30 + 186)
    var gy = 400 * (days / 146097)
    var rem = days % 146097
    if (rem > 36524) {
      gy += 100 * (--rem / 36524)
      rem %= 36524
      if (rem >= 365) rem++
    }
    gy += 4 * (rem / 1461)
    rem %= 1461
    if (rem > 365) {
      gy += (rem - 1) / 365
      rem = (rem - 1) % 365
    }
    var gd = rem + 1
    val isLeapG = (gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)
    val salA = intArrayOf(0, 31, if (isLeapG) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
    var gm = 0
    while (gm < 13 && gd > salA[gm]) {
      gd -= salA[gm]
      gm++
    }
    val roundTrip = gregorianToJalali(gy, gm, gd)
    return roundTrip.year == jy && roundTrip.month == 12 && roundTrip.day == 30
  }

  fun jalaliMonthLength(jy: Int, jm: Int): Int =
    when (jm) {
      in 1..6 -> 31
      in 7..11 -> 30
      12 -> if (isJalaliLeapYear(jy)) 30 else 29
      else -> throw IllegalArgumentException("Invalid Jalali month: $jm")
    }

  fun buildJalaliMonthGrid(
    jalaliYear: Int,
    jalaliMonth: Int,
    today: LocalDate = LocalDate.now(),
  ): List<CalendarDayCell> {
    val firstDayGregorian = jalaliToGregorian(jalaliYear, jalaliMonth, 1)
    val leadingEmpty = saturdayBasedDayOfWeek(firstDayGregorian)
    val monthLen = jalaliMonthLength(jalaliYear, jalaliMonth)
    val totalCells = ((leadingEmpty + monthLen + 6) / 7) * 7
    val startDate = firstDayGregorian.minusDays(leadingEmpty.toLong())

    return (0 until totalCells).map { offset ->
      val gDate = startDate.plusDays(offset.toLong())
      val jDate = gregorianToJalali(gDate)
      CalendarDayCell(
        gregorianDate = gDate,
        jalaliDate = jDate,
        inCurrentMonth = jDate.year == jalaliYear && jDate.month == jalaliMonth,
        isToday = gDate == today,
      )
    }
  }

  fun buildGregorianMonthGrid(
    year: Int,
    month: Int,
    today: LocalDate = LocalDate.now(),
  ): List<CalendarDayCell> {
    val firstDay = LocalDate.of(year, month, 1)
    val leadingEmpty = saturdayBasedDayOfWeek(firstDay)
    val monthLen = firstDay.lengthOfMonth()
    val totalCells = ((leadingEmpty + monthLen + 6) / 7) * 7
    val startDate = firstDay.minusDays(leadingEmpty.toLong())

    return (0 until totalCells).map { offset ->
      val gDate = startDate.plusDays(offset.toLong())
      CalendarDayCell(
        gregorianDate = gDate,
        jalaliDate = gregorianToJalali(gDate),
        inCurrentMonth = gDate.year == year && gDate.monthValue == month,
        isToday = gDate == today,
      )
    }
  }

  fun millisToLocalDate(
    millis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): LocalDate = Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

  fun millisToJalaliDate(
    millis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): JalaliDate = gregorianToJalali(millisToLocalDate(millis, zoneId))

  fun localDateAndMinutesToMillis(
    date: LocalDate,
    minutesOfDay: Int = 9 * 60,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Long {
    val hour = (minutesOfDay / 60).coerceIn(0, 23)
    val minute = (minutesOfDay % 60).coerceIn(0, 59)
    return LocalDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, minute)
      .atZone(zoneId)
      .toInstant()
      .toEpochMilli()
  }

  fun daysUntil(
    targetMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Long {
    val today = millisToLocalDate(nowMillis, zoneId)
    val target = millisToLocalDate(targetMillis, zoneId)
    return ChronoUnit.DAYS.between(today, target)
  }

  fun formatMinutes(minutes: Int): String {
    val safe = minutes.coerceIn(0, 23 * 60 + 59)
    return "%02d:%02d".format(safe / 60, safe % 60)
  }
}

package red.line.studentsuite.feature.calculator.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import red.line.studentsuite.core.common.model.LocalizedText

enum class UnitCategory(
  val title: LocalizedText,
  val baseNote: LocalizedText? = null,
) {
  LENGTH(LocalizedText("طول", "Length")),
  MASS(LocalizedText("جرم", "Mass")),
  TEMPERATURE(LocalizedText("دما", "Temperature")),
  AREA(LocalizedText("مساحت", "Area")),
  VOLUME(LocalizedText("حجم", "Volume")),
  TIME(LocalizedText("زمان", "Time")),
  SPEED(LocalizedText("سرعت", "Speed")),
  PRESSURE(LocalizedText("فشار", "Pressure")),
  ENERGY(LocalizedText("انرژی", "Energy")),
  DIGITAL_DATA(
    title = LocalizedText("داده دیجیتال", "Digital Data"),
    baseNote = LocalizedText(
      fa = "در استاندارد SI مبنای ۱۰۰۰ (KB/MB/GB/TB) و در استاندارد دودویی IEC مبنای ۱۰۲۴ (KiB/MiB/GiB/TiB) استفاده می‌شود.",
      en = "SI decimal units use base 1000 (KB/MB/GB/TB) while IEC binary units use base 1024 (KiB/MiB/GiB/TiB).",
    ),
  ),
}

enum class DataStandardBase(val label: LocalizedText) {
  DECIMAL_1000(LocalizedText("مبنای ۱۰۰۰ (SI)", "Base 1000 (SI)")),
  BINARY_1024(LocalizedText("مبنای ۱۰۲۴ (IEC)", "Base 1024 (IEC)")),
}

data class MeasurementUnit(
  val id: String,
  val symbol: String,
  val label: LocalizedText,
  val factorToBase: BigDecimal,
)

class UnitConverterEngine {
  private val mathContext = MathContext(16, RoundingMode.HALF_UP)

  fun getUnits(
    category: UnitCategory,
    dataBase: DataStandardBase = DataStandardBase.DECIMAL_1000,
  ): List<MeasurementUnit> =
    when (category) {
      UnitCategory.LENGTH -> listOf(
        MeasurementUnit("m", "m", LocalizedText("متر", "Meter"), BigDecimal("1")),
        MeasurementUnit("km", "km", LocalizedText("کیلومتر", "Kilometer"), BigDecimal("1000")),
        MeasurementUnit("cm", "cm", LocalizedText("سانتی‌متر", "Centimeter"), BigDecimal("0.01")),
        MeasurementUnit("mm", "mm", LocalizedText("میلی‌متر", "Millimeter"), BigDecimal("0.001")),
        MeasurementUnit("in", "in", LocalizedText("اینچ", "Inch"), BigDecimal("0.0254")),
        MeasurementUnit("ft", "ft", LocalizedText("فوت", "Foot"), BigDecimal("0.3048")),
        MeasurementUnit("mi", "mi", LocalizedText("مایل", "Mile"), BigDecimal("1609.344")),
      )
      UnitCategory.MASS -> listOf(
        MeasurementUnit("kg", "kg", LocalizedText("کیلوگرم", "Kilogram"), BigDecimal("1")),
        MeasurementUnit("g", "g", LocalizedText("گرم", "Gram"), BigDecimal("0.001")),
        MeasurementUnit("mg", "mg", LocalizedText("میلی‌گرم", "Milligram"), BigDecimal("0.000001")),
        MeasurementUnit("t", "t", LocalizedText("تن", "Metric Ton"), BigDecimal("1000")),
        MeasurementUnit("lb", "lb", LocalizedText("پوند", "Pound"), BigDecimal("0.45359237")),
        MeasurementUnit("oz", "oz", LocalizedText("اونس", "Ounce"), BigDecimal("0.028349523125")),
      )
      UnitCategory.TEMPERATURE -> listOf(
        MeasurementUnit("c", "°C", LocalizedText("سلسیوس", "Celsius"), BigDecimal.ONE),
        MeasurementUnit("f", "°F", LocalizedText("فارنهایت", "Fahrenheit"), BigDecimal.ONE),
        MeasurementUnit("k", "K", LocalizedText("کلوین", "Kelvin"), BigDecimal.ONE),
      )
      UnitCategory.AREA -> listOf(
        MeasurementUnit("m2", "m²", LocalizedText("متر مربع", "Square Meter"), BigDecimal("1")),
        MeasurementUnit("km2", "km²", LocalizedText("کیلومتر مربع", "Square Kilometer"), BigDecimal("1000000")),
        MeasurementUnit("ha", "ha", LocalizedText("هکتار", "Hectare"), BigDecimal("10000")),
        MeasurementUnit("acre", "acre", LocalizedText("جریب (Acre)", "Acre"), BigDecimal("4046.8564224")),
        MeasurementUnit("cm2", "cm²", LocalizedText("سانتی‌متر مربع", "Square Centimeter"), BigDecimal("0.0001")),
      )
      UnitCategory.VOLUME -> listOf(
        MeasurementUnit("l", "L", LocalizedText("لیتر", "Liter"), BigDecimal("1")),
        MeasurementUnit("ml", "mL", LocalizedText("میلی‌لیتر", "Milliliter"), BigDecimal("0.001")),
        MeasurementUnit("m3", "m³", LocalizedText("متر مکعب", "Cubic Meter"), BigDecimal("1000")),
        MeasurementUnit("gal", "gal", LocalizedText("گالن (US)", "Gallon (US)"), BigDecimal("3.785411784")),
      )
      UnitCategory.TIME -> listOf(
        MeasurementUnit("s", "s", LocalizedText("ثانیه", "Second"), BigDecimal("1")),
        MeasurementUnit("min", "min", LocalizedText("دقیقه", "Minute"), BigDecimal("60")),
        MeasurementUnit("h", "h", LocalizedText("ساعت", "Hour"), BigDecimal("3600")),
        MeasurementUnit("day", "d", LocalizedText("روز", "Day"), BigDecimal("86400")),
        MeasurementUnit("week", "wk", LocalizedText("هفته", "Week"), BigDecimal("604800")),
      )
      UnitCategory.SPEED -> listOf(
        MeasurementUnit("ms", "m/s", LocalizedText("متر بر ثانیه", "Meter/Second"), BigDecimal("1")),
        MeasurementUnit("kmh", "km/h", LocalizedText("کیلومتر بر ساعت", "Kilometer/Hour"), BigDecimal("1").divide(BigDecimal("3.6"), mathContext)),
        MeasurementUnit("mph", "mph", LocalizedText("مایل بر ساعت", "Mile/Hour"), BigDecimal("0.44704")),
      )
      UnitCategory.PRESSURE -> listOf(
        MeasurementUnit("pa", "Pa", LocalizedText("پاسکال", "Pascal"), BigDecimal("1")),
        MeasurementUnit("kpa", "kPa", LocalizedText("کیلوپاسکال", "Kilopascal"), BigDecimal("1000")),
        MeasurementUnit("bar", "bar", LocalizedText("بار", "Bar"), BigDecimal("100000")),
        MeasurementUnit("atm", "atm", LocalizedText("اتمسفر", "Atmosphere"), BigDecimal("101325")),
      )
      UnitCategory.ENERGY -> listOf(
        MeasurementUnit("j", "J", LocalizedText("ژول", "Joule"), BigDecimal("1")),
        MeasurementUnit("kj", "kJ", LocalizedText("کیلوژول", "Kilojoule"), BigDecimal("1000")),
        MeasurementUnit("cal", "cal", LocalizedText("کالری", "Calorie"), BigDecimal("4.184")),
        MeasurementUnit("kcal", "kcal", LocalizedText("کیلوکالری", "Kilocalorie"), BigDecimal("4184")),
        MeasurementUnit("kwh", "kWh", LocalizedText("کیلووات ساعت", "Kilowatt-hour"), BigDecimal("3600000")),
      )
      UnitCategory.DIGITAL_DATA -> {
        val base = if (dataBase == DataStandardBase.DECIMAL_1000) BigDecimal("1000") else BigDecimal("1024")
        val prefix = if (dataBase == DataStandardBase.DECIMAL_1000) "" else "i"
        listOf(
          MeasurementUnit("b", "B", LocalizedText("بایت", "Byte"), BigDecimal.ONE),
          MeasurementUnit("kb", "K${prefix}B", LocalizedText(if (prefix.isEmpty()) "کیلوبایت (SI)" else "کیبی‌بایت (IEC)", "K${prefix}B"), base),
          MeasurementUnit("mb", "M${prefix}B", LocalizedText(if (prefix.isEmpty()) "مگابایت (SI)" else "مبی‌بایت (IEC)", "M${prefix}B"), base.pow(2)),
          MeasurementUnit("gb", "G${prefix}B", LocalizedText(if (prefix.isEmpty()) "گیگابایت (SI)" else "گیبی‌بایت (IEC)", "G${prefix}B"), base.pow(3)),
          MeasurementUnit("tb", "T${prefix}B", LocalizedText(if (prefix.isEmpty()) "ترابایت (SI)" else "تبی‌بایت (IEC)", "T${prefix}B"), base.pow(4)),
        )
      }
    }

  fun convert(
    rawValue: String,
    category: UnitCategory,
    fromUnitId: String,
    toUnitId: String,
    dataBase: DataStandardBase = DataStandardBase.DECIMAL_1000,
  ): String? {
    val normalized = ScientificExpressionEvaluator().normalizeDigitsAndSymbols(rawValue)
    val input = normalized.toBigDecimalOrNull() ?: return null
    val units = getUnits(category, dataBase)
    val from = units.firstOrNull { it.id == fromUnitId } ?: return null
    val to = units.firstOrNull { it.id == toUnitId } ?: return null

    val result = if (category == UnitCategory.TEMPERATURE) {
      convertTemperature(input, from.id, to.id)
    } else {
      val baseVal = input.multiply(from.factorToBase, mathContext)
      baseVal.divide(to.factorToBase, mathContext)
    }

    val rounded = result.round(MathContext(12, RoundingMode.HALF_UP))
    return if (rounded.compareTo(BigDecimal.ZERO) == 0) {
      "0"
    } else {
      rounded.stripTrailingZeros().toPlainString()
    }
  }

  private fun convertTemperature(value: BigDecimal, from: String, to: String): BigDecimal {
    val celsius = when (from) {
      "c" -> value
      "f" -> value.subtract(BigDecimal("32"), mathContext)
        .multiply(BigDecimal("5"), mathContext)
        .divide(BigDecimal("9"), mathContext)
      "k" -> value.subtract(BigDecimal("273.15"), mathContext)
      else -> value
    }
    return when (to) {
      "c" -> celsius
      "f" -> celsius.multiply(BigDecimal("9"), mathContext)
        .divide(BigDecimal("5"), mathContext)
        .add(BigDecimal("32"), mathContext)
      "k" -> celsius.add(BigDecimal("273.15"), mathContext)
      else -> celsius
    }
  }
}

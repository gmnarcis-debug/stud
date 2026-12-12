package red.line.studentsuite.feature.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import red.line.studentsuite.feature.calculator.domain.AngleUnit
import red.line.studentsuite.feature.calculator.domain.DataStandardBase
import red.line.studentsuite.feature.calculator.domain.EvaluationResult
import red.line.studentsuite.feature.calculator.domain.ScientificExpressionEvaluator
import red.line.studentsuite.feature.calculator.domain.StatisticsEngine
import red.line.studentsuite.feature.calculator.domain.StatisticsResult
import red.line.studentsuite.feature.calculator.domain.UnitCategory
import red.line.studentsuite.feature.calculator.domain.UnitConverterEngine

class CalculatorEnginesTest {

  private val evaluator = ScientificExpressionEvaluator()
  private val stats = StatisticsEngine(evaluator)
  private val converter = UnitConverterEngine()

  @Test
  fun `basic operations precedence parentheses and persian digits evaluate accurately`() {
    val res1 = evaluator.evaluate("2 + 3 * 4")
    assertEquals("14", (res1 as EvaluationResult.Success).formatted)

    val res2 = evaluator.evaluate("(2 + 3) * 4 - 6 / 2")
    assertEquals("17", (res2 as EvaluationResult.Success).formatted)

    // Persian digits + symbols
    val res3 = evaluator.evaluate("۱۲ + ۳ × ۴ − ۵٫۵")
    assertEquals("18.5", (res3 as EvaluationResult.Success).formatted)

    val modRes = evaluator.evaluate("17 mod 5")
    assertEquals("2", (modRes as EvaluationResult.Success).formatted)
  }

  @Test
  fun `powers roots logs factorials and trig DEG vs RAD evaluate accurately`() {
    assertEquals("8", (evaluator.evaluate("2^3") as EvaluationResult.Success).formatted)
    assertEquals("9", (evaluator.evaluate("sqrt(81)") as EvaluationResult.Success).formatted)
    assertEquals("3", (evaluator.evaluate("cbrt(27)") as EvaluationResult.Success).formatted)
    assertEquals("2", (evaluator.evaluate("log10(100)") as EvaluationResult.Success).formatted)
    assertEquals("1", (evaluator.evaluate("ln(e)") as EvaluationResult.Success).formatted)
    assertEquals("120", (evaluator.evaluate("5!") as EvaluationResult.Success).formatted)
    assertEquals("7", (evaluator.evaluate("abs(-7)") as EvaluationResult.Success).formatted)

    // DEG vs RAD
    val sinDeg = (evaluator.evaluate("sin(30)", AngleUnit.DEG) as EvaluationResult.Success).value.toDouble()
    assertEquals(0.5, sinDeg, 1e-6)

    val cosDeg = (evaluator.evaluate("cos(60)", AngleUnit.DEG) as EvaluationResult.Success).value.toDouble()
    assertEquals(0.5, cosDeg, 1e-6)

    val sinRad = (evaluator.evaluate("sin(pi / 6)", AngleUnit.RAD) as EvaluationResult.Success).value.toDouble()
    assertEquals(0.5, sinRad, 1e-6)

    val asinDeg = (evaluator.evaluate("asin(0.5)", AngleUnit.DEG) as EvaluationResult.Success).value.toDouble()
    assertEquals(30.0, asinDeg, 1e-6)

    val tanDeg = (evaluator.evaluate("tan(45)", AngleUnit.DEG) as EvaluationResult.Success).value.toDouble()
    assertEquals(1.0, tanDeg, 1e-6)
  }

  @Test
  fun `evaluator safely handles division by zero domain errors and incomplete input`() {
    assertTrue(evaluator.evaluate("10 / 0") is EvaluationResult.Error)
    assertTrue(evaluator.evaluate("sqrt(-9)") is EvaluationResult.Error)
    assertTrue(evaluator.evaluate("ln(0)") is EvaluationResult.Error)
    assertTrue(evaluator.evaluate("tan(90)", AngleUnit.DEG) is EvaluationResult.Error)
    assertTrue(evaluator.evaluate("2 + (3 *") is EvaluationResult.Error)
    assertTrue(evaluator.evaluate("   ") is EvaluationResult.Error)
  }

  @Test
  fun `statistics engine computes mean median mode variance stddev and handles invalid inputs`() {
    val odd = stats.analyze("10, 20, 20, 30, 40") as StatisticsResult.Success
    assertEquals(5, odd.summary.count)
    assertEquals(120.0, odd.summary.sum, 1e-6)
    assertEquals(24.0, odd.summary.mean, 1e-6)
    assertEquals(20.0, odd.summary.median, 1e-6)
    assertEquals(listOf(20.0), odd.summary.modes)
    assertEquals(10.0, odd.summary.min, 1e-6)
    assertEquals(40.0, odd.summary.max, 1e-6)
    assertEquals(30.0, odd.summary.range, 1e-6)
    assertEquals(104.0, odd.summary.populationVariance, 1e-6)
    assertEquals(130.0, odd.summary.sampleVariance!!, 1e-6)
    assertEquals(300.0, odd.summary.percentChangeFirstToLast!!, 1e-6)

    val even = stats.analyze("1 2 3 4") as StatisticsResult.Success
    assertEquals(2.5, even.summary.median, 1e-6)
    assertTrue(even.summary.modes.isEmpty())

    assertTrue(stats.analyze("") is StatisticsResult.Error)
    assertTrue(stats.analyze("12, abc, 15") is StatisticsResult.Error)
  }

  @Test
  fun `unit converter converts all categories accurately including 1000 vs 1024 digital data`() {
    assertEquals("2.5", converter.convert("2500", UnitCategory.LENGTH, "m", "km"))
    assertEquals("212", converter.convert("100", UnitCategory.TEMPERATURE, "c", "f"))
    assertEquals("273.15", converter.convert("0", UnitCategory.TEMPERATURE, "c", "k"))
    assertEquals("5000", converter.convert("5", UnitCategory.MASS, "kg", "g"))
    assertEquals("108", converter.convert("30", UnitCategory.SPEED, "ms", "kmh"))
    assertEquals("1", converter.convert("1000", UnitCategory.PRESSURE, "pa", "kpa"))
    assertEquals("1", converter.convert("1000", UnitCategory.ENERGY, "j", "kj"))

    // Digital data: 1000 SI vs 1024 IEC
    assertEquals(
      "1",
      converter.convert("1000", UnitCategory.DIGITAL_DATA, "mb", "gb", DataStandardBase.DECIMAL_1000),
    )
    assertEquals(
      "1",
      converter.convert("1024", UnitCategory.DIGITAL_DATA, "mb", "gb", DataStandardBase.BINARY_1024),
    )
    assertNull(converter.convert("not-a-number", UnitCategory.LENGTH, "m", "km"))
  }
}

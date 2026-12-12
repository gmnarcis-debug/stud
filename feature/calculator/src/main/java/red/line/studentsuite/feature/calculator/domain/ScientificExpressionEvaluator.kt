package red.line.studentsuite.feature.calculator.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh
import red.line.studentsuite.core.common.model.LocalizedText

enum class AngleUnit {
  DEG,
  RAD,
}

sealed interface EvaluationResult {
  data class Success(
    val value: BigDecimal,
    val formatted: String,
  ) : EvaluationResult

  data class Error(
    val message: LocalizedText,
  ) : EvaluationResult
}

private enum class TokenType {
  NUMBER,
  IDENTIFIER,
  PLUS,
  MINUS,
  MULTIPLY,
  DIVIDE,
  MODULO,
  POWER,
  PERCENT,
  FACTORIAL,
  LPAREN,
  RPAREN,
}

private data class CalcToken(
  val type: TokenType,
  val raw: String,
)

class ScientificExpressionEvaluator {
  private val mathContext = MathContext(16, RoundingMode.HALF_UP)

  fun normalizeDigitsAndSymbols(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      when (ch) {
        in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
        in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
        '٫' -> sb.append('.')
        '٬', ',' -> Unit
        '×' -> sb.append('*')
        '÷' -> sb.append('/')
        '−', '–' -> sb.append('-')
        '√' -> sb.append("sqrt")
        'π' -> sb.append("pi")
        else -> sb.append(ch)
      }
    }
    return sb.toString().trim()
  }

  fun evaluate(
    rawExpression: String,
    angleUnit: AngleUnit = AngleUnit.DEG,
  ): EvaluationResult {
    val normalized = normalizeDigitsAndSymbols(rawExpression)
    if (normalized.isBlank()) {
      return EvaluationResult.Error(
        LocalizedText("عبارت ریاضی وارد نشده است", "Expression is empty"),
      )
    }

    return try {
      val tokens = tokenize(normalized)
      val parser = Parser(tokens, angleUnit)
      val value = parser.parseExpression()
      if (!parser.isAtEnd()) {
        return EvaluationResult.Error(
          LocalizedText("نحو عبارت ریاضی نامعتبر است", "Invalid expression syntax"),
        )
      }
      EvaluationResult.Success(
        value = value,
        formatted = formatNumber(value),
      )
    } catch (e: CalcEvalException) {
      EvaluationResult.Error(e.localizedMessage)
    } catch (_: ArithmeticException) {
      EvaluationResult.Error(
        LocalizedText("خطای محاسباتی یا سرریز عدد", "Arithmetic error or numeric overflow"),
      )
    } catch (_: Exception) {
      EvaluationResult.Error(
        LocalizedText("عبارت نامعتبر یا ناقص است", "Invalid or incomplete expression"),
      )
    }
  }

  fun formatNumber(value: BigDecimal): String {
    val rounded = value.round(MathContext(14, RoundingMode.HALF_UP))
    if (rounded.compareTo(BigDecimal.ZERO) == 0) return "0"
    val absVal = rounded.abs()
    return if (absVal >= BigDecimal("1E12") || (absVal > BigDecimal.ZERO && absVal < BigDecimal("1E-9"))) {
      rounded.stripTrailingZeros().toString()
    } else {
      rounded.stripTrailingZeros().toPlainString()
    }
  }

  private fun tokenize(input: String): List<CalcToken> {
    val rawTokens = mutableListOf<CalcToken>()
    var i = 0
    while (i < input.length) {
      val ch = input[i]
      when {
        ch.isWhitespace() -> i++
        ch.isDigit() || ch == '.' -> {
          val start = i
          var dotCount = 0
          while (i < input.length && (input[i].isDigit() || input[i] == '.')) {
            if (input[i] == '.') dotCount++
            if (dotCount > 1) {
              throw CalcEvalException(
                LocalizedText("تعداد اعشار نامعتبر است", "Invalid decimal format"),
              )
            }
            i++
          }
          // Support scientific notation e.g. 1.5E-4 or 2e3
          if (i < input.length && (input[i] == 'E' || input[i] == 'e')) {
            val expPos = i
            var next = i + 1
            if (next < input.length && (input[next] == '+' || input[next] == '-')) next++
            if (next < input.length && input[next].isDigit()) {
              while (next < input.length && input[next].isDigit()) next++
              i = next
            } else {
              i = expPos
            }
          }
          val numStr = input.substring(start, i)
          if (numStr == ".") {
            throw CalcEvalException(
              LocalizedText("عدد اعشاری ناقص است", "Incomplete decimal number"),
            )
          }
          rawTokens.add(CalcToken(TokenType.NUMBER, numStr))
        }
        ch.isLetter() -> {
          val start = i
          while (i < input.length && input[i].isLetter()) {
            i++
          }
          var word = input.substring(start, i).lowercase()
          // "log10" is the only function name that contains digits
          if (word == "log" && input.startsWith("10", i) &&
            !(i + 2 < input.length && (input[i + 2].isDigit() || input[i + 2] == '.'))
          ) {
            i += 2
            word = "log10"
          }
          if (word == "mod") {
            rawTokens.add(CalcToken(TokenType.MODULO, "mod"))
          } else {
            rawTokens.add(CalcToken(TokenType.IDENTIFIER, word))
          }
        }
        ch == '+' -> {
          rawTokens.add(CalcToken(TokenType.PLUS, "+"))
          i++
        }
        ch == '-' -> {
          rawTokens.add(CalcToken(TokenType.MINUS, "-"))
          i++
        }
        ch == '*' -> {
          rawTokens.add(CalcToken(TokenType.MULTIPLY, "*"))
          i++
        }
        ch == '/' -> {
          rawTokens.add(CalcToken(TokenType.DIVIDE, "/"))
          i++
        }
        ch == '^' -> {
          rawTokens.add(CalcToken(TokenType.POWER, "^"))
          i++
        }
        ch == '%' -> {
          rawTokens.add(CalcToken(TokenType.PERCENT, "%"))
          i++
        }
        ch == '!' -> {
          rawTokens.add(CalcToken(TokenType.FACTORIAL, "!"))
          i++
        }
        ch == '(' -> {
          rawTokens.add(CalcToken(TokenType.LPAREN, "("))
          i++
        }
        ch == ')' -> {
          rawTokens.add(CalcToken(TokenType.RPAREN, ")"))
          i++
        }
        else -> throw CalcEvalException(
          LocalizedText("کاراکتر ناشناخته: $ch", "Unknown symbol: $ch"),
        )
      }
    }

    // Insert implicit multiplication tokens where mathematically standard: e.g. 2pi, 2(3), (2)(3), 3sin(x)
    val result = mutableListOf<CalcToken>()
    for (idx in rawTokens.indices) {
      val current = rawTokens[idx]
      if (idx > 0) {
        val prev = rawTokens[idx - 1]
        val prevIsValue = prev.type == TokenType.NUMBER ||
          prev.type == TokenType.RPAREN ||
          prev.type == TokenType.PERCENT ||
          prev.type == TokenType.FACTORIAL ||
          (prev.type == TokenType.IDENTIFIER && (prev.raw == "pi" || prev.raw == "e"))
        val currStartsValue = current.type == TokenType.NUMBER ||
          current.type == TokenType.LPAREN ||
          current.type == TokenType.IDENTIFIER
        if (prevIsValue && currStartsValue) {
          result.add(CalcToken(TokenType.MULTIPLY, "*"))
        }
      }
      result.add(current)
    }
    return result
  }

  private class CalcEvalException(val localizedMessage: LocalizedText) : RuntimeException(localizedMessage.en)

  private inner class Parser(
    private val tokens: List<CalcToken>,
    private val angleUnit: AngleUnit,
  ) {
    private var pos = 0

    fun isAtEnd(): Boolean = pos >= tokens.size

    private fun peek(): CalcToken? = tokens.getOrNull(pos)

    private fun consume(): CalcToken = tokens[pos++]

    fun parseExpression(): BigDecimal {
      var left = parseTerm()
      while (true) {
        when (peek()?.type) {
          TokenType.PLUS -> {
            consume()
            left = left.add(parseTerm(), mathContext)
          }
          TokenType.MINUS -> {
            consume()
            left = left.subtract(parseTerm(), mathContext)
          }
          else -> return left
        }
      }
    }

    private fun parseTerm(): BigDecimal {
      var left = parseUnary()
      while (true) {
        when (peek()?.type) {
          TokenType.MULTIPLY -> {
            consume()
            left = left.multiply(parseUnary(), mathContext)
          }
          TokenType.DIVIDE -> {
            consume()
            val divisor = parseUnary()
            if (divisor.compareTo(BigDecimal.ZERO) == 0) {
              throw CalcEvalException(
                LocalizedText("تقسیم بر صفر مجاز نیست", "Division by zero is undefined"),
              )
            }
            left = left.divide(divisor, mathContext)
          }
          TokenType.MODULO -> {
            consume()
            val divisor = parseUnary()
            if (divisor.compareTo(BigDecimal.ZERO) == 0) {
              throw CalcEvalException(
                LocalizedText("باقیمانده بر صفر تعریف نشده است", "Modulo by zero is undefined"),
              )
            }
            left = left.remainder(divisor, mathContext)
          }
          else -> return left
        }
      }
    }

    private fun parseUnary(): BigDecimal {
      return when (peek()?.type) {
        TokenType.PLUS -> {
          consume()
          parseUnary()
        }
        TokenType.MINUS -> {
          consume()
          parseUnary().negate()
        }
        else -> parsePower()
      }
    }

    private fun parsePower(): BigDecimal {
      val base = parsePostfix()
      if (peek()?.type == TokenType.POWER) {
        consume()
        val exponent = parseUnary()
        return applyPower(base, exponent)
      }
      return base
    }

    private fun parsePostfix(): BigDecimal {
      var value = parsePrimary()
      while (true) {
        when (peek()?.type) {
          TokenType.PERCENT -> {
            consume()
            value = value.divide(BigDecimal("100"), mathContext)
          }
          TokenType.FACTORIAL -> {
            consume()
            value = applyFactorial(value)
          }
          else -> return value
        }
      }
    }

    private fun parsePrimary(): BigDecimal {
      val token = peek() ?: throw CalcEvalException(
        LocalizedText("عبارت ناقص است", "Expression is incomplete"),
      )
      return when (token.type) {
        TokenType.NUMBER -> {
          consume()
          BigDecimal(token.raw, mathContext)
        }
        TokenType.LPAREN -> {
          consume()
          if (peek()?.type == TokenType.RPAREN) {
            throw CalcEvalException(
              LocalizedText("پرانتز خالی مجاز نیست", "Empty parentheses"),
            )
          }
          val inner = parseExpression()
          if (peek()?.type != TokenType.RPAREN) {
            throw CalcEvalException(
              LocalizedText("پرانتز بسته نشده است", "Unmatched parenthesis"),
            )
          }
          consume()
          inner
        }
        TokenType.IDENTIFIER -> {
          consume()
          when (token.raw) {
            "pi" -> BigDecimal(Math.PI, mathContext)
            "e" -> BigDecimal(Math.E, mathContext)
            else -> {
              val arg = if (peek()?.type == TokenType.LPAREN) {
                consume()
                val v = parseExpression()
                if (peek()?.type != TokenType.RPAREN) {
                  throw CalcEvalException(
                    LocalizedText("پرانتز تابع بسته نشده است", "Unclosed function parenthesis"),
                  )
                }
                consume()
                v
              } else {
                parseUnary()
              }
              applyFunction(token.raw, arg)
            }
          }
        }
        else -> throw CalcEvalException(
          LocalizedText("خطای نحوی در '${token.raw}'", "Syntax error at '${token.raw}'"),
        )
      }
    }

    private fun applyPower(base: BigDecimal, exponent: BigDecimal): BigDecimal {
      // Exact BigDecimal path for small integer exponents
      val isIntegerExp = try {
        exponent.stripTrailingZeros().scale() <= 0
      } catch (_: Exception) {
        false
      }
      if (isIntegerExp) {
        val intExp = exponent.toIntOrNullCompat()
        if (intExp != null && intExp in -1000..1000) {
          if (base.compareTo(BigDecimal.ZERO) == 0 && intExp < 0) {
            throw CalcEvalException(
              LocalizedText("صفر به توان منفی تعریف نشده است", "Zero to negative power is undefined"),
            )
          }
          return base.pow(intExp, mathContext)
        }
      }
      val baseD = base.toDouble()
      val expD = exponent.toDouble()
      if (baseD < 0.0 && !isIntegerExp) {
        throw CalcEvalException(
          LocalizedText("توان کسری برای عدد منفی تعریف نشده است", "Fractional power of negative number is invalid"),
        )
      }
      val res = baseD.pow(expD)
      return safeDoubleToBigDecimal(res)
    }

    private fun applyFactorial(value: BigDecimal): BigDecimal {
      val stripped = value.stripTrailingZeros()
      if (stripped.scale() > 0 || value < BigDecimal.ZERO) {
        throw CalcEvalException(
          LocalizedText("فاکتوریل فقط برای اعداد صحیح نامنفی تعریف می‌شود", "Factorial requires a non-negative integer"),
        )
      }
      val n = stripped.toIntOrNullCompat()
        ?: throw CalcEvalException(
          LocalizedText("مقدار فاکتوریل بیش از حد بزرگ است", "Factorial input overflow"),
        )
      if (n > 170) {
        throw CalcEvalException(
          LocalizedText("حداکثر مقدار مجاز فاکتوریل ۱۷۰ است", "Maximum supported factorial is 170"),
        )
      }
      var acc = BigDecimal.ONE
      for (k in 2..n) {
        acc = acc.multiply(BigDecimal(k), mathContext)
      }
      return acc
    }

    private fun applyFunction(name: String, arg: BigDecimal): BigDecimal {
      val x = arg.toDouble()
      val resultDouble = when (name) {
        "sin" -> {
          val rad = toRadiansIfNeeded(x)
          snapTrigZero(sin(rad))
        }
        "cos" -> {
          val rad = toRadiansIfNeeded(x)
          snapTrigZero(cos(rad))
        }
        "tan" -> {
          val rad = toRadiansIfNeeded(x)
          val cosVal = cos(rad)
          if (abs(cosVal) < 1e-12) {
            throw CalcEvalException(
              LocalizedText("مقدار تانژانت در این زاویه تعریف نشده است", "Tangent is undefined at this angle"),
            )
          }
          snapTrigZero(tan(rad))
        }
        "asin" -> {
          if (x < -1.0 || x > 1.0) {
            throw CalcEvalException(
              LocalizedText("ورودی asin باید بین ۱- و ۱ باشد", "asin domain must be [-1, 1]"),
            )
          }
          fromRadiansIfNeeded(asin(x))
        }
        "acos" -> {
          if (x < -1.0 || x > 1.0) {
            throw CalcEvalException(
              LocalizedText("ورودی acos باید بین ۱- و ۱ باشد", "acos domain must be [-1, 1]"),
            )
          }
          fromRadiansIfNeeded(acos(x))
        }
        "atan" -> fromRadiansIfNeeded(atan(x))
        "sinh" -> sinh(x)
        "cosh" -> cosh(x)
        "tanh" -> tanh(x)
        "log", "log10" -> {
          if (x <= 0.0) {
            throw CalcEvalException(
              LocalizedText("ورودی لگاریتم باید بزرگ‌تر از صفر باشد", "Logarithm domain must be > 0"),
            )
          }
          log10(x)
        }
        "ln" -> {
          if (x <= 0.0) {
            throw CalcEvalException(
              LocalizedText("ورودی ln باید بزرگ‌تر از صفر باشد", "Natural log domain must be > 0"),
            )
          }
          ln(x)
        }
        "sqrt" -> {
          if (x < 0.0) {
            throw CalcEvalException(
              LocalizedText("ریشه دوم عدد منفی در اعداد حقیقی تعریف نشده است", "Square root of negative number is invalid"),
            )
          }
          sqrt(x)
        }
        "cbrt" -> cbrt(x)
        "abs" -> return arg.abs()
        "fact", "factorial" -> return applyFactorial(arg)
        else -> throw CalcEvalException(
          LocalizedText("تابع ناشناخته: $name", "Unknown function: $name"),
        )
      }
      return safeDoubleToBigDecimal(resultDouble)
    }

    private fun toRadiansIfNeeded(value: Double): Double =
      if (angleUnit == AngleUnit.DEG) Math.toRadians(value) else value

    private fun fromRadiansIfNeeded(rad: Double): Double =
      if (angleUnit == AngleUnit.DEG) Math.toDegrees(rad) else rad

    private fun snapTrigZero(value: Double): Double =
      if (abs(value) < 1e-12) 0.0 else value

    private fun safeDoubleToBigDecimal(value: Double): BigDecimal {
      if (value.isNaN() || value.isInfinite()) {
        throw CalcEvalException(
          LocalizedText("نتیجه خارج از محدوده مجاز محاسباتی است", "Result is out of numeric bounds"),
        )
      }
      return BigDecimal(value, mathContext)
    }

    private fun BigDecimal.toIntOrNullCompat(): Int? =
      try {
        this.intValueExact()
      } catch (_: ArithmeticException) {
        null
      }
  }
}

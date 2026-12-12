package red.line.studentsuite.core.export.xlsx

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt
import red.line.studentsuite.core.export.domain.SpreadsheetCellDataType
import red.line.studentsuite.core.export.domain.SpreadsheetCellExport
import red.line.studentsuite.core.export.domain.SpreadsheetSheetExport

data class FormulaEvaluationResult(
  val numericValue: Double? = null,
  val textValue: String = "",
  val booleanValue: Boolean? = null,
  val errorCode: String? = null,
) {
  val isError: Boolean get() = errorCode != null
  val displayText: String
    get() = when {
      errorCode != null -> errorCode
      booleanValue != null -> if (booleanValue) "TRUE" else "FALSE"
      numericValue != null -> formatDisplayNumber(numericValue)
      else -> textValue
    }

  companion object {
    fun formatDisplayNumber(value: Double): String {
      if (!value.isFinite()) return "#NUM!"
      val roundedLong = value.toLong()
      return if (abs(value - roundedLong.toDouble()) < 1e-9 && abs(value) < 1e14) {
        roundedLong.toString()
      } else {
        "%.4f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')
      }
    }
  }
}

data class EvalCellInput(
  val row: Int,
  val col: Int,
  val dataType: SpreadsheetCellDataType,
  val rawInput: String,
  val formulaExpression: String? = null,
)

data class EvalSheetInput(
  val name: String,
  val cells: List<EvalCellInput>,
)

class SpreadsheetFormulaEvaluator {

  fun evaluateSheet(cells: List<EvalCellInput>): Map<Pair<Int, Int>, FormulaEvaluationResult> =
    evaluateWorkbook(listOf(EvalSheetInput(name = "Sheet1", cells = cells)), targetSheetIndex = 0)

  fun evaluateExportSheet(sheet: SpreadsheetSheetExport): Map<Pair<Int, Int>, FormulaEvaluationResult> =
    evaluateWorkbookSheets(listOf(sheet), targetSheetIndex = 0)

  fun evaluateWorkbook(
    sheets: List<EvalSheetInput>,
    targetSheetIndex: Int,
  ): Map<Pair<Int, Int>, FormulaEvaluationResult> {
    if (targetSheetIndex !in sheets.indices) return emptyMap()
    val grids = sheets.map { s -> s.cells.associateBy { it.row to it.col } }
    val sheetIndexByName = LinkedHashMap<String, Int>(sheets.size * 2)
    sheets.forEachIndexed { idx, s ->
      val rawKey = normalizeDigits(s.name).trim().lowercase()
      if (rawKey.isNotEmpty()) sheetIndexByName.putIfAbsent(rawKey, idx)
      val sanitizedKey = normalizeDigits(s.name)
        .replace(Regex("""[\\/?*\[\]:]"""), " ")
        .trim()
        .take(28)
        .lowercase()
      if (sanitizedKey.isNotEmpty()) sheetIndexByName.putIfAbsent(sanitizedKey, idx)
    }
    val memo = HashMap<Triple<Int, Int, Int>, FormulaEvaluationResult>(
      sheets[targetSheetIndex].cells.size * 2 + 1,
    )
    val visiting = HashSet<Triple<Int, Int, Int>>()
    for (cell in sheets[targetSheetIndex].cells) {
      evalCell(targetSheetIndex, cell.row, cell.col, grids, sheetIndexByName, memo, visiting)
    }
    val result = HashMap<Pair<Int, Int>, FormulaEvaluationResult>(sheets[targetSheetIndex].cells.size * 2 + 1)
    for ((k, v) in memo) {
      if (k.first == targetSheetIndex) {
        result[k.second to k.third] = v
      }
    }
    return result
  }

  fun evaluateWorkbookSheets(
    sheets: List<SpreadsheetSheetExport>,
    targetSheetIndex: Int,
  ): Map<Pair<Int, Int>, FormulaEvaluationResult> {
    val inputs = sheets.map { sheet ->
      EvalSheetInput(
        name = sheet.name,
        cells = sheet.cells.map { c ->
          EvalCellInput(
            row = c.row,
            col = c.col,
            dataType = c.dataType,
            rawInput = c.rawInput,
            formulaExpression = c.formulaExpression,
          )
        },
      )
    }
    return evaluateWorkbook(inputs, targetSheetIndex)
  }

  fun evaluateSingleExpression(
    expression: String,
    grid: Map<Pair<Int, Int>, EvalCellInput>,
  ): FormulaEvaluationResult {
    val memo = HashMap<Triple<Int, Int, Int>, FormulaEvaluationResult>()
    val visiting = HashSet<Triple<Int, Int, Int>>()
    val cleaned = expression.trim().removePrefix("=")
    return evalExpression(cleaned, 0, listOf(grid), emptyMap(), memo, visiting)
  }

  private fun evalCell(
    sheetIndex: Int,
    row: Int,
    col: Int,
    grids: List<Map<Pair<Int, Int>, EvalCellInput>>,
    sheetIndexByName: Map<String, Int>,
    memo: MutableMap<Triple<Int, Int, Int>, FormulaEvaluationResult>,
    visiting: MutableSet<Triple<Int, Int, Int>>,
  ): FormulaEvaluationResult {
    if (sheetIndex !in grids.indices) return FormulaEvaluationResult(errorCode = "#REF!")
    val key = Triple(sheetIndex, row, col)
    memo[key]?.let { return it }
    if (!visiting.add(key)) {
      return FormulaEvaluationResult(errorCode = "#REF!")
    }
    val cell = grids[sheetIndex][row to col]
    val result = if (cell == null) {
      FormulaEvaluationResult(numericValue = null, textValue = "")
    } else {
      val exprCandidate = cell.formulaExpression?.takeIf { it.isNotBlank() }
        ?: cell.rawInput.takeIf { it.trimStart().startsWith("=") }
      if (exprCandidate != null) {
        evalExpression(
          expr = exprCandidate.trim().removePrefix("="),
          currentSheetIndex = sheetIndex,
          grids = grids,
          sheetIndexByName = sheetIndexByName,
          memo = memo,
          visiting = visiting,
        )
      } else {
        parseLiteralCell(cell)
      }
    }
    visiting.remove(key)
    memo[key] = result
    return result
  }

  private fun parseLiteralCell(cell: EvalCellInput): FormulaEvaluationResult {
    val normalized = normalizeDigits(cell.rawInput.trim())
    if (normalized.isEmpty()) return FormulaEvaluationResult(textValue = "")
    if (cell.dataType == SpreadsheetCellDataType.PERCENT && normalized.endsWith("%")) {
      val num = normalized.dropLast(1).replace(",", "").toDoubleOrNull()
      if (num != null) return FormulaEvaluationResult(numericValue = num / 100.0, textValue = normalized)
    }
    val num = normalized.replace(",", "").toDoubleOrNull()
    return when {
      cell.dataType == SpreadsheetCellDataType.TEXT || cell.dataType == SpreadsheetCellDataType.DATE ->
        FormulaEvaluationResult(numericValue = num, textValue = cell.rawInput)
      num != null -> FormulaEvaluationResult(numericValue = num, textValue = cell.rawInput)
      normalized.equals("TRUE", ignoreCase = true) ->
        FormulaEvaluationResult(numericValue = 1.0, textValue = "TRUE", booleanValue = true)
      normalized.equals("FALSE", ignoreCase = true) ->
        FormulaEvaluationResult(numericValue = 0.0, textValue = "FALSE", booleanValue = false)
      else -> FormulaEvaluationResult(textValue = cell.rawInput)
    }
  }

  private fun evalExpression(
    expr: String,
    currentSheetIndex: Int,
    grids: List<Map<Pair<Int, Int>, EvalCellInput>>,
    sheetIndexByName: Map<String, Int>,
    memo: MutableMap<Triple<Int, Int, Int>, FormulaEvaluationResult>,
    visiting: MutableSet<Triple<Int, Int, Int>>,
  ): FormulaEvaluationResult {
    if (expr.isBlank()) return FormulaEvaluationResult(textValue = "")
    return try {
      val tokens = tokenize(expr)
      val parser = Parser(tokens, currentSheetIndex, grids, sheetIndexByName, memo, visiting)
      val res = parser.parseComparison()
      if (!parser.isAtEnd()) FormulaEvaluationResult(errorCode = "#ERROR!") else res
    } catch (ex: FormulaException) {
      FormulaEvaluationResult(errorCode = ex.code)
    } catch (_: Throwable) {
      FormulaEvaluationResult(errorCode = "#ERROR!")
    }
  }

  private sealed interface Token {
    data class NumberTok(val value: Double) : Token
    data class StringTok(val value: String) : Token
    data class IdentTok(val raw: String) : Token
    data class SheetPrefixTok(val sheetName: String) : Token
    data class OpTok(val op: String) : Token
    data object LParen : Token
    data object RParen : Token
    data object Comma : Token
    data object Colon : Token
  }

  private class FormulaException(val code: String) : RuntimeException(code)

  private fun tokenize(raw: String): List<Token> {
    val s = normalizeDigits(raw)
    val tokens = mutableListOf<Token>()
    var i = 0
    while (i < s.length) {
      val ch = s[i]
      when {
        ch.isWhitespace() -> i++
        ch == '(' -> {
          tokens.add(Token.LParen); i++
        }
        ch == ')' -> {
          tokens.add(Token.RParen); i++
        }
        ch == ',' || ch == ';' -> {
          tokens.add(Token.Comma); i++
        }
        ch == ':' -> {
          tokens.add(Token.Colon); i++
        }
        ch == '"' -> {
          val sb = StringBuilder()
          i++
          while (i < s.length) {
            if (s[i] == '"') {
              if (i + 1 < s.length && s[i + 1] == '"') {
                sb.append('"')
                i += 2
              } else {
                i++
                break
              }
            } else {
              sb.append(s[i])
              i++
            }
          }
          tokens.add(Token.StringTok(sb.toString()))
        }
        ch == '\'' -> {
          val sb = StringBuilder()
          i++
          var closed = false
          while (i < s.length) {
            if (s[i] == '\'') {
              if (i + 1 < s.length && s[i + 1] == '\'') {
                sb.append('\'')
                i += 2
              } else {
                i++
                closed = true
                break
              }
            } else {
              sb.append(s[i])
              i++
            }
          }
          if (!closed || s.getOrNull(i) != '!') throw FormulaException("#NAME?")
          i++ // consume '!'
          tokens.add(Token.SheetPrefixTok(sb.toString()))
        }
        ch in charArrayOf('+', '-', '*', '/', '^') -> {
          tokens.add(Token.OpTok(ch.toString())); i++
        }
        ch == '<' || ch == '>' || ch == '=' || ch == '!' -> {
          val two = if (i + 1 < s.length) s.substring(i, i + 2) else ""
          if (two == "<=" || two == ">=" || two == "<>" || two == "!=" || two == "==") {
            tokens.add(Token.OpTok(two))
            i += 2
          } else {
            tokens.add(Token.OpTok(ch.toString()))
            i++
          }
        }
        ch.isDigit() || (ch == '.' && i + 1 < s.length && s[i + 1].isDigit()) -> {
          val start = i
          var dotCount = 0
          while (i < s.length && (s[i].isDigit() || s[i] == '.')) {
            if (s[i] == '.') {
              dotCount++
              if (dotCount > 1) break
            }
            i++
          }
          val num = s.substring(start, i).toDoubleOrNull() ?: throw FormulaException("#VALUE!")
          tokens.add(Token.NumberTok(num))
        }
        ch.isLetter() || ch == '$' || ch == '_' -> {
          val start = i
          while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '$' || s[i] == '_')) {
            i++
          }
          val ident = s.substring(start, i)
          if (i < s.length && s[i] == '!' && s.getOrNull(i + 1) != '=') {
            i++ // consume '!'
            tokens.add(Token.SheetPrefixTok(ident))
          } else {
            tokens.add(Token.IdentTok(ident))
          }
        }
        else -> throw FormulaException("#ERROR!")
      }
    }
    return tokens
  }

  private inner class Parser(
    private val tokens: List<Token>,
    private val currentSheetIndex: Int,
    private val grids: List<Map<Pair<Int, Int>, EvalCellInput>>,
    private val sheetIndexByName: Map<String, Int>,
    private val memo: MutableMap<Triple<Int, Int, Int>, FormulaEvaluationResult>,
    private val visiting: MutableSet<Triple<Int, Int, Int>>,
  ) {
    private var pos = 0

    fun isAtEnd(): Boolean = pos >= tokens.size
    private fun peek(): Token? = tokens.getOrNull(pos)
    private fun consume(): Token = tokens[pos++]
    private fun resolveSheetIndex(sheetName: String): Int =
      sheetIndexByName[normalizeDigits(sheetName).trim().lowercase()] ?: throw FormulaException("#REF!")

    fun parseComparison(): FormulaEvaluationResult {
      var left = parseAddSub()
      while (true) {
        val tok = peek()
        if (tok is Token.OpTok && tok.op in setOf("=", "==", "<>", "!=", "<", "<=", ">", ">=")) {
          consume()
          val right = parseAddSub()
          if (left.isError) return left
          if (right.isError) return right
          val cmp = compareValues(left, right)
          val flag = when (tok.op) {
            "=", "==" -> cmp == 0
            "<>", "!=" -> cmp != 0
            "<" -> cmp < 0
            "<=" -> cmp <= 0
            ">" -> cmp > 0
            ">=" -> cmp >= 0
            else -> false
          }
          left = FormulaEvaluationResult(
            numericValue = if (flag) 1.0 else 0.0,
            textValue = if (flag) "TRUE" else "FALSE",
            booleanValue = flag,
          )
        } else {
          break
        }
      }
      return left
    }

    private fun parseAddSub(): FormulaEvaluationResult {
      var left = parseMulDiv()
      while (true) {
        val tok = peek()
        if (tok is Token.OpTok && (tok.op == "+" || tok.op == "-")) {
          consume()
          val right = parseMulDiv()
          if (left.isError) return left
          if (right.isError) return right
          val a = asNumberOrZeroIfEmpty(left)
          val b = asNumberOrZeroIfEmpty(right)
          left = FormulaEvaluationResult(numericValue = if (tok.op == "+") a + b else a - b)
        } else {
          break
        }
      }
      return left
    }

    private fun parseMulDiv(): FormulaEvaluationResult {
      var left = parsePower()
      while (true) {
        val tok = peek()
        if (tok is Token.OpTok && (tok.op == "*" || tok.op == "/")) {
          consume()
          val right = parsePower()
          if (left.isError) return left
          if (right.isError) return right
          val a = asNumberOrZeroIfEmpty(left)
          val b = asNumberOrZeroIfEmpty(right)
          if (tok.op == "/" && abs(b) < 1e-12) {
            return FormulaEvaluationResult(errorCode = "#DIV/0!")
          }
          left = FormulaEvaluationResult(numericValue = if (tok.op == "*") a * b else a / b)
        } else {
          break
        }
      }
      return left
    }

    private fun parsePower(): FormulaEvaluationResult {
      val base = parseUnary()
      val tok = peek()
      return if (tok is Token.OpTok && tok.op == "^") {
        consume()
        val exp = parsePower()
        if (base.isError) return base
        if (exp.isError) return exp
        val res = asNumberOrZeroIfEmpty(base).pow(asNumberOrZeroIfEmpty(exp))
        if (!res.isFinite()) FormulaEvaluationResult(errorCode = "#NUM!")
        else FormulaEvaluationResult(numericValue = res)
      } else {
        base
      }
    }

    private fun parseUnary(): FormulaEvaluationResult {
      val tok = peek()
      if (tok is Token.OpTok && (tok.op == "-" || tok.op == "+")) {
        consume()
        val inner = parseUnary()
        if (inner.isError) return inner
        val n = asNumberOrZeroIfEmpty(inner)
        return FormulaEvaluationResult(numericValue = if (tok.op == "-") -n else n)
      }
      return parsePrimary()
    }

    private fun parsePrimary(): FormulaEvaluationResult {
      val tok = peek() ?: throw FormulaException("#ERROR!")
      return when (tok) {
        is Token.NumberTok -> {
          consume()
          FormulaEvaluationResult(numericValue = tok.value)
        }
        is Token.StringTok -> {
          consume()
          FormulaEvaluationResult(textValue = tok.value)
        }
        is Token.LParen -> {
          consume()
          val inner = parseComparison()
          if (peek() !is Token.RParen) throw FormulaException("#ERROR!")
          consume()
          inner
        }
        is Token.SheetPrefixTok -> {
          consume()
          val targetSheet = resolveSheetIndex(tok.sheetName)
          val refTok = peek() as? Token.IdentTok ?: throw FormulaException("#REF!")
          consume()
          val ref = parseCellRef(refTok.raw) ?: throw FormulaException("#REF!")
          evalCell(targetSheet, ref.first, ref.second, grids, sheetIndexByName, memo, visiting)
        }
        is Token.IdentTok -> {
          consume()
          if (peek() is Token.LParen) {
            parseFunctionCall(tok.raw.uppercase())
          } else if (tok.raw.equals("TRUE", ignoreCase = true)) {
            FormulaEvaluationResult(numericValue = 1.0, textValue = "TRUE", booleanValue = true)
          } else if (tok.raw.equals("FALSE", ignoreCase = true)) {
            FormulaEvaluationResult(numericValue = 0.0, textValue = "FALSE", booleanValue = false)
          } else {
            val ref = parseCellRef(tok.raw) ?: throw FormulaException("#NAME?")
            evalCell(currentSheetIndex, ref.first, ref.second, grids, sheetIndexByName, memo, visiting)
          }
        }
        else -> throw FormulaException("#ERROR!")
      }
    }

    private fun parseFunctionCall(fnName: String): FormulaEvaluationResult {
      consume() // '('
      val args = mutableListOf<List<FormulaEvaluationResult>>()
      if (peek() !is Token.RParen) {
        while (true) {
          args.add(parseFunctionArg())
          if (peek() is Token.Comma) {
            consume()
          } else {
            break
          }
        }
      }
      if (peek() !is Token.RParen) throw FormulaException("#ERROR!")
      consume() // ')'

      return evaluateFunction(fnName, args)
    }

    private fun parseFunctionArg(): List<FormulaEvaluationResult> {
      val t0 = peek()
      val t1 = tokens.getOrNull(pos + 1)
      val t2 = tokens.getOrNull(pos + 2)
      val t3 = tokens.getOrNull(pos + 3)
      val t4 = tokens.getOrNull(pos + 4)
      val t5 = tokens.getOrNull(pos + 5)
      if (t0 is Token.SheetPrefixTok && t1 is Token.IdentTok && t2 is Token.Colon && t3 is Token.IdentTok) {
        if (t4 == null || t4 is Token.Comma || t4 is Token.RParen) {
          val targetSheet = resolveSheetIndex(t0.sheetName)
          val start = parseCellRef(t1.raw) ?: throw FormulaException("#REF!")
          val end = parseCellRef(t3.raw) ?: throw FormulaException("#REF!")
          pos += 4
          return expandRange(targetSheet, start, end)
        }
      }
      if (
        t0 is Token.SheetPrefixTok &&
        t1 is Token.IdentTok &&
        t2 is Token.Colon &&
        t3 is Token.SheetPrefixTok &&
        t4 is Token.IdentTok
      ) {
        if (t5 == null || t5 is Token.Comma || t5 is Token.RParen) {
          val s1 = resolveSheetIndex(t0.sheetName)
          val s2 = resolveSheetIndex(t3.sheetName)
          if (s1 != s2) throw FormulaException("#REF!")
          val start = parseCellRef(t1.raw) ?: throw FormulaException("#REF!")
          val end = parseCellRef(t4.raw) ?: throw FormulaException("#REF!")
          pos += 5
          return expandRange(s1, start, end)
        }
      }
      if (t0 is Token.IdentTok && t1 is Token.Colon && t2 is Token.IdentTok) {
        if (t3 == null || t3 is Token.Comma || t3 is Token.RParen) {
          val start = parseCellRef(t0.raw) ?: throw FormulaException("#REF!")
          val end = parseCellRef(t2.raw) ?: throw FormulaException("#REF!")
          pos += 3
          return expandRange(currentSheetIndex, start, end)
        }
      }
      return listOf(parseComparison())
    }

    private fun expandRange(
      sheetIndex: Int,
      start: Pair<Int, Int>,
      end: Pair<Int, Int>,
    ): List<FormulaEvaluationResult> {
      val r1 = minOf(start.first, end.first)
      val r2 = maxOf(start.first, end.first)
      val c1 = minOf(start.second, end.second)
      val c2 = maxOf(start.second, end.second)
      val cellCount = (r2 - r1 + 1).toLong() * (c2 - c1 + 1).toLong()
      if (cellCount > 50_000L) throw FormulaException("#REF!")
      val list = ArrayList<FormulaEvaluationResult>(cellCount.toInt())
      for (r in r1..r2) {
        for (c in c1..c2) {
          list.add(evalCell(sheetIndex, r, c, grids, sheetIndexByName, memo, visiting))
        }
      }
      return list
    }

    private fun evaluateFunction(
      name: String,
      args: List<List<FormulaEvaluationResult>>,
    ): FormulaEvaluationResult {
      val flat = args.flatten()
      flat.firstOrNull { it.isError }?.let { err ->
        if (name != "IF" && name != "IFERROR") return err
      }

      return when (name) {
        "SUM" -> {
          val nums = flat.mapNotNull { it.numericValue }
          FormulaEvaluationResult(numericValue = nums.sum())
        }
        "AVERAGE", "AVG" -> {
          val nums = flat.mapNotNull { it.numericValue }
          if (nums.isEmpty()) FormulaEvaluationResult(errorCode = "#DIV/0!")
          else FormulaEvaluationResult(numericValue = nums.sum() / nums.size)
        }
        "MIN" -> {
          val nums = flat.mapNotNull { it.numericValue }
          FormulaEvaluationResult(numericValue = nums.minOrNull() ?: 0.0)
        }
        "MAX" -> {
          val nums = flat.mapNotNull { it.numericValue }
          FormulaEvaluationResult(numericValue = nums.maxOrNull() ?: 0.0)
        }
        "COUNT" -> {
          val count = flat.count { it.numericValue != null && !it.isError }
          FormulaEvaluationResult(numericValue = count.toDouble())
        }
        "COUNTA" -> {
          val count = flat.count { it.numericValue != null || it.textValue.isNotBlank() || it.isError }
          FormulaEvaluationResult(numericValue = count.toDouble())
        }
        "PRODUCT" -> {
          val nums = flat.mapNotNull { it.numericValue }
          if (nums.isEmpty()) FormulaEvaluationResult(numericValue = 0.0)
          else FormulaEvaluationResult(numericValue = nums.fold(1.0) { acc, v -> acc * v })
        }
        "MEDIAN" -> {
          val nums = flat.mapNotNull { it.numericValue }.sorted()
          if (nums.isEmpty()) FormulaEvaluationResult(errorCode = "#NUM!")
          else {
            val mid = nums.size / 2
            val median = if (nums.size % 2 == 1) nums[mid] else (nums[mid - 1] + nums[mid]) / 2.0
            FormulaEvaluationResult(numericValue = median)
          }
        }
        "ABS" -> {
          val arg = args.getOrNull(0)?.firstOrNull() ?: throw FormulaException("#VALUE!")
          FormulaEvaluationResult(numericValue = abs(asNumberOrZeroIfEmpty(arg)))
        }
        "SQRT" -> {
          val arg = args.getOrNull(0)?.firstOrNull() ?: throw FormulaException("#VALUE!")
          val v = asNumberOrZeroIfEmpty(arg)
          if (v < 0.0) FormulaEvaluationResult(errorCode = "#NUM!")
          else FormulaEvaluationResult(numericValue = sqrt(v))
        }
        "POWER", "POW" -> {
          val base = args.getOrNull(0)?.firstOrNull() ?: throw FormulaException("#VALUE!")
          val exp = args.getOrNull(1)?.firstOrNull() ?: throw FormulaException("#VALUE!")
          val v = asNumberOrZeroIfEmpty(base).pow(asNumberOrZeroIfEmpty(exp))
          if (!v.isFinite()) FormulaEvaluationResult(errorCode = "#NUM!")
          else FormulaEvaluationResult(numericValue = v)
        }
        "ROUND" -> {
          val valueArg = args.getOrNull(0)?.firstOrNull() ?: throw FormulaException("#VALUE!")
          val digitsArg = args.getOrNull(1)?.firstOrNull()
          val digits = digitsArg?.let { asNumberOrZeroIfEmpty(it).toInt() } ?: 0
          val v = asNumberOrZeroIfEmpty(valueArg)
          val factor = 10.0.pow(digits.coerceIn(-10, 10))
          FormulaEvaluationResult(numericValue = round(v * factor) / factor)
        }
        "IF" -> {
          if (args.size < 2) throw FormulaException("#VALUE!")
          val cond = args[0].firstOrNull() ?: FormulaEvaluationResult(numericValue = 0.0)
          if (cond.isError) return cond
          val isTrue = when {
            cond.booleanValue != null -> cond.booleanValue
            cond.numericValue != null -> abs(cond.numericValue) > 1e-12
            else -> cond.textValue.equals("TRUE", ignoreCase = true)
          }
          if (isTrue) {
            args[1].firstOrNull() ?: FormulaEvaluationResult(textValue = "")
          } else {
            args.getOrNull(2)?.firstOrNull() ?: FormulaEvaluationResult(booleanValue = false, numericValue = 0.0, textValue = "FALSE")
          }
        }
        "IFERROR" -> {
          val first = args.getOrNull(0)?.firstOrNull() ?: FormulaEvaluationResult(textValue = "")
          if (first.isError) args.getOrNull(1)?.firstOrNull() ?: FormulaEvaluationResult(textValue = "")
          else first
        }
        "COUNTIF" -> {
          if (args.size < 2) throw FormulaException("#VALUE!")
          val range = args[0]
          val criteria = args[1].firstOrNull() ?: FormulaEvaluationResult(textValue = "")
          val matched = range.count { matchesCriteria(it, criteria) }
          FormulaEvaluationResult(numericValue = matched.toDouble())
        }
        "SUMIF" -> {
          if (args.size < 2) throw FormulaException("#VALUE!")
          val range = args[0]
          val criteria = args[1].firstOrNull() ?: FormulaEvaluationResult(textValue = "")
          val sumRange = args.getOrNull(2) ?: range
          var sum = 0.0
          for (i in range.indices) {
            if (matchesCriteria(range[i], criteria)) {
              val target = sumRange.getOrNull(i)
              sum += target?.numericValue ?: 0.0
            }
          }
          FormulaEvaluationResult(numericValue = sum)
        }
        "AND" -> {
          val allTrue = flat.all { it.booleanValue == true || (it.numericValue != null && abs(it.numericValue) > 1e-12) }
          FormulaEvaluationResult(booleanValue = allTrue, numericValue = if (allTrue) 1.0 else 0.0, textValue = if (allTrue) "TRUE" else "FALSE")
        }
        "OR" -> {
          val anyTrue = flat.any { it.booleanValue == true || (it.numericValue != null && abs(it.numericValue) > 1e-12) }
          FormulaEvaluationResult(booleanValue = anyTrue, numericValue = if (anyTrue) 1.0 else 0.0, textValue = if (anyTrue) "TRUE" else "FALSE")
        }
        "NOT" -> {
          val first = args.getOrNull(0)?.firstOrNull() ?: throw FormulaException("#VALUE!")
          val b = first.booleanValue ?: ((first.numericValue ?: 0.0) != 0.0)
          val inv = !b
          FormulaEvaluationResult(booleanValue = inv, numericValue = if (inv) 1.0 else 0.0, textValue = if (inv) "TRUE" else "FALSE")
        }
        else -> FormulaEvaluationResult(errorCode = "#NAME?")
      }
    }

    private fun matchesCriteria(
      cell: FormulaEvaluationResult,
      criteria: FormulaEvaluationResult,
    ): Boolean {
      if (criteria.numericValue != null && criteria.textValue.isBlank()) {
        return cell.numericValue != null && abs(cell.numericValue - criteria.numericValue) < 1e-9
      }
      val critText = normalizeDigits(criteria.displayText.trim())
      val operators = listOf(">=", "<=", "<>", "!=", ">", "<", "=")
      for (op in operators) {
        if (critText.startsWith(op)) {
          val rhsStr = critText.removePrefix(op).trim()
          val rhsNum = rhsStr.toDoubleOrNull()
          if (rhsNum != null && cell.numericValue != null) {
            return when (op) {
              ">=" -> cell.numericValue >= rhsNum
              "<=" -> cell.numericValue <= rhsNum
              ">", ">" -> cell.numericValue > rhsNum
              "<" -> cell.numericValue < rhsNum
              "<>" , "!=" -> abs(cell.numericValue - rhsNum) > 1e-9
              "=" -> abs(cell.numericValue - rhsNum) < 1e-9
              else -> false
            }
          }
          val cellStr = cell.displayText
          return when (op) {
            "=" -> cellStr.equals(rhsStr, ignoreCase = true)
            "<>", "!=" -> !cellStr.equals(rhsStr, ignoreCase = true)
            else -> false
          }
        }
      }
      val critNum = critText.toDoubleOrNull()
      if (critNum != null && cell.numericValue != null) {
        return abs(cell.numericValue - critNum) < 1e-9
      }
      return cell.displayText.equals(critText, ignoreCase = true)
    }

    private fun asNumberOrZeroIfEmpty(res: FormulaEvaluationResult): Double {
      if (res.numericValue != null) return res.numericValue
      if (res.textValue.isBlank()) return 0.0
      return normalizeDigits(res.textValue).replace(",", "").toDoubleOrNull()
        ?: throw FormulaException("#VALUE!")
    }

    private fun compareValues(a: FormulaEvaluationResult, b: FormulaEvaluationResult): Int {
      val na = a.numericValue
      val nb = b.numericValue
      if (na != null && nb != null) return na.compareTo(nb)
      return a.displayText.compareTo(b.displayText, ignoreCase = true)
    }
  }

  companion object {
    private val CELL_REF_REGEX = Regex("""^(\$?)([A-Za-z]{1,3})(\$?)([1-9][0-9]{0,5})$""")

    fun parseCellRef(raw: String): Pair<Int, Int>? {
      val match = CELL_REF_REGEX.matchEntire(raw.trim()) ?: return null
      val colName = match.groupValues[2].uppercase()
      val rowNum = match.groupValues[4].toIntOrNull() ?: return null
      var col = 0
      for (ch in colName) {
        col = col * 26 + (ch - 'A' + 1)
      }
      return (rowNum - 1) to (col - 1)
    }

    fun formatCellRef(row: Int, col: Int): String = "${colIndexToName(col)}${row + 1}"

    fun colIndexToName(colIndex: Int): String {
      var n = colIndex + 1
      val sb = StringBuilder()
      while (n > 0) {
        val rem = (n - 1) % 26
        sb.append(('A'.code + rem).toChar())
        n = (n - 1) / 26
      }
      return sb.reverse().toString()
    }

    fun normalizeDigits(input: String): String = buildString(input.length) {
      for (ch in input) {
        when (ch) {
          in '\u06F0'..'\u06F9' -> append(('0'.code + (ch.code - 0x06F0)).toChar())
          in '\u0660'..'\u0669' -> append(('0'.code + (ch.code - 0x0660)).toChar())
          '٫' -> append('.')
          '٬' -> append(',')
          else -> append(ch)
        }
      }
    }

    fun shiftFormulaReferences(
      formula: String,
      deltaRow: Int,
      deltaCol: Int,
      fromRow: Int = 0,
      fromCol: Int = 0,
    ): String {
      if (!formula.trimStart().startsWith("=")) return formula
      val sb = StringBuilder(formula.length)
      var i = 0
      while (i < formula.length) {
        val ch = formula[i]
        when {
          ch == '"' -> {
            sb.append('"')
            i++
            while (i < formula.length) {
              val c = formula[i]
              sb.append(c)
              i++
              if (c == '"') {
                if (i < formula.length && formula[i] == '"') {
                  sb.append('"')
                  i++
                } else {
                  break
                }
              }
            }
          }
          ch == '\'' -> {
            sb.append('\'')
            i++
            while (i < formula.length) {
              val c = formula[i]
              sb.append(c)
              i++
              if (c == '\'') {
                if (i < formula.length && formula[i] == '\'') {
                  sb.append('\'')
                  i++
                } else {
                  break
                }
              }
            }
            if (i < formula.length && formula[i] == '!') {
              sb.append('!')
              i++
              i = copyExternalRangeIfPresent(formula, i, sb)
            }
          }
          ch.isLetter() || ch == '$' || ch == '_' -> {
            val start = i
            while (i < formula.length && (formula[i].isLetterOrDigit() || formula[i] == '$' || formula[i] == '_')) {
              i++
            }
            val token = formula.substring(start, i)
            if (i < formula.length && formula[i] == '!' && formula.getOrNull(i + 1) != '=') {
              sb.append(token).append('!')
              i++
              i = copyExternalRangeIfPresent(formula, i, sb)
            } else if (i < formula.length && formula[i] == '(') {
              // Function name (e.g., LOG10(...)) — preserve untouched
              sb.append(token)
            } else {
              val match = CELL_REF_REGEX.matchEntire(token)
              if (match != null) {
                val absCol = match.groupValues[1].isNotEmpty()
                val colName = match.groupValues[2]
                val absRow = match.groupValues[3].isNotEmpty()
                val rowNum = match.groupValues[4].toIntOrNull()
                val parsed = if (rowNum != null) parseCellRef("$colName$rowNum") else null
                if (parsed != null) {
                  val origRow = parsed.first
                  val origCol = parsed.second
                  val newCol = if (!absCol && origCol >= fromCol) (origCol + deltaCol).coerceAtLeast(0) else origCol
                  val newRow = if (!absRow && origRow >= fromRow) (origRow + deltaRow).coerceAtLeast(0) else origRow
                  val prefixC = if (absCol) "$" else ""
                  val prefixR = if (absRow) "$" else ""
                  sb.append("$prefixC${colIndexToName(newCol)}$prefixR${newRow + 1}")
                } else {
                  sb.append(token)
                }
              } else {
                sb.append(token)
              }
            }
          }
          else -> {
            sb.append(ch)
            i++
          }
        }
      }
      return sb.toString()
    }

    private fun copyExternalRangeIfPresent(formula: String, startIndex: Int, sb: StringBuilder): Int {
      var i = startIndex
      val ref1Start = i
      while (i < formula.length && (formula[i].isLetterOrDigit() || formula[i] == '$')) {
        i++
      }
      val ref1 = formula.substring(ref1Start, i)
      if (!CELL_REF_REGEX.matches(ref1)) {
        sb.append(ref1)
        return i
      }
      sb.append(ref1)
      if (i < formula.length && formula[i] == ':') {
        val afterColonStart = i + 1
        var j = afterColonStart
        while (j < formula.length && (formula[j].isLetterOrDigit() || formula[j] == '$')) {
          j++
        }
        val ref2 = formula.substring(afterColonStart, j)
        if (CELL_REF_REGEX.matches(ref2)) {
          sb.append(':').append(ref2)
          return j
        }
      }
      return i
    }
  }
}

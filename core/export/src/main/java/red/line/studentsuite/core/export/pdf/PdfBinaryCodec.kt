package red.line.studentsuite.core.export.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater

class EncryptedPdfException(message: String = "Encrypted PDF is not supported") : Exception(message)

class CorruptedPdfException(message: String = "Invalid or corrupted PDF file") : Exception(message)

data class PdfPageSummary(
  val pageIndex: Int,
  val objectNumber: Int,
  val widthPt: Float,
  val heightPt: Float,
  val rotationDegrees: Int,
)

data class PdfInspectionResult(
  val pageCount: Int,
  val fileSizeBytes: Long,
  val pdfVersion: String,
  val pages: List<PdfPageSummary>,
  val imageObjectCount: Int,
)

data class PdfCompressionReport(
  val originalBytes: Long,
  val compressedBytes: Long,
  val totalImagesFound: Int,
  val recompressedImages: Int,
  val savedBytes: Long = (originalBytes - compressedBytes).coerceAtLeast(0L),
)

data class PdfImagePageInput(
  val file: File,
  val fitToA4: Boolean = true,
  val marginPt: Float = 24f,
)

internal sealed interface PdfVal {
  data object Null : PdfVal
  data class Bool(val value: Boolean) : PdfVal
  data class Num(val raw: String, val asDouble: Double) : PdfVal {
    val asInt: Int get() = asDouble.toInt()
    val asLong: Long get() = asDouble.toLong()
  }
  data class Name(val name: String) : PdfVal
  data class Str(val rawBytes: ByteArray, val isHex: Boolean) : PdfVal
  data class Arr(val items: List<PdfVal>) : PdfVal
  data class Dict(val entries: LinkedHashMap<String, PdfVal>) : PdfVal
  data class Ref(val objNum: Int, val genNum: Int) : PdfVal
  data class Stream(val dict: Dict, val rawStreamBytes: ByteArray) : PdfVal
}

/**
 * Pure Kotlin ISO 32000-1 (PDF 1.4 / 1.5) reader supporting classic xref, incremental /Prev,
 * /Type /XRef streams (Flate + PNG/TIFF predictors), /Type /ObjStm object streams, and page tree flattening.
 */
internal class PdfBinaryReader(private val bytes: ByteArray) {

  sealed interface XRefEntry {
    data class InFile(val offset: Int) : XRefEntry
    data class InObjStm(val objStmNum: Int, val indexInStm: Int) : XRefEntry
  }

  private val entries = HashMap<Int, XRefEntry>()
  private val parsedObjects = HashMap<Int, PdfVal>()
  private val objStmCache = HashMap<Int, Map<Int, ByteArray>>()
  var rootRef: PdfVal.Ref? = null
    private set
  var pdfVersion: String = "1.4"
    private set

  init {
    parseStructure()
  }

  private fun parseStructure() {
    val headerIdx = findHeaderOffset()
    if (headerIdx < 0) throw CorruptedPdfException("Missing %PDF- header")
    val headerEnd = (headerIdx + 12).coerceAtMost(bytes.size)
    val headerStr = String(bytes, headerIdx, headerEnd - headerIdx, Charsets.ISO_8859_1)
    pdfVersion = headerStr.removePrefix("%PDF-").takeWhile { it.isDigit() || it == '.' }.ifBlank { "1.4" }

    val startXref = findStartXrefOffset()
      ?: throw CorruptedPdfException("Missing startxref marker")
    if (startXref !in 0 until bytes.size) {
      throw CorruptedPdfException("startxref offset out of bounds: $startXref")
    }

    val visitedOffsets = HashSet<Int>()
    var nextOffset: Int? = startXref
    var depth = 0
    while (nextOffset != null && depth < 32) {
      val off = nextOffset
      if (!visitedOffsets.add(off) || off !in 0 until bytes.size) break
      depth++
      nextOffset = readXrefSection(off)
    }

    if (rootRef == null || entries.isEmpty()) {
      throw CorruptedPdfException("No PDF catalog /Root found")
    }
  }

  private fun findHeaderOffset(): Int {
    val limit = minOf(bytes.size, 1024)
    val marker = "%PDF-".toByteArray(Charsets.US_ASCII)
    for (i in 0..(limit - marker.size)) {
      var match = true
      for (j in marker.indices) {
        if (bytes[i + j] != marker[j]) {
          match = false
          break
        }
      }
      if (match) return i
    }
    return -1
  }

  private fun findStartXrefOffset(): Int? {
    val tailStart = (bytes.size - 4096).coerceAtLeast(0)
    val tail = String(bytes, tailStart, bytes.size - tailStart, Charsets.ISO_8859_1)
    val idx = tail.lastIndexOf("startxref")
    if (idx < 0) return null
    val after = tail.substring(idx + "startxref".length).trimStart()
    val numStr = after.takeWhile { it.isDigit() }
    return numStr.toIntOrNull()
  }

  private fun readXrefSection(offset: Int): Int? {
    var pos = skipWsAndComments(bytes, offset)
    return if (matchesKeywordAt(bytes, pos, "xref")) {
      readClassicXref(pos + 4)
    } else {
      readXrefStream(pos)
    }
  }

  private fun readClassicXref(startPos: Int): Int? {
    var pos = skipWsAndComments(bytes, startPos)
    while (pos < bytes.size && !matchesKeywordAt(bytes, pos, "trailer")) {
      val firstNum = readIntToken(pos) ?: break
      pos = firstNum.second
      pos = skipWsAndComments(bytes, pos)
      val countPair = readIntToken(pos) ?: break
      val firstObj = firstNum.first
      val count = countPair.first
      pos = skipWs(bytes, countPair.second)
      for (i in 0 until count) {
        val lineEnd = findLineEnd(pos)
        val line = String(bytes, pos, (lineEnd - pos).coerceAtLeast(0), Charsets.ISO_8859_1).trim()
        val parts = line.split(Regex("\\s+"))
        if (parts.size >= 3) {
          val objOff = parts[0].toIntOrNull()
          val type = parts[2]
          val objNum = firstObj + i
          if (type == "n" && objOff != null && objOff > 0 && !entries.containsKey(objNum)) {
            entries[objNum] = XRefEntry.InFile(objOff)
          }
        }
        pos = skipWsAndComments(bytes, lineEnd)
      }
    }
    if (!matchesKeywordAt(bytes, pos, "trailer")) {
      throw CorruptedPdfException("Missing trailer after xref")
    }
    val parser = TokenParser(bytes, pos + 7)
    val trailerDict = parser.parseValue() as? PdfVal.Dict
      ?: throw CorruptedPdfException("Invalid PDF trailer dictionary")
    if (trailerDict.entries.containsKey("Encrypt")) {
      throw EncryptedPdfException()
    }
    if (rootRef == null) {
      rootRef = trailerDict.entries["Root"] as? PdfVal.Ref
    }
    val prev = (trailerDict.entries["Prev"] as? PdfVal.Num)?.asInt
    val xrefStm = (trailerDict.entries["XRefStm"] as? PdfVal.Num)?.asInt
    if (xrefStm != null && xrefStm in 0 until bytes.size) {
      readXrefStream(xrefStm)
    }
    return prev
  }

  private fun readXrefStream(offset: Int): Int? {
    val obj = parseIndirectObjectAt(offset)
    val stream = obj as? PdfVal.Stream
      ?: throw CorruptedPdfException("Invalid XRef stream at $offset")
    val dict = stream.dict
    if ((dict.entries["Type"] as? PdfVal.Name)?.name != "XRef") {
      throw CorruptedPdfException("Object at $offset is not an XRef stream")
    }
    if (dict.entries.containsKey("Encrypt")) {
      throw EncryptedPdfException()
    }
    if (rootRef == null) {
      rootRef = dict.entries["Root"] as? PdfVal.Ref
    }
    val decoded = decodeStreamBytes(stream)
    val wArr = (dict.entries["W"] as? PdfVal.Arr)?.items?.mapNotNull { (it as? PdfVal.Num)?.asInt }
      ?: throw CorruptedPdfException("Missing /W in XRef stream")
    if (wArr.size != 3) throw CorruptedPdfException("Invalid /W in XRef stream")
    val w0 = wArr[0]
    val w1 = wArr[1]
    val w2 = wArr[2]
    val rowSize = w0 + w1 + w2
    if (rowSize <= 0) return null

    val size = (dict.entries["Size"] as? PdfVal.Num)?.asInt ?: 0
    val indexItems = (dict.entries["Index"] as? PdfVal.Arr)?.items?.mapNotNull { (it as? PdfVal.Num)?.asInt }
      ?: listOf(0, size)

    var bytePtr = 0
    var idx = 0
    while (idx + 1 < indexItems.size && bytePtr + rowSize <= decoded.size) {
      val startObj = indexItems[idx]
      val count = indexItems[idx + 1]
      for (i in 0 until count) {
        if (bytePtr + rowSize > decoded.size) break
        val f0 = if (w0 == 0) 1 else readBigEndianInt(decoded, bytePtr, w0)
        val f1 = readBigEndianInt(decoded, bytePtr + w0, w1)
        val f2 = readBigEndianInt(decoded, bytePtr + w0 + w1, w2)
        bytePtr += rowSize
        val objNum = startObj + i
        if (!entries.containsKey(objNum)) {
          when (f0) {
            1 -> if (f1 > 0) entries[objNum] = XRefEntry.InFile(f1)
            2 -> entries[objNum] = XRefEntry.InObjStm(f1, f2)
          }
        }
      }
      idx += 2
    }
    return (dict.entries["Prev"] as? PdfVal.Num)?.asInt
  }

  fun getObject(objNum: Int): PdfVal? {
    parsedObjects[objNum]?.let { return it }
    val entry = entries[objNum] ?: return null
    val value = when (entry) {
      is XRefEntry.InFile -> parseIndirectObjectAt(entry.offset)
      is XRefEntry.InObjStm -> readFromObjStm(entry.objStmNum, objNum)
    }
    if (value != null) parsedObjects[objNum] = value
    return value
  }

  fun resolve(value: PdfVal?): PdfVal? =
    when (value) {
      is PdfVal.Ref -> getObject(value.objNum)
      else -> value
    }

  private fun readFromObjStm(objStmNum: Int, targetObjNum: Int): PdfVal? {
    val map = objStmCache[objStmNum] ?: run {
      val stm = getObject(objStmNum) as? PdfVal.Stream ?: return null
      val decoded = decodeStreamBytes(stm)
      val n = (stm.dict.entries["N"] as? PdfVal.Num)?.asInt ?: 0
      val first = (stm.dict.entries["First"] as? PdfVal.Num)?.asInt ?: 0
      val headerParser = TokenParser(decoded, 0)
      val pairs = ArrayList<Pair<Int, Int>>(n)
      repeat(n) {
        val oNum = (headerParser.parseValue() as? PdfVal.Num)?.asInt ?: return@repeat
        val off = (headerParser.parseValue() as? PdfVal.Num)?.asInt ?: return@repeat
        pairs.add(oNum to off)
      }
      val sliceMap = HashMap<Int, ByteArray>(pairs.size)
      for (i in pairs.indices) {
        val (oNum, relOff) = pairs[i]
        val start = (first + relOff).coerceIn(0, decoded.size)
        val end = if (i + 1 < pairs.size) {
          (first + pairs[i + 1].second).coerceIn(start, decoded.size)
        } else {
          decoded.size
        }
        sliceMap[oNum] = decoded.copyOfRange(start, end)
      }
      objStmCache[objStmNum] = sliceMap
      sliceMap
    }
    val slice = map[targetObjNum] ?: return null
    return TokenParser(slice, 0).parseValue()
  }

  private fun parseIndirectObjectAt(offset: Int): PdfVal? {
    if (offset !in 0 until bytes.size) return null
    val parser = TokenParser(bytes, offset)
    parser.parseValue() // objNum
    parser.parseValue() // genNum
    if (!parser.consumeKeyword("obj")) return null
    val valObj = parser.parseValue()
    if (valObj is PdfVal.Dict) {
      val afterDict = skipWsAndComments(bytes, parser.pos)
      if (matchesKeywordAt(bytes, afterDict, "stream")) {
        var streamStart = afterDict + 6
        if (streamStart < bytes.size && bytes[streamStart] == '\r'.code.toByte()) streamStart++
        if (streamStart < bytes.size && bytes[streamStart] == '\n'.code.toByte()) streamStart++
        val lengthVal = valObj.entries["Length"]
        val declaredLen = (resolve(lengthVal) as? PdfVal.Num)?.asInt
        val streamEnd = if (declaredLen != null && declaredLen >= 0 && streamStart + declaredLen <= bytes.size) {
          streamStart + declaredLen
        } else {
          findKeywordOffset(bytes, streamStart, "endstream") ?: streamStart
        }
        return PdfVal.Stream(valObj, bytes.copyOfRange(streamStart, streamEnd))
      }
    }
    return valObj
  }

  fun decodeStreamBytes(stream: PdfVal.Stream): ByteArray {
    var data = stream.rawStreamBytes
    val filter = stream.dict.entries["Filter"]
    val filterNames = when (filter) {
      is PdfVal.Name -> listOf(filter.name)
      is PdfVal.Arr -> filter.items.mapNotNull { (it as? PdfVal.Name)?.name }
      else -> emptyList()
    }
    if (filterNames.contains("FlateDecode")) {
      data = inflateBytes(data)
      val parms = resolve(stream.dict.entries["DecodeParms"]) as? PdfVal.Dict
      val predictor = (parms?.entries?.get("Predictor") as? PdfVal.Num)?.asInt ?: 1
      if (predictor >= 10) {
        val columns = (parms?.entries?.get("Columns") as? PdfVal.Num)?.asInt ?: 1
        val colors = (parms?.entries?.get("Colors") as? PdfVal.Num)?.asInt ?: 1
        val bpc = (parms?.entries?.get("BitsPerComponent") as? PdfVal.Num)?.asInt ?: 8
        data = unfilterPngPredictor(data, columns, colors, bpc)
      }
    }
    return data
  }

  fun collectPages(): List<ResolvedPdfPage> {
    val rootObj = resolve(rootRef) as? PdfVal.Dict ?: throw CorruptedPdfException("Missing Catalog dictionary")
    val pagesRef = rootObj.entries["Pages"] ?: throw CorruptedPdfException("Missing /Pages in Catalog")
    val acc = mutableListOf<ResolvedPdfPage>()
    val visited = HashSet<Int>()
    collectPagesRecursive(
      nodeRef = pagesRef,
      inheritedMediaBox = null,
      inheritedCropBox = null,
      inheritedResources = null,
      inheritedRotate = 0,
      visited = visited,
      out = acc,
    )
    if (acc.isEmpty()) throw CorruptedPdfException("PDF contains 0 pages")
    return acc
  }

  private fun collectPagesRecursive(
    nodeRef: PdfVal,
    inheritedMediaBox: PdfVal?,
    inheritedCropBox: PdfVal?,
    inheritedResources: PdfVal?,
    inheritedRotate: Int,
    visited: MutableSet<Int>,
    out: MutableList<ResolvedPdfPage>,
  ) {
    val objNum = (nodeRef as? PdfVal.Ref)?.objNum
    if (objNum != null && !visited.add(objNum)) return
    val dict = resolve(nodeRef) as? PdfVal.Dict ?: return
    val typeName = (dict.entries["Type"] as? PdfVal.Name)?.name
    val mediaBox = dict.entries["MediaBox"] ?: inheritedMediaBox
    val cropBox = dict.entries["CropBox"] ?: inheritedCropBox
    val resources = dict.entries["Resources"] ?: inheritedResources
    val rotate = (resolve(dict.entries["Rotate"]) as? PdfVal.Num)?.asInt ?: inheritedRotate

    val kids = resolve(dict.entries["Kids"]) as? PdfVal.Arr
    if (typeName == "Pages" || kids != null) {
      kids?.items?.forEach { kid ->
        collectPagesRecursive(
          nodeRef = kid,
          inheritedMediaBox = mediaBox,
          inheritedCropBox = cropBox,
          inheritedResources = resources,
          inheritedRotate = rotate,
          visited = visited,
          out = out,
        )
      }
    } else if (typeName == "Page" || objNum != null) {
      val effectiveBox = (resolve(cropBox ?: mediaBox) as? PdfVal.Arr)?.items
        ?.mapNotNull { (it as? PdfVal.Num)?.asDouble?.toFloat() }
      val rawW = if (effectiveBox != null && effectiveBox.size >= 4) {
        kotlin.math.abs(effectiveBox[2] - effectiveBox[0]).coerceAtLeast(72f)
      } else {
        595f
      }
      val rawH = if (effectiveBox != null && effectiveBox.size >= 4) {
        kotlin.math.abs(effectiveBox[3] - effectiveBox[1]).coerceAtLeast(72f)
      } else {
        842f
      }
      val normalizedRot = ((rotate % 360) + 360) % 360
      val (dispW, dispH) = if (normalizedRot == 90 || normalizedRot == 270) rawH to rawW else rawW to rawH
      out.add(
        ResolvedPdfPage(
          pageIndex = out.size,
          objectNumber = objNum ?: -1,
          dict = dict,
          effectiveMediaBox = mediaBox ?: PdfVal.Arr(
            listOf(PdfVal.Num("0", 0.0), PdfVal.Num("0", 0.0), PdfVal.Num("595", 595.0), PdfVal.Num("842", 842.0)),
          ),
          effectiveCropBox = cropBox,
          effectiveResources = resources,
          effectiveRotate = normalizedRot,
          displayWidthPt = dispW,
          displayHeightPt = dispH,
        ),
      )
    }
  }

  fun countAllImageXObjects(pages: List<ResolvedPdfPage>): Int {
    val imageObjNums = HashSet<Int>()
    val visitedRefs = HashSet<Int>()
    fun scan(v: PdfVal?) {
      when (v) {
        is PdfVal.Ref -> if (visitedRefs.add(v.objNum)) scan(getObject(v.objNum))
        is PdfVal.Arr -> v.items.forEach { scan(it) }
        is PdfVal.Dict -> v.entries.forEach { (k, child) ->
          if (k != "Parent" && k != "B") scan(child)
        }
        is PdfVal.Stream -> {
          val subtype = (v.dict.entries["Subtype"] as? PdfVal.Name)?.name
          if (subtype == "Image") {
            val hash = System.identityHashCode(v)
            imageObjNums.add(hash)
          }
          scan(v.dict)
        }
        else -> Unit
      }
    }
    pages.forEach { p ->
      scan(p.dict)
      scan(p.effectiveResources)
    }
    return imageObjNums.size
  }

  data class ResolvedPdfPage(
    val pageIndex: Int,
    val objectNumber: Int,
    val dict: PdfVal.Dict,
    val effectiveMediaBox: PdfVal,
    val effectiveCropBox: PdfVal?,
    val effectiveResources: PdfVal?,
    val effectiveRotate: Int,
    val displayWidthPt: Float,
    val displayHeightPt: Float,
  )

  private fun readIntToken(start: Int): Pair<Int, Int>? {
    var i = start
    while (i < bytes.size && bytes[i].toInt().toChar().isWhitespace()) i++
    val begin = i
    while (i < bytes.size && bytes[i].toInt().toChar().isDigit()) i++
    if (i == begin) return null
    val num = String(bytes, begin, i - begin, Charsets.US_ASCII).toIntOrNull() ?: return null
    return num to i
  }

  private fun findLineEnd(start: Int): Int {
    var i = start
    while (i < bytes.size && bytes[i] != '\n'.code.toByte() && bytes[i] != '\r'.code.toByte()) i++
    while (i < bytes.size && (bytes[i] == '\n'.code.toByte() || bytes[i] == '\r'.code.toByte())) i++
    return i
  }

  private fun readBigEndianInt(buf: ByteArray, offset: Int, len: Int): Int {
    var result = 0
    for (i in 0 until len) {
      result = (result shl 8) or (buf[offset + i].toInt() and 0xFF)
    }
    return result
  }

  companion object {
    fun inspect(file: File): PdfInspectionResult {
      if (!file.exists() || !file.isFile || file.length() == 0L) {
        throw CorruptedPdfException("File does not exist or is empty")
      }
      val raw = file.readBytes()
      val reader = PdfBinaryReader(raw)
      val pages = reader.collectPages()
      val imgCount = reader.countAllImageXObjects(pages)
      return PdfInspectionResult(
        pageCount = pages.size,
        fileSizeBytes = file.length(),
        pdfVersion = reader.pdfVersion,
        pages = pages.map {
          PdfPageSummary(
            pageIndex = it.pageIndex,
            objectNumber = it.objectNumber,
            widthPt = it.displayWidthPt,
            heightPt = it.displayHeightPt,
            rotationDegrees = it.effectiveRotate,
          )
        },
        imageObjectCount = imgCount,
      )
    }

    private const val MAX_INFLATE_BYTES = 128 * 1024 * 1024

    internal fun inflateBytes(input: ByteArray): ByteArray {
      val inflater = Inflater()
      return try {
        inflater.setInput(input)
        val out = ByteArrayOutputStream((input.size * 2).coerceAtMost(1024 * 1024))
        val buffer = ByteArray(8192)
        var total = 0
        while (!inflater.finished()) {
          val count = inflater.inflate(buffer)
          if (count == 0) {
            if (inflater.needsInput() || inflater.needsDictionary()) break
          } else {
            total += count
            if (total > MAX_INFLATE_BYTES) {
              throw CorruptedPdfException("FlateDecode stream exceeds safety limit")
            }
            out.write(buffer, 0, count)
          }
        }
        out.toByteArray()
      } catch (e: CorruptedPdfException) {
        throw e
      } catch (e: Exception) {
        throw CorruptedPdfException("Failed to decompress FlateDecode PDF stream: ${e.message}")
      } finally {
        inflater.end()
      }
    }

    internal fun deflateBytes(input: ByteArray): ByteArray {
      val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
      val baos = ByteArrayOutputStream(input.size)
      DeflaterOutputStream(baos, deflater).use { dos ->
        dos.write(input)
      }
      deflater.end()
      return baos.toByteArray()
    }

    private fun unfilterPngPredictor(
      data: ByteArray,
      columns: Int,
      colors: Int,
      bpc: Int,
    ): ByteArray {
      val bpp = ((colors * bpc) + 7) / 8
      val rowBytes = ((columns * colors * bpc) + 7) / 8
      val stride = rowBytes + 1
      if (stride <= 1) return data
      val rows = data.size / stride
      val out = ByteArray(rows * rowBytes)
      var prevRowStart = -1
      for (r in 0 until rows) {
        val srcRow = r * stride
        val filterType = data[srcRow].toInt() and 0xFF
        val dstRow = r * rowBytes
        for (c in 0 until rowBytes) {
          val raw = data[srcRow + 1 + c].toInt() and 0xFF
          val left = if (c >= bpp) out[dstRow + c - bpp].toInt() and 0xFF else 0
          val up = if (prevRowStart >= 0) out[prevRowStart + c].toInt() and 0xFF else 0
          val upLeft = if (prevRowStart >= 0 && c >= bpp) out[prevRowStart + c - bpp].toInt() and 0xFF else 0
          val decoded = when (filterType) {
            0 -> raw
            1 -> (raw + left) and 0xFF
            2 -> (raw + up) and 0xFF
            3 -> (raw + ((left + up) ushr 1)) and 0xFF
            4 -> (raw + paeth(left, up, upLeft)) and 0xFF
            else -> raw
          }
          out[dstRow + c] = decoded.toByte()
        }
        prevRowStart = dstRow
      }
      return out
    }

    private fun paeth(a: Int, b: Int, c: Int): Int {
      val p = a + b - c
      val pa = kotlin.math.abs(p - a)
      val pb = kotlin.math.abs(p - b)
      val pc = kotlin.math.abs(p - c)
      return when {
        pa <= pb && pa <= pc -> a
        pb <= pc -> b
        else -> c
      }
    }

    private fun skipWs(bytes: ByteArray, start: Int): Int {
      var i = start
      while (i < bytes.size) {
        val c = bytes[i].toInt() and 0xFF
        if (c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32) i++ else break
      }
      return i
    }

    internal fun skipWsAndComments(bytes: ByteArray, start: Int): Int {
      var i = start
      while (i < bytes.size) {
        i = skipWs(bytes, i)
        if (i < bytes.size && bytes[i] == '%'.code.toByte()) {
          while (i < bytes.size && bytes[i] != '\n'.code.toByte() && bytes[i] != '\r'.code.toByte()) i++
        } else {
          break
        }
      }
      return i
    }

    internal fun matchesKeywordAt(bytes: ByteArray, pos: Int, kw: String): Boolean {
      if (pos < 0 || pos + kw.length > bytes.size) return false
      for (j in kw.indices) {
        if (bytes[pos + j] != kw[j].code.toByte()) return false
      }
      return true
    }

    internal fun findKeywordOffset(bytes: ByteArray, start: Int, kw: String): Int? {
      val target = kw.toByteArray(Charsets.US_ASCII)
      outer@ for (i in start..(bytes.size - target.size)) {
        for (j in target.indices) {
          if (bytes[i + j] != target[j]) continue@outer
        }
        return i
      }
      return null
    }
  }
}

internal class TokenParser(private val bytes: ByteArray, var pos: Int) {

  fun consumeKeyword(kw: String): Boolean {
    pos = PdfBinaryReader.skipWsAndComments(bytes, pos)
    if (!PdfBinaryReader.matchesKeywordAt(bytes, pos, kw)) return false
    pos += kw.length
    return true
  }

  fun parseValue(): PdfVal? {
    pos = PdfBinaryReader.skipWsAndComments(bytes, pos)
    if (pos >= bytes.size) return null
    val b = bytes[pos].toInt() and 0xFF
    return when {
      b == '<'.code && pos + 1 < bytes.size && bytes[pos + 1] == '<'.code.toByte() -> parseDict()
      b == '<'.code -> parseHexString()
      b == '['.code -> parseArray()
      b == '('.code -> parseLiteralString()
      b == '/'.code -> parseName()
      b.toChar().isDigit() || b == '+'.code || b == '-'.code || b == '.'.code -> parseNumberOrRef()
      else -> {
        val tok = readWord()
        when (tok) {
          "true" -> PdfVal.Bool(true)
          "false" -> PdfVal.Bool(false)
          "null" -> PdfVal.Null
          else -> null
        }
      }
    }
  }

  private fun parseDict(): PdfVal.Dict {
    pos += 2 // skip <<
    val map = LinkedHashMap<String, PdfVal>()
    while (pos < bytes.size) {
      pos = PdfBinaryReader.skipWsAndComments(bytes, pos)
      if (pos + 1 < bytes.size && bytes[pos] == '>'.code.toByte() && bytes[pos + 1] == '>'.code.toByte()) {
        pos += 2
        break
      }
      val key = parseValue() as? PdfVal.Name ?: break
      val value = parseValue() ?: PdfVal.Null
      map[key.name] = value
    }
    return PdfVal.Dict(map)
  }

  private fun parseArray(): PdfVal.Arr {
    pos++ // skip [
    val list = ArrayList<PdfVal>()
    while (pos < bytes.size) {
      pos = PdfBinaryReader.skipWsAndComments(bytes, pos)
      if (pos < bytes.size && bytes[pos] == ']'.code.toByte()) {
        pos++
        break
      }
      val v = parseValue() ?: break
      list.add(v)
    }
    return PdfVal.Arr(list)
  }

  private fun parseName(): PdfVal.Name {
    pos++ // skip /
    val start = pos
    while (pos < bytes.size && !isDelimiter(bytes[pos].toInt() and 0xFF)) {
      pos++
    }
    val rawName = String(bytes, start, pos - start, Charsets.ISO_8859_1)
    return PdfVal.Name(decodeNameEscapes(rawName))
  }

  private fun parseLiteralString(): PdfVal.Str {
    val start = pos
    pos++ // skip (
    var depth = 1
    while (pos < bytes.size && depth > 0) {
      val ch = bytes[pos]
      when {
        ch == '\\'.code.toByte() -> pos += 2
        ch == '('.code.toByte() -> {
          depth++; pos++
        }
        ch == ')'.code.toByte() -> {
          depth--; pos++
        }
        else -> pos++
      }
    }
    return PdfVal.Str(bytes.copyOfRange(start, pos.coerceAtMost(bytes.size)), isHex = false)
  }

  private fun parseHexString(): PdfVal.Str {
    val start = pos
    pos++ // skip <
    while (pos < bytes.size && bytes[pos] != '>'.code.toByte()) pos++
    if (pos < bytes.size) pos++
    return PdfVal.Str(bytes.copyOfRange(start, pos), isHex = true)
  }

  private fun parseNumberOrRef(): PdfVal? {
    val saved = pos
    val firstWord = readWord()
    val numVal = firstWord.toDoubleOrNull() ?: return null
    if (firstWord.all { it.isDigit() }) {
      val checkpoint = pos
      pos = PdfBinaryReader.skipWsAndComments(bytes, pos)
      val genWord = readWord()
      if (genWord.isNotEmpty() && genWord.all { it.isDigit() }) {
        pos = PdfBinaryReader.skipWsAndComments(bytes, pos)
        val rWord = readWord()
        if (rWord == "R") {
          return PdfVal.Ref(firstWord.toInt(), genWord.toInt())
        }
      }
      pos = checkpoint
    }
    return PdfVal.Num(firstWord, numVal)
  }

  private fun readWord(): String {
    val start = pos
    while (pos < bytes.size && !isDelimiter(bytes[pos].toInt() and 0xFF)) pos++
    return String(bytes, start, pos - start, Charsets.ISO_8859_1)
  }

  private fun isDelimiter(c: Int): Boolean =
    c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32 ||
      c == '('.code || c == ')'.code || c == '<'.code || c == '>'.code ||
      c == '['.code || c == ']'.code || c == '{'.code || c == '}'.code ||
      c == '/'.code || c == '%'.code

  private fun decodeNameEscapes(s: String): String {
    if (!s.contains('#')) return s
    val sb = StringBuilder(s.length)
    var i = 0
    while (i < s.length) {
      if (s[i] == '#' && i + 2 < s.length) {
        val hex = s.substring(i + 1, i + 3).toIntOrNull(16)
        if (hex != null) {
          sb.append(hex.toChar())
          i += 3
          continue
        }
      }
      sb.append(s[i])
      i++
    }
    return sb.toString()
  }
}

object PdfBinaryCodec {

  fun inspectPdf(file: File): PdfInspectionResult = PdfBinaryReader.inspect(file)

  fun mergePdfs(inputFiles: List<File>, outputFile: File) {
    require(inputFiles.isNotEmpty()) { "At least one input PDF is required" }
    val readers = inputFiles.map { file ->
      val bytes = file.readBytes()
      PdfBinaryReader(bytes)
    }
    val specs = mutableListOf<PageCopySpec>()
    readers.forEach { reader ->
      reader.collectPages().forEach { page ->
        specs.add(PageCopySpec(reader = reader, page = page, extraRotation = 0))
      }
    }
    writeAssembledPdf(specs, outputFile)
  }

  /**
   * Powers Split, Extract, Delete, Reorder, and Rotate losslessly while preserving vector text and images.
   * [selectedOneBasedPages] defines the output order (1-based indices).
   */
  fun transformPages(
    inputFile: File,
    outputFile: File,
    selectedOneBasedPages: List<Int>,
    rotationDeltaByOutputPos: Map<Int, Int> = emptyMap(),
  ) {
    require(selectedOneBasedPages.isNotEmpty()) { "Output PDF must have at least 1 page" }
    val reader = PdfBinaryReader(inputFile.readBytes())
    val allPages = reader.collectPages()
    val specs = selectedOneBasedPages.mapIndexed { outIdx, oneBased ->
      val idx = oneBased - 1
      require(idx in allPages.indices) { "Page $oneBased is out of range (1..${allPages.size})" }
      PageCopySpec(
        reader = reader,
        page = allPages[idx],
        extraRotation = rotationDeltaByOutputPos[outIdx] ?: 0,
      )
    }
    writeAssembledPdf(specs, outputFile)
  }

  /**
   * Optimizes embedded raster images and uncompressed content streams without degrading vector text.
   */
  fun compressPdf(
    inputFile: File,
    outputFile: File,
    maxImageDimPx: Int = 1280,
    jpegQuality: Int = 72,
  ): PdfCompressionReport {
    val origSize = inputFile.length()
    val reader = PdfBinaryReader(inputFile.readBytes())
    val pages = reader.collectPages()
    val totalImages = reader.countAllImageXObjects(pages)
    var recompressedCount = 0

    val specs = pages.map { page ->
      PageCopySpec(reader = reader, page = page, extraRotation = 0)
    }
    writeAssembledPdf(
      specs = specs,
      outputFile = outputFile,
      imageRecompressor = { stream ->
        val recompressed = tryRecompressImageStream(reader, stream, maxImageDimPx, jpegQuality)
        if (recompressed != null) {
          recompressedCount++
          recompressed
        } else {
          stream
        }
      },
      compressUncompressedStreams = true,
    )
    return PdfCompressionReport(
      originalBytes = origSize,
      compressedBytes = outputFile.length(),
      totalImagesFound = totalImages,
      recompressedImages = recompressedCount,
    )
  }

  fun writeImagesToPdf(
    images: List<PdfImagePageInput>,
    outputFile: File,
    maxImageDimPx: Int = 1800,
    jpegQuality: Int = 88,
  ) {
    require(images.isNotEmpty()) { "At least one image is required" }
    outputFile.parentFile?.mkdirs()
    val tempOut = File(outputFile.parentFile, "${outputFile.name}.tmp_${System.nanoTime()}")
    try {
      BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
        val writer = StreamingPdfWriter(out)
        val offsets = LinkedHashMap<Int, Long>()
        val kidPageIds = mutableListOf<Int>()
        writer.writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        var nextObjId = 3
        for (item in images) {
          val decoded = decodeOrientedBitmap(item.file, maxImageDimPx)
            ?: throw IllegalStateException("Unable to decode image: ${item.file.name}")
          val imgW = decoded.width
          val imgH = decoded.height
          val jpegOut = ByteArrayOutputStream()
          decoded.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(30, 98), jpegOut)
          decoded.recycle()
          val jpegBytes = jpegOut.toByteArray()

          val imgObjId = nextObjId++
          val contentObjId = nextObjId++
          val pageObjId = nextObjId++
          kidPageIds.add(pageObjId)

          val placement = if (item.fitToA4) {
            val pw = 595f
            val ph = 842f
            val m = item.marginPt
            val availW = (pw - 2f * m).coerceAtLeast(100f)
            val availH = (ph - 2f * m).coerceAtLeast(100f)
            val scale = minOf(availW / imgW.toFloat(), availH / imgH.toFloat())
            val dw = imgW * scale
            val dh = imgH * scale
            val dx = (pw - dw) / 2f
            val dy = (ph - dh) / 2f
            ImageBoxPlacement(pw, ph, dw, dh, dx, dy)
          } else {
            val pw = imgW.toFloat().coerceAtLeast(72f)
            val ph = imgH.toFloat().coerceAtLeast(72f)
            ImageBoxPlacement(pw, ph, pw, ph, 0f, 0f)
          }
          val pageW = placement.pageW
          val pageH = placement.pageH
          val drawW = placement.drawW
          val drawH = placement.drawH
          val drawX = placement.drawX
          val drawY = placement.drawY

          // Write Image XObject
          offsets[imgObjId] = writer.bytesWritten
          writer.writeObjectHeader(imgObjId)
          writer.writeAscii(
            "<< /Type /XObject /Subtype /Image /Width $imgW /Height $imgH /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpegBytes.size} >>\nstream\n",
          )
          writer.writeBytes(jpegBytes)
          writer.writeAscii("\nendstream\nendobj\n")

          // Write Page Contents
          val contentStr = "q %.2f 0 0 %.2f %.2f %.2f cm /Im0 Do Q\n".format(
            java.util.Locale.US,
            drawW,
            drawH,
            drawX,
            drawY,
          )
          val contentBytes = contentStr.toByteArray(Charsets.US_ASCII)
          offsets[contentObjId] = writer.bytesWritten
          writer.writeObjectHeader(contentObjId)
          writer.writeAscii("<< /Length ${contentBytes.size} >>\nstream\n")
          writer.writeBytes(contentBytes)
          writer.writeAscii("\nendstream\nendobj\n")

          // Write Page Dict
          offsets[pageObjId] = writer.bytesWritten
          writer.writeObjectHeader(pageObjId)
          writer.writeAscii(
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pageW.toInt()} ${pageH.toInt()}] /Resources << /XObject << /Im0 $imgObjId 0 R >> >> /Contents $contentObjId 0 R >>\nendobj\n",
          )
        }

        // Write Catalog (1) and Pages (2)
        offsets[1] = writer.bytesWritten
        writer.writeObjectHeader(1)
        writer.writeAscii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        offsets[2] = writer.bytesWritten
        writer.writeObjectHeader(2)
        val kidsStr = kidPageIds.joinToString(" ") { "$it 0 R" }
        writer.writeAscii("<< /Type /Pages /Kids [$kidsStr] /Count ${kidPageIds.size} >>\nendobj\n")

        writer.writeXrefAndTrailer(offsets = offsets, totalObjects = nextObjId, rootObjId = 1)
        writer.flush()
      }
      if (outputFile.exists()) outputFile.delete()
      if (!tempOut.renameTo(outputFile)) {
        tempOut.copyTo(outputFile, overwrite = true)
        tempOut.delete()
      }
    } finally {
      if (tempOut.exists()) tempOut.delete()
    }
  }

  /**
   * Streams already-rendered RGB Bitmaps page by page into a spec-compliant %PDF-1.4 file.
   */
  fun writeBitmapPagesToPdf(
    pageWidthPt: Float,
    pageHeightPt: Float,
    pageCount: Int,
    renderPage: (index: Int) -> Bitmap,
    outputFile: File,
    jpegQuality: Int = 88,
  ) {
    require(pageCount > 0) { "PDF must have at least 1 page" }
    outputFile.parentFile?.mkdirs()
    val tempOut = File(outputFile.parentFile, "${outputFile.name}.tmp_${System.nanoTime()}")
    try {
      BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
        val writer = StreamingPdfWriter(out)
        val offsets = LinkedHashMap<Int, Long>()
        val kidPageIds = mutableListOf<Int>()
        writer.writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        var nextObjId = 3

        for (index in 0 until pageCount) {
          val bitmap = renderPage(index)
          val imgW = bitmap.width
          val imgH = bitmap.height
          val jpegOut = ByteArrayOutputStream()
          bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, jpegOut)
          bitmap.recycle()
          val jpegBytes = jpegOut.toByteArray()

          val imgObjId = nextObjId++
          val contentObjId = nextObjId++
          val pageObjId = nextObjId++
          kidPageIds.add(pageObjId)

          offsets[imgObjId] = writer.bytesWritten
          writer.writeObjectHeader(imgObjId)
          writer.writeAscii(
            "<< /Type /XObject /Subtype /Image /Width $imgW /Height $imgH /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpegBytes.size} >>\nstream\n",
          )
          writer.writeBytes(jpegBytes)
          writer.writeAscii("\nendstream\nendobj\n")

          val contentStr = "q %.2f 0 0 %.2f 0 0 cm /Im0 Do Q\n".format(
            java.util.Locale.US,
            pageWidthPt,
            pageHeightPt,
          )
          val contentBytes = contentStr.toByteArray(Charsets.US_ASCII)
          offsets[contentObjId] = writer.bytesWritten
          writer.writeObjectHeader(contentObjId)
          writer.writeAscii("<< /Length ${contentBytes.size} >>\nstream\n")
          writer.writeBytes(contentBytes)
          writer.writeAscii("\nendstream\nendobj\n")

          offsets[pageObjId] = writer.bytesWritten
          writer.writeObjectHeader(pageObjId)
          writer.writeAscii(
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pageWidthPt.toInt()} ${pageHeightPt.toInt()}] /Resources << /XObject << /Im0 $imgObjId 0 R >> >> /Contents $contentObjId 0 R >>\nendobj\n",
          )
        }

        offsets[1] = writer.bytesWritten
        writer.writeObjectHeader(1)
        writer.writeAscii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        offsets[2] = writer.bytesWritten
        writer.writeObjectHeader(2)
        val kidsStr = kidPageIds.joinToString(" ") { "$it 0 R" }
        writer.writeAscii("<< /Type /Pages /Kids [$kidsStr] /Count ${kidPageIds.size} >>\nendobj\n")

        writer.writeXrefAndTrailer(offsets = offsets, totalObjects = nextObjId, rootObjId = 1)
        writer.flush()
      }
      if (outputFile.exists()) outputFile.delete()
      if (!tempOut.renameTo(outputFile)) {
        tempOut.copyTo(outputFile, overwrite = true)
        tempOut.delete()
      }
    } finally {
      if (tempOut.exists()) tempOut.delete()
    }
  }

  private data class PageCopySpec(
    val reader: PdfBinaryReader,
    val page: PdfBinaryReader.ResolvedPdfPage,
    val extraRotation: Int,
  )

  private fun writeAssembledPdf(
    specs: List<PageCopySpec>,
    outputFile: File,
    imageRecompressor: ((PdfVal.Stream) -> PdfVal.Stream)? = null,
    compressUncompressedStreams: Boolean = false,
  ) {
    outputFile.parentFile?.mkdirs()
    val tempOut = File(outputFile.parentFile, "${outputFile.name}.tmp_${System.nanoTime()}")
    try {
      BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
        val writer = StreamingPdfWriter(out)
        writer.writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")

        val offsets = LinkedHashMap<Int, Long>()
        var nextObjId = 3
        val pageObjIds = mutableListOf<Int>()

        // Per-reader object mapping so shared fonts/images within the same source PDF aren't duplicated
        val readerObjMaps = IdentityHashMapCompat<PdfBinaryReader, MutableMap<Int, Int>>()

        fun mapRef(reader: PdfBinaryReader, oldObjNum: Int): Int {
          val map = readerObjMaps.getOrPut(reader)
          map[oldObjNum]?.let { return it }
          val newId = nextObjId++
          map[oldObjNum] = newId
          val originalVal = reader.getObject(oldObjNum) ?: PdfVal.Null
          val remappedVal = rewriteValue(reader, originalVal, ::mapRef, imageRecompressor, compressUncompressedStreams)
          offsets[newId] = writer.bytesWritten
          writer.writeObjectHeader(newId)
          writer.writePdfValue(remappedVal)
          writer.writeAscii("\nendobj\n")
          return newId
        }

        for (spec in specs) {
          val pageId = nextObjId++
          pageObjIds.add(pageId)
          val origDict = spec.page.dict
          val outEntries = LinkedHashMap<String, PdfVal>()

          // Ensure inherited page properties are explicit
          outEntries["Type"] = PdfVal.Name("Page")
          outEntries["Parent"] = PdfVal.Ref(2, 0)
          outEntries["MediaBox"] = rewriteValue(spec.reader, spec.page.effectiveMediaBox, ::mapRef, imageRecompressor, compressUncompressedStreams)
          spec.page.effectiveCropBox?.let {
            outEntries["CropBox"] = rewriteValue(spec.reader, it, ::mapRef, imageRecompressor, compressUncompressedStreams)
          }
          spec.page.effectiveResources?.let {
            outEntries["Resources"] = rewriteValue(spec.reader, it, ::mapRef, imageRecompressor, compressUncompressedStreams)
          }
          val combinedRotate = ((spec.page.effectiveRotate + spec.extraRotation) % 360 + 360) % 360
          if (combinedRotate != 0) {
            outEntries["Rotate"] = PdfVal.Num(combinedRotate.toString(), combinedRotate.toDouble())
          }

          origDict.entries.forEach { (k, v) ->
            if (k !in setOf("Type", "Parent", "B", "MediaBox", "CropBox", "Resources", "Rotate")) {
              outEntries[k] = rewriteValue(spec.reader, v, ::mapRef, imageRecompressor, compressUncompressedStreams)
            }
          }

          offsets[pageId] = writer.bytesWritten
          writer.writeObjectHeader(pageId)
          writer.writePdfValue(PdfVal.Dict(outEntries))
          writer.writeAscii("\nendobj\n")
        }

        offsets[1] = writer.bytesWritten
        writer.writeObjectHeader(1)
        writer.writeAscii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        offsets[2] = writer.bytesWritten
        writer.writeObjectHeader(2)
        val kidsStr = pageObjIds.joinToString(" ") { "$it 0 R" }
        writer.writeAscii("<< /Type /Pages /Kids [$kidsStr] /Count ${pageObjIds.size} >>\nendobj\n")

        writer.writeXrefAndTrailer(offsets = offsets, totalObjects = nextObjId, rootObjId = 1)
        writer.flush()
      }
      if (outputFile.exists()) outputFile.delete()
      if (!tempOut.renameTo(outputFile)) {
        tempOut.copyTo(outputFile, overwrite = true)
        tempOut.delete()
      }
    } finally {
      if (tempOut.exists()) tempOut.delete()
    }
  }

  private fun rewriteValue(
    reader: PdfBinaryReader,
    value: PdfVal,
    mapRef: (PdfBinaryReader, Int) -> Int,
    imageRecompressor: ((PdfVal.Stream) -> PdfVal.Stream)?,
    compressUncompressedStreams: Boolean,
  ): PdfVal =
    when (value) {
      is PdfVal.Ref -> PdfVal.Ref(mapRef(reader, value.objNum), 0)
      is PdfVal.Arr -> PdfVal.Arr(
        value.items.map { rewriteValue(reader, it, mapRef, imageRecompressor, compressUncompressedStreams) },
      )
      is PdfVal.Dict -> {
        val out = LinkedHashMap<String, PdfVal>()
        value.entries.forEach { (k, v) ->
          if (k != "Parent" && k != "B") {
            out[k] = rewriteValue(reader, v, mapRef, imageRecompressor, compressUncompressedStreams)
          }
        }
        PdfVal.Dict(out)
      }
      is PdfVal.Stream -> {
        val candidate = if (imageRecompressor != null && (value.dict.entries["Subtype"] as? PdfVal.Name)?.name == "Image") {
          imageRecompressor(value)
        } else if (compressUncompressedStreams && !value.dict.entries.containsKey("Filter") && value.rawStreamBytes.size > 128) {
          val compressed = PdfBinaryReader.deflateBytes(value.rawStreamBytes)
          if (compressed.size + 20 < value.rawStreamBytes.size) {
            val newDict = LinkedHashMap(value.dict.entries)
            newDict["Filter"] = PdfVal.Name("FlateDecode")
            PdfVal.Stream(PdfVal.Dict(newDict), compressed)
          } else {
            value
          }
        } else {
          value
        }
        val rewrittenDict = rewriteValue(
          reader,
          candidate.dict,
          mapRef,
          imageRecompressor = null,
          compressUncompressedStreams = false,
        ) as PdfVal.Dict
        rewrittenDict.entries["Length"] = PdfVal.Num(candidate.rawStreamBytes.size.toString(), candidate.rawStreamBytes.size.toDouble())
        PdfVal.Stream(rewrittenDict, candidate.rawStreamBytes)
      }
      else -> value
    }

  private fun tryRecompressImageStream(
    reader: PdfBinaryReader,
    stream: PdfVal.Stream,
    maxImageDimPx: Int,
    jpegQuality: Int,
  ): PdfVal.Stream? {
    val dict = stream.dict.entries
    // Skip images with SMask / complex Decode / Mask / Indexed palette to avoid color shifts
    if (dict.containsKey("SMask") || dict.containsKey("Mask") || dict.containsKey("ImageMask")) return null
    val filterName = (dict["Filter"] as? PdfVal.Name)?.name
    if (filterName != "DCTDecode") return null

    val origLen = stream.rawStreamBytes.size
    if (origLen < 4096) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(stream.rawStreamBytes, 0, origLen, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (maxDim / (sample * 2) >= maxImageDimPx) sample *= 2
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = BitmapFactory.decodeByteArray(stream.rawStreamBytes, 0, origLen, decodeOpts) ?: return null
    val scaled = if (maxOf(bmp.width, bmp.height) > maxImageDimPx) {
      val ratio = maxImageDimPx.toFloat() / maxOf(bmp.width, bmp.height).toFloat()
      val dstW = (bmp.width * ratio).toInt().coerceAtLeast(1)
      val dstH = (bmp.height * ratio).toInt().coerceAtLeast(1)
      Bitmap.createScaledBitmap(bmp, dstW, dstH, true).also {
        if (it !== bmp) bmp.recycle()
      }
    } else {
      bmp
    }
    val outBaos = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(30, 95), outBaos)
    val finalW = scaled.width
    val finalH = scaled.height
    scaled.recycle()
    val candidateBytes = outBaos.toByteArray()
    if (candidateBytes.size >= (origLen * 0.92).toInt()) return null

    val newDict = LinkedHashMap(dict)
    newDict["Width"] = PdfVal.Num(finalW.toString(), finalW.toDouble())
    newDict["Height"] = PdfVal.Num(finalH.toString(), finalH.toDouble())
    newDict["ColorSpace"] = PdfVal.Name("DeviceRGB")
    newDict["BitsPerComponent"] = PdfVal.Num("8", 8.0)
    newDict["Filter"] = PdfVal.Name("DCTDecode")
    newDict.remove("DecodeParms")
    return PdfVal.Stream(PdfVal.Dict(newDict), candidateBytes)
  }

  private fun decodeOrientedBitmap(file: File, maxDimPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (maxDim / (sample * 2) >= maxDimPx) sample *= 2
    val decoded = BitmapFactory.decodeFile(
      file.absolutePath,
      BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null

    val orientation = runCatching {
      ExifInterface(file.absolutePath).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL,
      )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val degrees = when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> 90f
      ExifInterface.ORIENTATION_ROTATE_180 -> 180f
      ExifInterface.ORIENTATION_ROTATE_270 -> 270f
      else -> 0f
    }
    if (degrees == 0f) return decoded
    val m = Matrix().apply { postRotate(degrees) }
    val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
    if (rotated !== decoded) decoded.recycle()
    return rotated
  }

  private data class ImageBoxPlacement(
    val pageW: Float,
    val pageH: Float,
    val drawW: Float,
    val drawH: Float,
    val drawX: Float,
    val drawY: Float,
  )

  private class IdentityHashMapCompat<K : Any, V> {
    private val map = java.util.IdentityHashMap<K, V>()
    fun getOrPut(key: K): MutableMap<Int, Int> {
      @Suppress("UNCHECKED_CAST")
      val existing = map[key] as? MutableMap<Int, Int>
      if (existing != null) return existing
      val fresh = HashMap<Int, Int>()
      @Suppress("UNCHECKED_CAST")
      map[key] = fresh as V
      return fresh
    }
  }
}

private class StreamingPdfWriter(private val out: BufferedOutputStream) {
  var bytesWritten: Long = 0L
    private set

  fun writeAscii(text: String) {
    val b = text.toByteArray(Charsets.ISO_8859_1)
    out.write(b)
    bytesWritten += b.size
  }

  fun writeBytes(data: ByteArray) {
    out.write(data)
    bytesWritten += data.size
  }

  fun writeObjectHeader(objId: Int) {
    writeAscii("$objId 0 obj\n")
  }

  fun writePdfValue(v: PdfVal) {
    when (v) {
      is PdfVal.Null -> writeAscii("null")
      is PdfVal.Bool -> writeAscii(if (v.value) "true" else "false")
      is PdfVal.Num -> writeAscii(v.raw)
      is PdfVal.Name -> writeAscii("/${encodePdfName(v.name)}")
      is PdfVal.Str -> writeBytes(v.rawBytes)
      is PdfVal.Ref -> writeAscii("${v.objNum} ${v.genNum} R")
      is PdfVal.Arr -> {
        writeAscii("[")
        v.items.forEachIndexed { idx, item ->
          if (idx > 0) writeAscii(" ")
          writePdfValue(item)
        }
        writeAscii("]")
      }
      is PdfVal.Dict -> {
        writeAscii("<< ")
        v.entries.forEach { (k, child) ->
          writeAscii("/${encodePdfName(k)} ")
          writePdfValue(child)
          writeAscii(" ")
        }
        writeAscii(">>")
      }
      is PdfVal.Stream -> {
        writePdfValue(v.dict)
        writeAscii("\nstream\n")
        writeBytes(v.rawStreamBytes)
        writeAscii("\nendstream")
      }
    }
  }

  fun writeXrefAndTrailer(offsets: Map<Int, Long>, totalObjects: Int, rootObjId: Int) {
    val xrefStart = bytesWritten
    writeAscii("xref\n")
    writeAscii("0 $totalObjects\n")
    writeAscii("0000000000 65535 f \n")
    for (id in 1 until totalObjects) {
      val off = offsets[id] ?: 0L
      val line = String.format(java.util.Locale.US, "%010d 00000 n \n", off)
      writeAscii(line)
    }
    writeAscii("trailer\n<< /Size $totalObjects /Root $rootObjId 0 R >>\n")
    writeAscii("startxref\n$xrefStart\n%%EOF\n")
  }

  fun flush() {
    out.flush()
  }

  private fun encodePdfName(name: String): String {
    val sb = StringBuilder(name.length)
    name.forEach { ch ->
      val code = ch.code
      if (code in 33..126 && ch !in setOf('#', '/', '(', ')', '<', '>', '[', ']', '{', '}', '%')) {
        sb.append(ch)
      } else {
        sb.append('#')
        sb.append(String.format(java.util.Locale.US, "%02X", code and 0xFF))
      }
    }
    return sb.toString()
  }
}

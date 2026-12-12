package red.line.studentsuite.core.export.ooxml

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.StatFs
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import red.line.studentsuite.core.export.domain.PdfTextDirectionHint

internal object OoxmlCommon {

  fun escapeXml(input: String): String {
    if (input.isEmpty()) return ""
    val sb = StringBuilder(input.length + 16)
    for (ch in input) {
      when (ch) {
        '&' -> sb.append("&amp;")
        '<' -> sb.append("&lt;")
        '>' -> sb.append("&gt;")
        '"' -> sb.append("&quot;")
        '\'' -> sb.append("&apos;")
        else -> {
          val code = ch.code
          if (code == 0x9 || code == 0xA || code == 0xD || code >= 0x20) {
            sb.append(ch)
          }
        }
      }
    }
    return sb.toString()
  }

  fun argbToRgbHex(argb: Long, fallback: String = "0F172A"): String {
    if (argb == 0L) return fallback
    val rgb = (argb and 0xFFFFFFL)
    return "%06X".format(java.util.Locale.US, rgb)
  }

  fun containsRtlScript(text: String): Boolean =
    text.any { isRtlChar(it) }

  fun isRtlChar(ch: Char): Boolean =
    ch in '\u0600'..'\u06FF' ||
      ch in '\u0750'..'\u077F' ||
      ch in '\u08A0'..'\u08FF' ||
      ch in '\uFB50'..'\uFDFF' ||
      ch in '\uFE70'..'\uFEFF' ||
      ch in '\u0590'..'\u05FF'

  fun isAsciiLatinChar(ch: Char): Boolean =
    ch in 'A'..'Z' || ch in 'a'..'z'

  fun isStrongRtlParagraph(text: String, hint: PdfTextDirectionHint): Boolean =
    when (hint) {
      PdfTextDirectionHint.RTL -> true
      PdfTextDirectionHint.LTR -> false
      PdfTextDirectionHint.AUTO -> containsRtlScript(text)
    }

  data class BiDiRun(
    val text: String,
    val isRtl: Boolean,
  )

  /**
   * Splits mixed Persian/English text into contiguous directional runs so OOXML readers
   * (Word, PowerPoint, LibreOffice) shape Persian runs as `rtl="1"` / `<w:rtl/>` with
   * complex-script font and keep embedded English tokens / ASCII identifiers properly ordered.
   */
  fun splitBiDiRuns(text: String, paragraphRtl: Boolean): List<BiDiRun> {
    if (text.isEmpty()) return listOf(BiDiRun("", paragraphRtl))
    val runs = mutableListOf<BiDiRun>()
    val current = StringBuilder()
    var currentRtl: Boolean? = null

    fun flush() {
      if (current.isNotEmpty()) {
        runs.add(BiDiRun(current.toString(), currentRtl ?: paragraphRtl))
        current.setLength(0)
      }
    }

    var idx = 0
    while (idx < text.length) {
      val ch = text[idx]
      val nextStrongRtl = when {
        isRtlChar(ch) -> true
        isAsciiLatinChar(ch) -> false
        ch in '\u06F0'..'\u06F9' || ch in '\u0660'..'\u0669' -> paragraphRtl
        ch in '0'..'9' -> {
          // Keep ASCII digits attached to surrounding run or follow paragraph direction
          currentRtl ?: lookaheadStrongRtl(text, idx + 1, paragraphRtl)
        }
        else -> {
          // Neutral punctuation/whitespace: stay inside current run unless we're inside an LTR phrase followed by RTL
          val prevRtl = currentRtl ?: paragraphRtl
          if (!prevRtl) {
            val upcoming = lookaheadStrongRtl(text, idx + 1, paragraphRtl)
            if (upcoming && (ch == '،' || ch == '؛' || ch == '؟' || ch == '\n')) true
            else if (upcoming && isTrailingDelimiterBeforeRtl(text, idx)) true
            else false
          } else {
            prevRtl
          }
        }
      }

      if (currentRtl == null) {
        currentRtl = nextStrongRtl
      } else if (nextStrongRtl != currentRtl) {
        flush()
        currentRtl = nextStrongRtl
      }
      current.append(ch)
      idx++
    }
    flush()
    return if (runs.isEmpty()) listOf(BiDiRun("", paragraphRtl)) else runs
  }

  private fun isTrailingDelimiterBeforeRtl(text: String, index: Int): Boolean {
    val ch = text[index]
    if (!ch.isWhitespace() && ch != ',' && ch != '.' && ch != ':' && ch != ')' && ch != ']') return false
    for (j in (index + 1) until text.length) {
      val ahead = text[j]
      if (isRtlChar(ahead)) return true
      if (isAsciiLatinChar(ahead) || ahead in '0'..'9') return false
    }
    return true
  }

  private fun lookaheadStrongRtl(text: String, startIdx: Int, fallback: Boolean): Boolean {
    for (i in startIdx until text.length) {
      val ch = text[i]
      if (isRtlChar(ch)) return true
      if (isAsciiLatinChar(ch)) return false
    }
    return fallback
  }

  fun hasMinimumFreeSpace(dir: File, minBytes: Long = 512L * 1024L): Boolean =
    runCatching {
      val stat = StatFs(dir.absolutePath)
      val statTotal = stat.totalBytes
      val freeBytes = if (statTotal > 0L) stat.availableBytes else dir.usableSpace
      if (statTotal == 0L && freeBytes <= 0L) true else freeBytes >= minBytes
    }.getOrDefault(true)

  fun writeZipEntryUtf8(zos: ZipOutputStream, entryName: String, xmlContent: String) {
    zos.putNextEntry(ZipEntry(entryName))
    zos.write(xmlContent.toByteArray(Charsets.UTF_8))
    zos.closeEntry()
  }

  fun writeZipEntryFileStreamed(zos: ZipOutputStream, entryName: String, file: File) {
    zos.putNextEntry(ZipEntry(entryName))
    FileInputStream(file).use { input ->
      val buf = ByteArray(16 * 1024)
      while (true) {
        val read = input.read(buf)
        if (read < 0) break
        zos.write(buf, 0, read)
      }
    }
    zos.closeEntry()
  }

  data class PreparedMediaImage(
    val zipFileName: String,
    val extension: String,
    val contentType: String,
    val widthPx: Int,
    val heightPx: Int,
    val bytes: ByteArray? = null,
    val sourceFile: File? = null,
  ) {
    fun writeTo(out: OutputStream) {
      if (bytes != null) {
        out.write(bytes)
      } else if (sourceFile != null && sourceFile.exists()) {
        FileInputStream(sourceFile).use { input ->
          val buf = ByteArray(16 * 1024)
          while (true) {
            val read = input.read(buf)
            if (read < 0) break
            out.write(buf, 0, read)
          }
        }
      }
    }
  }

  fun prepareImageForOoxml(
    localPath: String,
    targetIndex: Int,
    maxDimensionPx: Int = 1600,
  ): PreparedMediaImage? {
    val file = File(localPath)
    if (!file.exists() || !file.isFile || file.length() <= 0L) return null

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val origW = bounds.outWidth
    val origH = bounds.outHeight
    if (origW <= 0 || origH <= 0) return null

    val lowerExt = file.extension.lowercase()
    val canStreamDirectly = (lowerExt == "jpg" || lowerExt == "jpeg" || lowerExt == "png") &&
      maxOf(origW, origH) <= maxDimensionPx &&
      file.length() <= 2L * 1024L * 1024L

    if (canStreamDirectly) {
      val ext = if (lowerExt == "jpeg") "jpg" else lowerExt
      val mime = if (ext == "png") "image/png" else "image/jpeg"
      return PreparedMediaImage(
        zipFileName = "image$targetIndex.$ext",
        extension = ext,
        contentType = mime,
        widthPx = origW,
        heightPx = origH,
        sourceFile = file,
      )
    }

    var sampleSize = 1
    val maxOrig = maxOf(origW, origH)
    while (maxOrig / (sampleSize * 2) >= maxDimensionPx) {
      sampleSize *= 2
    }
    val decoded = BitmapFactory.decodeFile(
      file.absolutePath,
      BitmapFactory.Options().apply { inSampleSize = sampleSize },
    ) ?: return null

    val outBytes = ByteArrayOutputStream()
    val usePng = lowerExt == "png"
    decoded.compress(
      if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
      86,
      outBytes,
    )
    val w = decoded.width
    val h = decoded.height
    decoded.recycle()

    val ext = if (usePng) "png" else "jpg"
    val mime = if (usePng) "image/png" else "image/jpeg"
    return PreparedMediaImage(
      zipFileName = "image$targetIndex.$ext",
      extension = ext,
      contentType = mime,
      widthPx = w,
      heightPx = h,
      bytes = outBytes.toByteArray(),
    )
  }

  fun validateSafeZipEntryName(rawName: String): String {
    val normalized = rawName.replace('\\', '/')
    if (normalized.isBlank() || normalized.startsWith('/') || normalized.split('/').any { it == ".." }) {
      throw SecurityException("Unsafe OOXML ZIP entry path: $rawName")
    }
    return normalized
  }
}

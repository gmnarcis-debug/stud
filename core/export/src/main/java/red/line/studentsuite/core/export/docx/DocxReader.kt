package red.line.studentsuite.core.export.docx

import android.content.Context
import android.net.Uri
import android.util.Xml
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.AcademicChapter
import red.line.studentsuite.core.export.domain.AcademicDocumentType
import red.line.studentsuite.core.export.domain.AcademicResearchDocument
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.ooxml.OoxmlCommon

data class ImportedDocxResult(
  val document: AcademicResearchDocument,
  val extractedParagraphCount: Int,
  val extractedTableCount: Int,
  val limitationNotice: LocalizedText,
)

class DocxReader(
  private val context: Context,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) {

  suspend fun importFromUri(
    uri: Uri,
    fallbackTitle: String = "Imported DOCX",
  ): AppResult<ImportedDocxResult> =
    withContext(dispatchers.io) {
      runCatching {
        val stream = context.contentResolver.openInputStream(uri)
          ?: throw IllegalStateException("Cannot open selected DOCX stream")
        var documentXmlBytes: ByteArray? = null

        stream.use { raw ->
          ZipInputStream(raw).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
              val safeName = OoxmlCommon.validateSafeZipEntryName(entry.name)
              if (!entry.isDirectory && safeName == "word/document.xml") {
                documentXmlBytes = readBoundedBytes(zis, MAX_DOCUMENT_XML_BYTES)
                break
              }
              zis.closeEntry()
              entry = zis.nextEntry
            }
          }
        }

        val xmlBytes = documentXmlBytes
          ?: throw IllegalArgumentException("Missing word/document.xml inside DOCX archive")
        parseDocumentXml(xmlBytes, fallbackTitle)
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = {
          AppResult.Error(
            AppError.Storage(
              message = LocalizedText(
                "خواندن فایل DOCX ناموفق بود: ${it.localizedMessage ?: "فرمت نامعتبر"}",
                "Failed to read DOCX file: ${it.localizedMessage ?: "Invalid archive"}",
              ),
              cause = it,
            ),
          )
        },
      )
    }

  private fun parseDocumentXml(
    xmlBytes: ByteArray,
    fallbackTitle: String,
  ): ImportedDocxResult {
    val parser = Xml.newPullParser().apply {
      setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
      setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
    }

    var title = ""
    val chapters = mutableListOf<AcademicChapter>()
    var currentChapterTitle = "بخش اول"
    val currentBlocks = mutableListOf<NotebookExportBlock>()
    var paragraphCount = 0
    var tableCount = 0

    var inParagraph = false
    var inTable = false
    var inRow = false
    var inCell = false
    var paragraphStyle = ""
    val pText = StringBuilder()
    val currentTableRows = mutableListOf<List<String>>()
    val currentRowCells = mutableListOf<String>()
    val cellText = StringBuilder()

    fun flushChapter() {
      if (currentBlocks.isNotEmpty()) {
        chapters.add(
          AcademicChapter(
            title = currentChapterTitle.ifBlank { "بخش ${chapters.size + 1}" },
            bodyBlocks = currentBlocks.toList(),
          ),
        )
        currentBlocks.clear()
      }
    }

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      val name = parser.name.orEmpty()
      when (event) {
        XmlPullParser.START_TAG -> when {
          name == "w:tbl" || name == "tbl" -> {
            inTable = true
            currentTableRows.clear()
          }
          inTable && (name == "w:tr" || name == "tr") -> {
            inRow = true
            currentRowCells.clear()
          }
          inRow && (name == "w:tc" || name == "tc") -> {
            inCell = true
            cellText.setLength(0)
          }
          name == "w:p" || name == "p" -> {
            inParagraph = true
            paragraphStyle = ""
            pText.setLength(0)
          }
          inParagraph && (name == "w:pStyle" || name == "pStyle") -> {
            paragraphStyle = parser.getAttributeValue(null, "w:val")
              ?: parser.getAttributeValue(null, "val").orEmpty()
          }
          inParagraph && (name == "w:t" || name == "t" || name == "m:t") -> {
            val txt = parser.nextText()
            if (inCell) cellText.append(txt) else pText.append(txt)
          }
        }
        XmlPullParser.END_TAG -> when {
          name == "w:p" || name == "p" -> {
            if (inCell) {
              if (cellText.isNotEmpty() && !cellText.endsWith("\n")) {
                cellText.append(" ")
              }
            } else {
              val line = pText.toString().trim()
              if (line.isNotEmpty()) {
                paragraphCount++
                when {
                  title.isBlank() && (paragraphStyle.equals("Title", true) || paragraphCount == 1) -> {
                    title = line
                  }
                  paragraphStyle.startsWith("Heading1", true) || paragraphStyle.equals("heading 1", true) -> {
                    flushChapter()
                    currentChapterTitle = line
                  }
                  paragraphStyle.startsWith("Heading", true) -> {
                    currentBlocks.add(NotebookExportBlock.Heading(text = line, level = 2))
                  }
                  else -> {
                    currentBlocks.add(NotebookExportBlock.Paragraph(text = line))
                  }
                }
              }
            }
            inParagraph = false
          }
          inRow && (name == "w:tc" || name == "tc") -> {
            currentRowCells.add(cellText.toString().trim())
            inCell = false
          }
          inTable && (name == "w:tr" || name == "tr") -> {
            if (currentRowCells.any { it.isNotBlank() }) {
              currentTableRows.add(currentRowCells.toList())
            }
            inRow = false
          }
          name == "w:tbl" || name == "tbl" -> {
            if (currentTableRows.isNotEmpty()) {
              tableCount++
              currentBlocks.add(NotebookExportBlock.Table(currentTableRows.toList()))
            }
            inTable = false
          }
        }
      }
      event = parser.next()
    }
    flushChapter()

    if (chapters.isEmpty()) {
      chapters.add(
        AcademicChapter(
          title = if (title.isNotBlank()) title else fallbackTitle,
          bodyBlocks = emptyList(),
        ),
      )
    }

    val resolvedDoc = AcademicResearchDocument(
      title = title.ifBlank { fallbackTitle },
      chapters = chapters,
      documentType = AcademicDocumentType.RESEARCH,
    )

    return ImportedDocxResult(
      document = resolvedDoc,
      extractedParagraphCount = paragraphCount,
      extractedTableCount = tableCount,
      limitationNotice = LocalizedText(
        fa = "متن، تیترها و جدول‌های اصلی فایل DOCX ($paragraphCount بند، $tableCount جدول) وارد شدند. اشیای پیچیده Word مانند SmartArt یا چیدمان شناور منتقل نمی‌شوند.",
        en = "Imported core DOCX text, headings & tables ($paragraphCount paragraphs, $tableCount tables). Complex Word layouts (SmartArt, floating boxes) are omitted.",
      ),
    )
  }

  private fun readBoundedBytes(zis: ZipInputStream, maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (true) {
      val r = zis.read(buf)
      if (r < 0) break
      total += r
      if (total > maxBytes) throw IllegalStateException("DOCX XML exceeds safe memory bound")
      out.write(buf, 0, r)
    }
    return out.toByteArray()
  }

  companion object {
    private const val MAX_DOCUMENT_XML_BYTES = 16 * 1024 * 1024
  }
}

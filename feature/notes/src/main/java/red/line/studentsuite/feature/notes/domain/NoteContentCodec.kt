package red.line.studentsuite.feature.notes.domain

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.domain.NotebookExportDocument
import red.line.studentsuite.core.export.domain.NotebookExportPage
import red.line.studentsuite.core.export.domain.PdfFontStyleHint
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.PdfTextDirectionHint

object NoteContentCodec {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun encodeBlocks(blocks: List<NoteBlock>): String =
    runCatching { json.encodeToString(blocks) }.getOrDefault("[]")

  fun decodeBlocks(
    rawJson: String,
    fallbackPlainText: String = "",
  ): List<NoteBlock> {
    if (rawJson.isBlank() || rawJson.trim() == "[]") {
      return if (fallbackPlainText.isNotBlank()) {
        listOf(NoteBlock.TextBlock(text = fallbackPlainText))
      } else {
        listOf(NoteBlock.TextBlock())
      }
    }
    return runCatching {
      val parsed = json.decodeFromString<List<NoteBlock>>(rawJson)
      parsed.ifEmpty { listOf(NoteBlock.TextBlock()) }
    }.getOrElse {
      if (fallbackPlainText.isNotBlank()) {
        listOf(NoteBlock.TextBlock(text = fallbackPlainText))
      } else {
        listOf(NoteBlock.TextBlock())
      }
    }
  }

  fun extractPlainText(blocks: List<NoteBlock>): String =
    blocks.mapNotNull { block ->
      when (block) {
        is NoteBlock.TextBlock -> block.text.takeIf { it.isNotBlank() }
        is NoteBlock.TableBlock -> block.rows
          .joinToString(" | ") { row -> row.joinToString(", ") }
          .takeIf { it.isNotBlank() }
        is NoteBlock.FormulaBlock -> block.expression.takeIf { it.isNotBlank() }
        is NoteBlock.CalloutBlock -> block.text.takeIf { it.isNotBlank() }
        is NoteBlock.ImageBlock -> block.caption.takeIf { it.isNotBlank() }
        is NoteBlock.DateStampBlock -> block.label.takeIf { it.isNotBlank() }
      }
    }.joinToString("\n").trim()

  fun toExportDocument(
    notebook: NotebookItem,
    pages: List<NotebookPageItem>,
    courseName: String = "",
    semesterName: String = "",
  ): NotebookExportDocument {
    val exportPages = pages.sortedBy { it.pageOrder }.mapIndexed { idx, page ->
      var numberedCounter = 0
      val exportBlocks = page.blocks.map { block ->
        when (block) {
          is NoteBlock.TextBlock -> {
            val dirHint = when (block.direction) {
              NoteTextDirection.AUTO -> PdfTextDirectionHint.AUTO
              NoteTextDirection.RTL -> PdfTextDirectionHint.RTL
              NoteTextDirection.LTR -> PdfTextDirectionHint.LTR
            }
            val alignHint = when (block.alignment) {
              NoteTextAlignment.START -> PdfTextAlignmentHint.START
              NoteTextAlignment.CENTER -> PdfTextAlignmentHint.CENTER
              NoteTextAlignment.END -> PdfTextAlignmentHint.END
            }
            val fontHint = when (block.fontChoice) {
              NoteFontChoice.SYSTEM_PERSIAN -> PdfFontStyleHint.PERSIAN_SANS
              NoteFontChoice.LATIN_SANS -> PdfFontStyleHint.LATIN_SANS
              NoteFontChoice.MONOSPACE -> PdfFontStyleHint.MONOSPACE
            }
            when (block.style) {
              NoteTextStyle.HEADING -> {
                numberedCounter = 0
                NotebookExportBlock.Heading(
                  text = block.text,
                  level = 1,
                  direction = dirHint,
                )
              }
              NoteTextStyle.SUBHEADING -> {
                numberedCounter = 0
                NotebookExportBlock.Heading(
                  text = block.text,
                  level = 2,
                  direction = dirHint,
                )
              }
              NoteTextStyle.BODY -> {
                val number = if (block.listStyle == NoteListStyle.NUMBERED) {
                  numberedCounter += 1
                  numberedCounter
                } else {
                  numberedCounter = 0
                  null
                }
                NotebookExportBlock.Paragraph(
                  text = block.text,
                  isBullet = block.listStyle == NoteListStyle.BULLET,
                  indexNumber = number,
                  bold = block.bold,
                  italic = block.italic,
                  underline = block.underline,
                  strikethrough = block.strikethrough,
                  fontSizePt = block.fontSizeSp.toFloat(),
                  direction = dirHint,
                  alignment = alignHint,
                  textColorHex = block.textColorHex,
                  fontStyle = fontHint,
                  indentLevel = block.indentLevel,
                )
              }
            }
          }
          is NoteBlock.TableBlock -> {
            numberedCounter = 0
            NotebookExportBlock.Table(rows = block.rows)
          }
          is NoteBlock.FormulaBlock -> {
            numberedCounter = 0
            NotebookExportBlock.Formula(expression = block.expression)
          }
          is NoteBlock.CalloutBlock -> {
            numberedCounter = 0
            NotebookExportBlock.Callout(kind = block.kind.label.fa, text = block.text)
          }
          is NoteBlock.ImageBlock -> {
            numberedCounter = 0
            NotebookExportBlock.ImageRef(localPath = block.localPath, caption = block.caption)
          }
          is NoteBlock.DateStampBlock -> {
            numberedCounter = 0
            NotebookExportBlock.DatePageStamp(label = block.label)
          }
        }
      }
      NotebookExportPage(
        pageNumber = idx + 1,
        title = page.title,
        blocks = exportBlocks,
      )
    }

    return NotebookExportDocument(
      notebookId = notebook.id.toString(),
      title = notebook.title,
      courseName = courseName,
      semesterName = semesterName,
      pages = exportPages,
    )
  }
}

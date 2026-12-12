package red.line.studentsuite.core.export.domain

import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder

enum class ExportFormat(
  val extension: String,
  val mimeType: String,
  val label: LocalizedText,
) {
  PDF(
    extension = "pdf",
    mimeType = "application/pdf",
    label = LocalizedText("PDF استاندارد", "Standard PDF"),
  ),
  DOCX(
    extension = "docx",
    mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    label = LocalizedText("سند Word (DOCX)", "Word Document (DOCX)"),
  ),
  XLSX(
    extension = "xlsx",
    mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    label = LocalizedText("کاربرگ Excel (XLSX)", "Excel Workbook (XLSX)"),
  ),
  PPTX(
    extension = "pptx",
    mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    label = LocalizedText("ارائه PowerPoint (PPTX)", "PowerPoint Deck (PPTX)"),
  ),
}

enum class PdfPageSize(
  val widthPt: Int,
  val heightPt: Int,
  val label: LocalizedText,
) {
  A4(595, 842, LocalizedText("A4 استاندارد", "A4 Standard")),
  A5(420, 595, LocalizedText("A5 کتابی", "A5 Compact")),
  LETTER(612, 792, LocalizedText("Letter", "US Letter")),
}

enum class PdfOrientation(val label: LocalizedText) {
  PORTRAIT(LocalizedText("عمودی", "Portrait")),
  LANDSCAPE(LocalizedText("افقی", "Landscape")),
}

enum class PdfTextDirectionHint {
  AUTO,
  RTL,
  LTR,
}

enum class PdfTextAlignmentHint {
  START,
  CENTER,
  END,
}

enum class PdfFontStyleHint {
  PERSIAN_SANS,
  LATIN_SANS,
  MONOSPACE,
}

data class PdfExportOptions(
  val pageSize: PdfPageSize = PdfPageSize.A4,
  val orientation: PdfOrientation = PdfOrientation.PORTRAIT,
  val marginPt: Int = 42,
  val baseFontSizePt: Float = 12f,
  val showPageNumbers: Boolean = true,
  val showHeader: Boolean = true,
  val showFooter: Boolean = true,
  val showGeneratedDate: Boolean = true,
  val customHeaderText: String = "",
  val author: String = "Student Suite",
  val lineSpacingMultiplier: Float = 1.15f,
  val paragraphSpacingAfterPt: Float = 6f,
) {
  fun effectivePageWidthPt(): Int =
    if (orientation == PdfOrientation.LANDSCAPE) pageSize.heightPt else pageSize.widthPt

  fun effectivePageHeightPt(): Int =
    if (orientation == PdfOrientation.LANDSCAPE) pageSize.widthPt else pageSize.heightPt
}

sealed interface NotebookExportBlock {
  data class Heading(
    val text: String,
    val level: Int = 1,
    val direction: PdfTextDirectionHint = PdfTextDirectionHint.AUTO,
  ) : NotebookExportBlock

  data class Paragraph(
    val text: String,
    val isBullet: Boolean = false,
    val indexNumber: Int? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val fontSizePt: Float? = null,
    val direction: PdfTextDirectionHint = PdfTextDirectionHint.AUTO,
    val alignment: PdfTextAlignmentHint = PdfTextAlignmentHint.START,
    val textColorHex: Long = 0L,
    val fontStyle: PdfFontStyleHint = PdfFontStyleHint.PERSIAN_SANS,
    val indentLevel: Int = 0,
  ) : NotebookExportBlock

  data class Table(val rows: List<List<String>>) : NotebookExportBlock
  data class Formula(val expression: String) : NotebookExportBlock
  data class Callout(val kind: String, val text: String) : NotebookExportBlock
  data class ImageRef(val localPath: String, val caption: String = "") : NotebookExportBlock
  data class DatePageStamp(val label: String) : NotebookExportBlock
}

data class NotebookExportPage(
  val pageNumber: Int,
  val title: String,
  val blocks: List<NotebookExportBlock>,
)

data class NotebookExportDocument(
  val notebookId: String,
  val title: String,
  val courseName: String = "",
  val semesterName: String = "",
  val pages: List<NotebookExportPage>,
) {
  fun toPlainText(): String = buildString {
    appendLine(title)
    if (courseName.isNotBlank() || semesterName.isNotBlank()) {
      appendLine(listOf(courseName, semesterName).filter { it.isNotBlank() }.joinToString(" • "))
    }
    appendLine("================================")
    pages.forEach { page ->
      appendLine()
      appendLine("--- ${page.pageNumber}. ${page.title} ---")
      page.blocks.forEach { block ->
        when (block) {
          is NotebookExportBlock.Heading -> {
            val prefix = if (block.level <= 1) "# " else "## "
            appendLine("$prefix${block.text}")
          }
          is NotebookExportBlock.Paragraph -> {
            when {
              block.isBullet -> appendLine("• ${block.text}")
              block.indexNumber != null -> appendLine("${block.indexNumber}. ${block.text}")
              else -> appendLine(block.text)
            }
          }
          is NotebookExportBlock.Table -> {
            block.rows.forEach { row ->
              appendLine("| ${row.joinToString(" | ")} |")
            }
          }
          is NotebookExportBlock.Formula -> appendLine("[Formula] ${block.expression}")
          is NotebookExportBlock.Callout -> appendLine("[${block.kind}] ${block.text}")
          is NotebookExportBlock.ImageRef -> appendLine(
            if (block.caption.isNotBlank()) "[Image: ${block.caption}]" else "[Image Attachment]",
          )
          is NotebookExportBlock.DatePageStamp -> appendLine(block.label)
        }
      }
    }
  }.trim()
}

data class AcademicChapter(
  val title: String,
  val bodyBlocks: List<NotebookExportBlock>,
)

enum class AcademicDocumentType(
  val labelFa: String,
  val labelEn: String,
) {
  RESEARCH("تحقیق دانشگاهی", "Academic Research"),
  ARTICLE("مقاله علمی", "Scientific Article"),
  REPORT("گزارش پروژه / آزمایشگاه", "Project / Lab Report"),
  LETTER("نامه رسمی دانشگاهی", "Formal Letter"),
}

data class AcademicResearchDocument(
  val title: String,
  val subtitle: String = "",
  val studentName: String = "",
  val professorName: String = "",
  val courseName: String = "",
  val universityName: String = "",
  val academicYear: String = "",
  val abstractText: String = "",
  val includeTableOfContents: Boolean = true,
  val chapters: List<AcademicChapter> = emptyList(),
  val references: List<String> = emptyList(),
  val footnotes: List<String> = emptyList(),
  val documentType: AcademicDocumentType = AcademicDocumentType.RESEARCH,
  val recipientLine: String = "",
)

data class ExportRequest(
  val sourceId: String,
  val title: String,
  val format: ExportFormat,
  val targetFolder: WorkspaceFolder = WorkspaceFolder.PDFS,
  val notebookDocument: NotebookExportDocument? = null,
  val pdfOptions: PdfExportOptions = PdfExportOptions(),
  val plainTextContent: String? = null,
  val academicDocument: AcademicResearchDocument? = null,
  val presentationDocument: PresentationExportDocument? = null,
  val workbookDocument: SpreadsheetWorkbookExport? = null,
  val targetUriString: String? = null,
)

sealed interface ExportStatus {
  data object Idle : ExportStatus
  data object Preparing : ExportStatus
  data class Completed(val outputPath: String) : ExportStatus
  data class EngineScheduled(val format: ExportFormat, val notice: LocalizedText) : ExportStatus
  data class Failed(val error: AppError) : ExportStatus
}

interface DocumentExportEngine {
  val supportedFormat: ExportFormat
  val isImplemented: Boolean

  suspend fun export(request: ExportRequest): ExportStatus
}

package red.line.studentsuite.feature.documents.domain

import android.content.Intent
import android.net.Uri
import java.util.UUID
import kotlinx.serialization.Serializable
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.AcademicChapter
import red.line.studentsuite.core.export.domain.AcademicDocumentType
import red.line.studentsuite.core.export.domain.AcademicResearchDocument
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.export.domain.PdfOrientation
import red.line.studentsuite.core.export.domain.PdfPageSize

@Serializable
data class AcademicChapterDraft(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "",
  val bodyText: String = "",
)

@Serializable
data class DocumentProject(
  val id: String = UUID.randomUUID().toString(),
  val documentType: AcademicDocumentType = AcademicDocumentType.RESEARCH,
  val title: String = "",
  val subtitle: String = "",
  val recipientLine: String = "",
  val studentName: String = "",
  val professorName: String = "",
  val courseName: String = "",
  val universityName: String = "",
  val academicYear: String = "",
  val abstractText: String = "",
  val includeTableOfContents: Boolean = true,
  val chapters: List<AcademicChapterDraft> = listOf(
    AcademicChapterDraft(title = "فصل اول: مقدمه و بیان مسأله", bodyText = ""),
  ),
  val referencesText: String = "",
  val footnotesText: String = "",
  val pageSize: PdfPageSize = PdfPageSize.A4,
  val orientation: PdfOrientation = PdfOrientation.PORTRAIT,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
) {
  fun toAcademicResearchDocument(): AcademicResearchDocument =
    AcademicResearchDocument(
      title = title.trim(),
      subtitle = subtitle.trim(),
      recipientLine = recipientLine.trim(),
      studentName = studentName.trim(),
      professorName = professorName.trim(),
      courseName = courseName.trim(),
      universityName = universityName.trim(),
      academicYear = academicYear.trim(),
      abstractText = abstractText.trim(),
      includeTableOfContents = includeTableOfContents && documentType != AcademicDocumentType.LETTER,
      documentType = documentType,
      chapters = chapters.filter { it.title.isNotBlank() || it.bodyText.isNotBlank() }.map { ch ->
        val paragraphs = ch.bodyText
          .split("\n")
          .map { it.trimEnd() }
          .filter { it.isNotBlank() }
          .map { line ->
            when {
              line.startsWith("- ") || line.startsWith("• ") ->
                NotebookExportBlock.Paragraph(text = line.drop(2).trim(), isBullet = true)
              line.startsWith("## ") ->
                NotebookExportBlock.Heading(text = line.drop(3).trim(), level = 2)
              else -> NotebookExportBlock.Paragraph(text = line)
            }
          }
        AcademicChapter(
          title = ch.title.trim().ifBlank { "بخش بدون عنوان" },
          bodyBlocks = paragraphs,
        )
      },
      references = referencesText.lines().map { it.trim() }.filter { it.isNotBlank() },
      footnotes = footnotesText.lines().map { it.trim() }.filter { it.isNotBlank() },
    )
}

enum class DocumentSortOption(val label: LocalizedText) {
  RECENT(LocalizedText("جدیدترین", "Recent")),
  TITLE(LocalizedText("عنوان", "Title")),
  TYPE(LocalizedText("نوع سند", "Type")),
}

data class DocxImportSummary(
  val project: DocumentProject,
  val limitationNotice: LocalizedText,
)

data class DocumentsCapabilities(
  val items: List<LocalizedText> = listOf(
    LocalizedText("قالب‌های آماده تحقیق، مقاله، گزارش و نامه", "Academic Templates (Research, Article, Report, Letter)"),
    LocalizedText("مشخصات دانشجو، استاد، دانشگاه و چکیده", "Student, Professor & University Metadata"),
    LocalizedText("فصل‌بندی، فهرست مطالب، پاورقی و منابع", "Chapters, Auto TOC, Footnotes & References"),
    LocalizedText("خروجی واقعی DOCX استاندارد (Word)", "Real Editable Word (DOCX) Export"),
    LocalizedText("خروجی PDF استاندارد با مدل یکپارچه", "Real PDF Export from Unified Model"),
  ),
  val docxContractReady: Boolean,
  val docxEngineImplemented: Boolean = false,
  val pdfEngineImplemented: Boolean = false,
)

object AcademicDocumentTemplates {
  fun createFromType(type: AcademicDocumentType): DocumentProject {
    val now = System.currentTimeMillis()
    return when (type) {
      AcademicDocumentType.RESEARCH -> DocumentProject(
        documentType = type,
        title = "تحقیق کلاسی جدید",
        subtitle = "پژوهش درس تخصصی",
        includeTableOfContents = true,
        abstractText = "در این پژوهش، مبانی نظری و کاربردی موضوع مورد بررسی قرار گرفته و نتایج ارزیابی می‌شوند.",
        chapters = listOf(
          AcademicChapterDraft(title = "فصل اول: مقدمه و بیان مسأله", bodyText = "مقدمه و اهمیت موضوع پژوهش در این بخش شرح داده می‌شود."),
          AcademicChapterDraft(title = "فصل دوم: پیشینه و مبانی نظری", bodyText = "- مرور ادبیات پژوهش\n- مفاهیم پایه و تعاریف کلیدی"),
          AcademicChapterDraft(title = "فصل سوم: جمع‌بندی و نتیجه‌گیری", bodyText = "یافته‌های اصلی و پیشنهادها برای مطالعات آینده."),
        ),
        createdAtMillis = now,
        updatedAtMillis = now,
      )
      AcademicDocumentType.ARTICLE -> DocumentProject(
        documentType = type,
        title = "مقاله علمی جدید",
        subtitle = "چکیده و ساختار استاندارد مقاله",
        includeTableOfContents = true,
        abstractText = "چکیده مقاله علمی در حدود ۱۵۰ تا ۲۵۰ کلمه شامل هدف، روش، یافته و نتیجه‌گیری.",
        chapters = listOf(
          AcademicChapterDraft(title = "۱. مقدمه", bodyText = "طرح مسأله و هدف مطالعه."),
          AcademicChapterDraft(title = "۲. روش تحقیق", bodyText = "شرح داده‌ها، ابزارها و معیارهای ارزیابی."),
          AcademicChapterDraft(title = "۳. نتایج و بحث", bodyText = "تحلیل نتایج به‌دست‌آمده و مقایسه با کارهای پیشین."),
          AcademicChapterDraft(title = "۴. نتیجه‌گیری", bodyText = "جمع‌بندی نهایی مقاله."),
        ),
        createdAtMillis = now,
        updatedAtMillis = now,
      )
      AcademicDocumentType.REPORT -> DocumentProject(
        documentType = type,
        title = "گزارش آزمایشگاه / پروژه",
        subtitle = "گزارش فنی و مستندات اجرا",
        includeTableOfContents = false,
        abstractText = "خلاصه هدف آزمایش، تجهیزات استفاده‌شده و نتیجه نهایی اندازه‌گیری‌ها.",
        chapters = listOf(
          AcademicChapterDraft(title = "هدف و شرح آزمایش", bodyText = "توضیح هدف آزمایش و فرضیه‌های اولیه."),
          AcademicChapterDraft(title = "ابزارها و مراحل اجرا", bodyText = "- گام اول: آماده‌سازی\n- گام دوم: ثبت مشاهدات"),
          AcademicChapterDraft(title = "تحلیل خطا و نتیجه‌گیری", bodyText = "محاسبه خطا و مقایسه با مقدار نظری."),
        ),
        createdAtMillis = now,
        updatedAtMillis = now,
      )
      AcademicDocumentType.LETTER -> DocumentProject(
        documentType = type,
        title = "درخواست رسمی دانشجویی",
        subtitle = "",
        recipientLine = "ریاست محترم دانشکده / استاد گرامی درس",
        includeTableOfContents = false,
        abstractText = "",
        chapters = listOf(
          AcademicChapterDraft(
            title = "متن نامه",
            bodyText = "با سلام و احترام؛\nبدین‌وسیله درخواست خود را جهت بررسی و اقدام مقتضی تقدیم می‌دارم.\nپیشاپیش از همکاری شما سپاسگزارم.",
          ),
        ),
        createdAtMillis = now,
        updatedAtMillis = now,
      )
    }
  }
}

interface DocumentsRepository {
  fun getCapabilities(): DocumentsCapabilities

  suspend fun loadProjects(): List<DocumentProject>

  suspend fun saveProject(project: DocumentProject): DocumentProject

  suspend fun deleteProject(projectId: String)

  suspend fun duplicateProject(projectId: String): DocumentProject?

  suspend fun importDocxFromUri(uri: Uri): AppResult<DocxImportSummary>

  suspend fun exportAcademicDocument(
    document: AcademicResearchDocument,
    format: ExportFormat,
    pdfOptions: PdfExportOptions = PdfExportOptions(),
  ): ExportStatus

  suspend fun copyExportedToUri(sourcePath: String, destinationUri: Uri): AppResult<Long>

  fun createShareIntent(sourcePath: String, mimeType: String = "application/pdf"): AppResult<Intent>
}

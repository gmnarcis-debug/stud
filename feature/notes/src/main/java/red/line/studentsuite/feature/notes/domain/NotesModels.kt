package red.line.studentsuite.feature.notes.domain

import android.content.Intent
import android.net.Uri
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.NotebookExportDocument
import red.line.studentsuite.core.export.domain.PdfExportOptions

enum class NotebookSortOption(val label: LocalizedText) {
  CUSTOM_ORDER(LocalizedText("ترتیب دلخواه", "Custom Order")),
  UPDATED_DESC(LocalizedText("آخرین ویرایش", "Last Modified")),
  CREATED_DESC(LocalizedText("تاریخ ایجاد", "Date Created")),
  NAME_ASC(LocalizedText("نام الفبایی", "Name (A–Z)")),
}

enum class NotebookFolderFilter(val label: LocalizedText) {
  ACTIVE(LocalizedText("دفترچه‌ها", "Notebooks")),
  ARCHIVED(LocalizedText("بایگانی", "Archived")),
  TRASH(LocalizedText("سطل بازیابی", "Trash")),
}

enum class NoteTextStyle(val label: LocalizedText) {
  HEADING(LocalizedText("عنوان", "Heading")),
  SUBHEADING(LocalizedText("زیرعنوان", "Subheading")),
  BODY(LocalizedText("متن عادی", "Body")),
}

enum class NoteTextDirection(val label: LocalizedText) {
  AUTO(LocalizedText("خودکار", "Auto")),
  RTL(LocalizedText("راست‌به‌چپ", "RTL")),
  LTR(LocalizedText("چپ‌به‌راست", "LTR")),
}

enum class NoteTextAlignment(val label: LocalizedText) {
  START(LocalizedText("شروع", "Start")),
  CENTER(LocalizedText("وسط", "Center")),
  END(LocalizedText("پایان", "End")),
}

enum class NoteListStyle(val label: LocalizedText) {
  NONE(LocalizedText("عادی", "None")),
  BULLET(LocalizedText("نشانه‌دار", "Bullet")),
  NUMBERED(LocalizedText("شماره‌دار", "Numbered")),
}

enum class NoteFontChoice(val label: LocalizedText) {
  SYSTEM_PERSIAN(LocalizedText("وزیرمتن (پیش‌فرض)", "Vazirmatn")),
  LATIN_SANS(LocalizedText("پلاس جاکارتا (انگلیسی)", "Jakarta Sans")),
  MONOSPACE(LocalizedText("کد و فرمول (Mono)", "JetBrains Mono")),
}

enum class CalloutKind(val label: LocalizedText) {
  TIP(LocalizedText("نکته", "Tip")),
  WARNING(LocalizedText("هشدار", "Warning")),
  DEFINITION(LocalizedText("تعریف", "Definition")),
}

@Serializable
sealed interface NoteBlock {
  val id: String

  @Serializable
  data class TextBlock(
    override val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val style: NoteTextStyle = NoteTextStyle.BODY,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val fontSizeSp: Int = 15,
    val textColorHex: Long = 0L,
    val direction: NoteTextDirection = NoteTextDirection.AUTO,
    val alignment: NoteTextAlignment = NoteTextAlignment.START,
    val listStyle: NoteListStyle = NoteListStyle.NONE,
    val indentLevel: Int = 0,
    val fontChoice: NoteFontChoice = NoteFontChoice.SYSTEM_PERSIAN,
  ) : NoteBlock

  @Serializable
  data class TableBlock(
    override val id: String = UUID.randomUUID().toString(),
    val rows: List<List<String>> = listOf(
      listOf("ستون ۱", "ستون ۲"),
      listOf("", ""),
    ),
  ) : NoteBlock

  @Serializable
  data class ImageBlock(
    override val id: String = UUID.randomUUID().toString(),
    val localPath: String,
    val caption: String = "",
  ) : NoteBlock

  @Serializable
  data class FormulaBlock(
    override val id: String = UUID.randomUUID().toString(),
    val expression: String = "",
  ) : NoteBlock

  @Serializable
  data class CalloutBlock(
    override val id: String = UUID.randomUUID().toString(),
    val kind: CalloutKind = CalloutKind.TIP,
    val text: String = "",
  ) : NoteBlock

  @Serializable
  data class DateStampBlock(
    override val id: String = UUID.randomUUID().toString(),
    val label: String,
  ) : NoteBlock
}

data class NotebookItem(
  val id: Long = 0L,
  val courseId: Long? = null,
  val semesterId: Long? = null,
  val title: String,
  val description: String = "",
  val contentPreview: String = "",
  val pageCount: Int = 1,
  val colorHex: Long = 0xFF4F46E5L,
  val coverImagePath: String? = null,
  val sortOrder: Int = 0,
  val isArchived: Boolean = false,
  val isDeleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class NotebookPageItem(
  val id: Long = 0L,
  val notebookId: Long,
  val title: String,
  val pageOrder: Int = 0,
  val blocks: List<NoteBlock> = listOf(NoteBlock.TextBlock()),
  val plainTextCache: String = "",
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class NoteCourseRef(
  val id: Long,
  val name: String,
  val code: String,
)

data class NoteSemesterRef(
  val id: Long,
  val name: String,
)

data class NoteSearchHit(
  val notebookId: Long,
  val notebookTitle: String,
  val pageId: Long,
  val pageTitle: String,
  val snippet: String,
)

data class NotesSnapshot(
  val notebooks: List<NotebookItem> = emptyList(),
  val pagesByNotebookId: Map<Long, List<NotebookPageItem>> = emptyMap(),
  val courses: List<NoteCourseRef> = emptyList(),
  val semesters: List<NoteSemesterRef> = emptyList(),
)

interface NotesRepository {
  fun observeNotesSnapshot(): Flow<NotesSnapshot>

  suspend fun saveNotebook(notebook: NotebookItem): Long
  suspend fun setNotebookArchived(notebookId: Long, archived: Boolean)
  suspend fun softDeleteNotebook(notebookId: Long)
  suspend fun restoreNotebook(notebookId: Long)
  suspend fun permanentlyDeleteNotebook(notebookId: Long)
  suspend fun swapNotebookOrder(first: NotebookItem, second: NotebookItem)

  suspend fun createPage(notebookId: Long, title: String): Long
  suspend fun renamePage(pageId: Long, newTitle: String)
  suspend fun savePageBlocks(pageId: Long, blocks: List<NoteBlock>)
  suspend fun deletePage(notebookId: Long, pageId: Long)
  suspend fun swapPageOrder(first: NotebookPageItem, second: NotebookPageItem)

  suspend fun importImageFromUri(uri: Uri): AppResult<String>
  suspend fun searchNotes(query: String): List<NoteSearchHit>
  suspend fun buildExportDocument(notebookId: Long): NotebookExportDocument?
  suspend fun requestExport(
    notebookId: Long,
    format: ExportFormat,
    pdfOptions: PdfExportOptions = PdfExportOptions(),
  ): ExportStatus
  suspend fun copyExportedFileToUri(sourcePath: String, destinationUri: Uri): AppResult<Long>
  fun createShareExportIntent(sourcePath: String, mimeType: String = "application/pdf"): AppResult<Intent>
}

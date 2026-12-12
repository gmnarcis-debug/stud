package red.line.studentsuite.feature.notes.data

import android.content.Intent
import android.net.Uri
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.dao.NotesDao
import red.line.studentsuite.core.database.dao.PlannerDao
import red.line.studentsuite.core.database.entity.NoteEntity
import red.line.studentsuite.core.database.entity.NotebookPageEntity
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.NotebookExportDocument
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.feature.notes.domain.NoteBlock
import red.line.studentsuite.feature.notes.domain.NoteContentCodec
import red.line.studentsuite.feature.notes.domain.NoteCourseRef
import red.line.studentsuite.feature.notes.domain.NoteSearchHit
import red.line.studentsuite.feature.notes.domain.NoteSemesterRef
import red.line.studentsuite.feature.notes.domain.NotebookItem
import red.line.studentsuite.feature.notes.domain.NotebookPageItem
import red.line.studentsuite.feature.notes.domain.NotesRepository
import red.line.studentsuite.feature.notes.domain.NotesSnapshot

class RoomNotesRepository(
  private val notesDao: NotesDao,
  private val plannerDao: PlannerDao,
  private val workspaceManager: LocalWorkspaceManager,
  private val exportEngineRegistry: ExportEngineRegistry,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : NotesRepository {

  override fun observeNotesSnapshot(): Flow<NotesSnapshot> =
    combine(
      notesDao.observeAllNotebooks(),
      notesDao.observeAllPages(),
      plannerDao.observeAllCourses(),
      plannerDao.observeSemesters(),
    ) { notebooks, pages, courses, semesters ->
      val pageModels = pages.map { entity ->
        NotebookPageItem(
          id = entity.id,
          notebookId = entity.notebookId,
          title = entity.title,
          pageOrder = entity.pageOrder,
          blocks = NoteContentCodec.decodeBlocks(entity.blocksJson, entity.plainTextCache),
          plainTextCache = entity.plainTextCache,
          updatedAtMillis = entity.updatedAtMillis,
        )
      }.groupBy { it.notebookId }

      NotesSnapshot(
        notebooks = notebooks.map { it.toDomain() },
        pagesByNotebookId = pageModels,
        courses = courses.map { NoteCourseRef(id = it.id, name = it.name, code = it.code) },
        semesters = semesters.map { NoteSemesterRef(id = it.id, name = it.name) },
      )
    }.flowOn(dispatchers.io)

  override suspend fun saveNotebook(notebook: NotebookItem): Long = withContext(dispatchers.io) {
    val now = System.currentTimeMillis()
    val entity = NoteEntity(
      id = notebook.id,
      courseId = notebook.courseId,
      semesterId = notebook.semesterId,
      title = notebook.title.trim(),
      description = notebook.description.trim(),
      contentPreview = notebook.contentPreview,
      pageCount = notebook.pageCount.coerceAtLeast(1),
      colorHex = notebook.colorHex,
      coverImagePath = notebook.coverImagePath,
      sortOrder = notebook.sortOrder,
      isArchived = notebook.isArchived,
      isDeleted = notebook.isDeleted,
      deletedAtMillis = notebook.deletedAtMillis,
      createdAtMillis = notebook.createdAtMillis,
      updatedAtMillis = now,
    )
    val savedId = notesDao.upsertNotebook(entity)
    val effectiveId = if (notebook.id > 0L) notebook.id else savedId
    if (notebook.id <= 0L) {
      notesDao.updateNotebookSortOrder(effectiveId, effectiveId.toInt())
    }
    val existingPages = notesDao.getPagesForNotebook(effectiveId)
    if (existingPages.isEmpty()) {
      notesDao.upsertPage(
        NotebookPageEntity(
          notebookId = effectiveId,
          title = "صفحه ۱",
          pageOrder = 0,
          blocksJson = NoteContentCodec.encodeBlocks(listOf(NoteBlock.TextBlock())),
          plainTextCache = "",
          updatedAtMillis = now,
        ),
      )
      notesDao.updateNotebookStats(effectiveId, 1, notebook.description.trim(), now)
    }
    effectiveId
  }

  override suspend fun setNotebookArchived(notebookId: Long, archived: Boolean) = withContext(dispatchers.io) {
    notesDao.setNotebookArchived(notebookId, archived, System.currentTimeMillis())
  }

  override suspend fun softDeleteNotebook(notebookId: Long) = withContext(dispatchers.io) {
    notesDao.softDeleteNotebook(notebookId, System.currentTimeMillis())
  }

  override suspend fun restoreNotebook(notebookId: Long) = withContext(dispatchers.io) {
    notesDao.restoreNotebook(notebookId)
  }

  override suspend fun permanentlyDeleteNotebook(notebookId: Long) = withContext(dispatchers.io) {
    val notebook = notesDao.getNotebookById(notebookId)
    val pages = notesDao.getPagesForNotebook(notebookId)
    workspaceManager.deleteMediaFileIfManaged(notebook?.coverImagePath)
    pages.forEach { page ->
      NoteContentCodec.decodeBlocks(page.blocksJson)
        .filterIsInstance<NoteBlock.ImageBlock>()
        .forEach { img -> workspaceManager.deleteMediaFileIfManaged(img.localPath) }
    }
    notesDao.permanentlyDeleteNotebook(notebookId)
  }

  override suspend fun swapNotebookOrder(first: NotebookItem, second: NotebookItem) = withContext(dispatchers.io) {
    notesDao.swapNotebookOrder(first.id, first.sortOrder, second.id, second.sortOrder)
  }

  override suspend fun createPage(notebookId: Long, title: String): Long = withContext(dispatchers.io) {
    val now = System.currentTimeMillis()
    val existing = notesDao.getPagesForNotebook(notebookId)
    val nextOrder = (existing.maxOfOrNull { it.pageOrder } ?: -1) + 1
    val effectiveTitle = title.trim().ifBlank { "صفحه ${existing.size + 1}" }
    val pageId = notesDao.upsertPage(
      NotebookPageEntity(
        notebookId = notebookId,
        title = effectiveTitle,
        pageOrder = nextOrder,
        blocksJson = NoteContentCodec.encodeBlocks(listOf(NoteBlock.TextBlock())),
        plainTextCache = "",
        updatedAtMillis = now,
      ),
    )
    val updatedPages = notesDao.getPagesForNotebook(notebookId)
    val preview = updatedPages.firstOrNull { it.plainTextCache.isNotBlank() }?.plainTextCache.orEmpty().take(160)
    notesDao.updateNotebookStats(notebookId, updatedPages.size, preview, now)
    pageId
  }

  override suspend fun renamePage(pageId: Long, newTitle: String) = withContext(dispatchers.io) {
    val clean = newTitle.trim()
    if (clean.isEmpty()) return@withContext
    val page = notesDao.getPageById(pageId) ?: return@withContext
    val now = System.currentTimeMillis()
    notesDao.upsertPage(page.copy(title = clean, updatedAtMillis = now))
  }

  override suspend fun savePageBlocks(pageId: Long, blocks: List<NoteBlock>) = withContext(dispatchers.io) {
    val page = notesDao.getPageById(pageId) ?: return@withContext
    val now = System.currentTimeMillis()
    val encoded = NoteContentCodec.encodeBlocks(blocks)
    val plain = NoteContentCodec.extractPlainText(blocks)
    notesDao.upsertPage(
      page.copy(
        blocksJson = encoded,
        plainTextCache = plain,
        updatedAtMillis = now,
      ),
    )
    val allPages = notesDao.getPagesForNotebook(page.notebookId)
    val preview = allPages.firstOrNull { it.plainTextCache.isNotBlank() }?.plainTextCache.orEmpty().take(160)
    notesDao.updateNotebookStats(page.notebookId, allPages.size, preview, now)
  }

  override suspend fun deletePage(notebookId: Long, pageId: Long) = withContext(dispatchers.io) {
    val pages = notesDao.getPagesForNotebook(notebookId)
    if (pages.size <= 1) return@withContext
    val target = pages.firstOrNull { it.id == pageId }
    target?.let { p ->
      NoteContentCodec.decodeBlocks(p.blocksJson)
        .filterIsInstance<NoteBlock.ImageBlock>()
        .forEach { img -> workspaceManager.deleteMediaFileIfManaged(img.localPath) }
    }
    notesDao.deletePageById(pageId)
    val remaining = notesDao.getPagesForNotebook(notebookId)
    val now = System.currentTimeMillis()
    val preview = remaining.firstOrNull { it.plainTextCache.isNotBlank() }?.plainTextCache.orEmpty().take(160)
    notesDao.updateNotebookStats(notebookId, remaining.size, preview, now)
  }

  override suspend fun swapPageOrder(first: NotebookPageItem, second: NotebookPageItem) = withContext(dispatchers.io) {
    notesDao.swapPageOrder(first.id, first.pageOrder, second.id, second.pageOrder)
  }

  override suspend fun importImageFromUri(uri: Uri): AppResult<String> =
    workspaceManager.importUriToMediaFile(uri = uri, folder = WorkspaceFolder.NOTES)

  override suspend fun searchNotes(query: String): List<NoteSearchHit> = withContext(dispatchers.io) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return@withContext emptyList()
    val matchingPages = notesDao.searchPages(trimmed)
    matchingPages.mapNotNull { page ->
      val notebook = notesDao.getNotebookById(page.notebookId) ?: return@mapNotNull null
      val snippet = page.plainTextCache.lineSequence()
        .firstOrNull { it.contains(trimmed, ignoreCase = true) }
        ?: page.plainTextCache.take(100)
      NoteSearchHit(
        notebookId = notebook.id,
        notebookTitle = notebook.title,
        pageId = page.id,
        pageTitle = page.title,
        snippet = snippet,
      )
    }
  }

  override suspend fun buildExportDocument(notebookId: Long): NotebookExportDocument? = withContext(dispatchers.io) {
    val notebookEntity = notesDao.getNotebookById(notebookId) ?: return@withContext null
    val courseName = notebookEntity.courseId?.let { cid ->
      plannerDao.observeAllCourses().first().firstOrNull { it.id == cid }?.name.orEmpty()
    }.orEmpty()
    val semesterName = notebookEntity.semesterId?.let { sid ->
      plannerDao.observeSemesters().first().firstOrNull { it.id == sid }?.name.orEmpty()
    }.orEmpty()
    val pages = notesDao.getPagesForNotebook(notebookId).map { entity ->
      NotebookPageItem(
        id = entity.id,
        notebookId = entity.notebookId,
        title = entity.title,
        pageOrder = entity.pageOrder,
        blocks = NoteContentCodec.decodeBlocks(entity.blocksJson, entity.plainTextCache),
        plainTextCache = entity.plainTextCache,
        updatedAtMillis = entity.updatedAtMillis,
      )
    }
    NoteContentCodec.toExportDocument(
      notebook = notebookEntity.toDomain(),
      pages = pages,
      courseName = courseName,
      semesterName = semesterName,
    )
  }

  override suspend fun requestExport(
    notebookId: Long,
    format: ExportFormat,
    pdfOptions: PdfExportOptions,
  ): ExportStatus =
    withContext(dispatchers.io) {
      val doc = buildExportDocument(notebookId)
        ?: return@withContext ExportStatus.Failed(
          AppError.Export(
            LocalizedText("دفترچه موردنظر یافت نشد.", "Notebook not found."),
          ),
        )
      val engine = exportEngineRegistry.getEngine(format)
        ?: return@withContext ExportStatus.Failed(
          AppError.Export(
            LocalizedText("فرمت خروجی پشتیبانی نمی‌شود.", "Unsupported export format."),
          ),
        )
      engine.export(
        ExportRequest(
          sourceId = doc.notebookId,
          title = doc.title,
          format = format,
          targetFolder = when (format) {
            ExportFormat.DOCX -> red.line.studentsuite.core.storage.workspace.WorkspaceFolder.DOCUMENTS
            ExportFormat.PPTX -> red.line.studentsuite.core.storage.workspace.WorkspaceFolder.PRESENTATIONS
            ExportFormat.XLSX -> red.line.studentsuite.core.storage.workspace.WorkspaceFolder.SPREADSHEETS
            ExportFormat.PDF -> red.line.studentsuite.core.storage.workspace.WorkspaceFolder.PDFS
          },
          notebookDocument = doc,
          pdfOptions = pdfOptions,
        ),
      )
    }

  override suspend fun copyExportedFileToUri(sourcePath: String, destinationUri: Uri): AppResult<Long> =
    workspaceManager.copyFileToContentUri(File(sourcePath), destinationUri)

  override fun createShareExportIntent(sourcePath: String, mimeType: String): AppResult<Intent> =
    runCatching {
      val file = File(sourcePath)
      require(file.exists() && file.isFile) { "Exported file not found" }
      val effectiveMime = if (file.extension.equals("docx", ignoreCase = true)) {
        ExportFormat.DOCX.mimeType
      } else {
        mimeType
      }
      workspaceManager.createShareFileIntent(file, effectiveMime, file.name)
    }.fold(
      onSuccess = { AppResult.Success(it) },
      onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
    )

  private fun NoteEntity.toDomain() = NotebookItem(
    id = id,
    courseId = courseId,
    semesterId = semesterId,
    title = title,
    description = description,
    contentPreview = contentPreview,
    pageCount = pageCount,
    colorHex = colorHex,
    coverImagePath = coverImagePath,
    sortOrder = sortOrder,
    isArchived = isArchived,
    isDeleted = isDeleted,
    deletedAtMillis = deletedAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
  )
}

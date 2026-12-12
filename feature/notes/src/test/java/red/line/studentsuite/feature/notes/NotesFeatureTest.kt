package red.line.studentsuite.feature.notes

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.StudentSuiteDatabase
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.pdf.PdfBinaryCodec
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.feature.notes.data.RoomNotesRepository
import red.line.studentsuite.feature.notes.domain.CalloutKind
import red.line.studentsuite.feature.notes.domain.NoteBlock
import red.line.studentsuite.feature.notes.domain.NoteContentCodec
import red.line.studentsuite.feature.notes.domain.NoteListStyle
import red.line.studentsuite.feature.notes.domain.NoteTextDirection
import red.line.studentsuite.feature.notes.domain.NoteTextStyle
import red.line.studentsuite.feature.notes.domain.NotebookItem

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotesFeatureTest {

  private lateinit var context: Context
  private lateinit var db: StudentSuiteDatabase
  private lateinit var workspaceManager: LocalWorkspaceManager
  private lateinit var repository: RoomNotesRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, StudentSuiteDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    workspaceManager = LocalWorkspaceManager(context)
    repository = RoomNotesRepository(
      notesDao = db.notesDao(),
      plannerDao = db.plannerDao(),
      workspaceManager = workspaceManager,
      exportEngineRegistry = ExportEngineRegistry.createWithPdfEngine(context, workspaceManager),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `codec preserves bilingual RTL LTR blocks tables formulas callouts and stamps`() {
    val blocks = listOf(
      NoteBlock.TextBlock(
        text = "مقدمه الگوریتم‌ها",
        style = NoteTextStyle.HEADING,
        bold = true,
        direction = NoteTextDirection.RTL,
      ),
      NoteBlock.TextBlock(
        text = "Time Complexity O(n log n)",
        style = NoteTextStyle.BODY,
        direction = NoteTextDirection.LTR,
        listStyle = NoteListStyle.NUMBERED,
      ),
      NoteBlock.TableBlock(
        rows = listOf(
          listOf("Algorithm", "Big-O"),
          listOf("MergeSort", "O(n log n)"),
        ),
      ),
      NoteBlock.FormulaBlock(expression = "T(n) = 2T(n/2) + n"),
      NoteBlock.CalloutBlock(kind = CalloutKind.DEFINITION, text = "Divide and Conquer"),
      NoteBlock.DateStampBlock(label = "صفحه ۱ • 1405-01-15"),
    )

    val json = NoteContentCodec.encodeBlocks(blocks)
    val decoded = NoteContentCodec.decodeBlocks(json)
    assertEquals(blocks.size, decoded.size)
    assertTrue(decoded[0] is NoteBlock.TextBlock)
    assertEquals(NoteTextDirection.RTL, (decoded[0] as NoteBlock.TextBlock).direction)
    assertTrue(decoded[2] is NoteBlock.TableBlock)
    assertEquals("MergeSort", (decoded[2] as NoteBlock.TableBlock).rows[1][0])
    assertTrue(decoded[3] is NoteBlock.FormulaBlock)
    assertTrue(decoded[4] is NoteBlock.CalloutBlock)
    assertTrue(decoded[5] is NoteBlock.DateStampBlock)

    val plain = NoteContentCodec.extractPlainText(decoded)
    assertTrue(plain.contains("مقدمه الگوریتم‌ها"))
    assertTrue(plain.contains("T(n) = 2T(n/2) + n"))
  }

  @Test
  fun `notebook CRUD archive soft delete restore multi-page reorder and search work`() = runTest {
    val nbId1 = repository.saveNotebook(NotebookItem(title = "ساختمان داده", description = "جزوه ترم بهار"))
    val nbId2 = repository.saveNotebook(NotebookItem(title = "شبکه‌های کامپیوتری", description = "TCP/IP"))

    var snapshot = repository.observeNotesSnapshot().first()
    assertEquals(2, snapshot.notebooks.size)
    assertEquals(1, snapshot.pagesByNotebookId[nbId1]?.size)

    // Add second page & save rich blocks
    val page2Id = repository.createPage(nbId1, "درخت جستجوی دودویی")
    repository.savePageBlocks(
      page2Id,
      listOf(
        NoteBlock.TextBlock(text = "Binary Search Tree invariant"),
        NoteBlock.FormulaBlock(expression = "h = O(log n)"),
      ),
    )

    snapshot = repository.observeNotesSnapshot().first()
    val pages = snapshot.pagesByNotebookId[nbId1].orEmpty()
    assertEquals(2, pages.size)
    assertEquals("Binary Search Tree invariant", pages[1].blocks.filterIsInstance<NoteBlock.TextBlock>().first().text)

    // Reorder pages
    repository.swapPageOrder(pages[0], pages[1])
    val reordered = repository.observeNotesSnapshot().first().pagesByNotebookId[nbId1].orEmpty()
    assertEquals(page2Id, reordered.first().id)

    // Search hits
    val hits = repository.searchNotes("Binary Search")
    assertEquals(1, hits.size)
    assertEquals(nbId1, hits.first().notebookId)

    // Archive & soft-delete & restore
    repository.setNotebookArchived(nbId2, true)
    assertTrue(repository.observeNotesSnapshot().first().notebooks.first { it.id == nbId2 }.isArchived)

    repository.softDeleteNotebook(nbId1)
    assertTrue(repository.observeNotesSnapshot().first().notebooks.first { it.id == nbId1 }.isDeleted)
    assertTrue(repository.searchNotes("Binary Search").isEmpty())

    repository.restoreNotebook(nbId1)
    assertEquals(false, repository.observeNotesSnapshot().first().notebooks.first { it.id == nbId1 }.isDeleted)

    // Export payload & deferred Phase 4 status
    val exportDoc = repository.buildExportDocument(nbId1)
    assertNotNull(exportDoc)
    assertTrue(exportDoc!!.toPlainText().contains("Binary Search Tree invariant"))

    val exportStatus = repository.requestExport(nbId1, ExportFormat.PDF)
    assertTrue(exportStatus is ExportStatus.Completed)
    val pdfFile = File((exportStatus as ExportStatus.Completed).outputPath)
    assertTrue(pdfFile.exists() && pdfFile.length() > 100L)
    assertTrue(PdfBinaryCodec.inspectPdf(pdfFile).pageCount >= 1)
    pdfFile.delete()
  }

  @Test
  fun `importing image URI copies durable file into internal workspace`() = runTest {
    val srcFile = File(context.cacheDir, "sample_note_img.jpg").apply {
      writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
    }
    val res = repository.importImageFromUri(Uri.fromFile(srcFile))
    assertTrue(res is AppResult.Success)
    val copiedPath = (res as AppResult.Success).data
    assertTrue(File(copiedPath).exists())
    assertTrue(copiedPath.contains("student_suite_workspace"))
    File(copiedPath).delete()
    srcFile.delete()
  }
}

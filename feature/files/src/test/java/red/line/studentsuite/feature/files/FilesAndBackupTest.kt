package red.line.studentsuite.feature.files

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.StudentSuiteDatabase
import red.line.studentsuite.core.database.entity.CourseEntity
import red.line.studentsuite.core.database.entity.FlashcardEntity
import red.line.studentsuite.core.database.entity.LocalFileEntity
import red.line.studentsuite.core.database.entity.NoteEntity
import red.line.studentsuite.core.database.entity.NotebookPageEntity
import red.line.studentsuite.core.database.entity.SemesterEntity
import red.line.studentsuite.core.database.entity.StudyDeckEntity
import red.line.studentsuite.core.storage.preferences.DataStoreUserPreferencesRepository
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.feature.files.data.LocalFilesRepository
import red.line.studentsuite.feature.files.domain.FileCategory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FilesAndBackupTest {

  private lateinit var context: Context
  private lateinit var db: StudentSuiteDatabase
  private lateinit var workspaceManager: LocalWorkspaceManager
  private lateinit var prefsRepo: DataStoreUserPreferencesRepository
  private lateinit var repository: LocalFilesRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, StudentSuiteDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    workspaceManager = LocalWorkspaceManager(context)
    workspaceManager.workspaceRoot.deleteRecursively()
    workspaceManager.tempRoot.deleteRecursively()
    prefsRepo = DataStoreUserPreferencesRepository(context)
    repository = LocalFilesRepository(
      context = context,
      workspaceContentDao = db.workspaceContentDao(),
      backupDao = db.backupDao(),
      preferencesRepository = prefsRepo,
      workspaceManager = workspaceManager,
    )
  }

  @After
  fun tearDown() {
    db.close()
    workspaceManager.workspaceRoot.deleteRecursively()
    workspaceManager.tempRoot.deleteRecursively()
  }

  @Test
  fun `file manager SAF import export rename dependency protection temp cleanup and broken URI detection work`() = runTest {
    // 1. Import via SAF copy
    val sourceDoc = File(context.cacheDir, "syllabus.pdf").apply { writeBytes("%PDF-1.4\n%%EOF".toByteArray()) }
    val importRes = repository.importDocumentViaSaf(Uri.fromFile(sourceDoc), copyIntoWorkspace = true)
    assertTrue(importRes is AppResult.Success)
    val importedEntry = (importRes as AppResult.Success).data
    assertEquals(FileCategory.PDF, importedEntry.category)
    assertTrue(importedEntry.isImported)

    // 2. Rename managed file
    val renameRes = repository.renameFile(importedEntry, "course_syllabus_updated")
    assertTrue(renameRes is AppResult.Success)
    val renamedEntry = (renameRes as AppResult.Success).data
    assertEquals("course_syllabus_updated.pdf", renamedEntry.name)
    assertTrue(File(renamedEntry.pathOrUri).exists())

    // 3. SAF export copy to destination URI
    val exportDest = File(context.cacheDir, "exported_copy.pdf")
    val exportCopyRes = repository.exportFileToUri(renamedEntry, Uri.fromFile(exportDest))
    assertTrue(exportCopyRes is AppResult.Success)
    assertTrue(exportDest.exists() && exportDest.length() > 0L)

    // 4. Dependency protection prevents deleting image referenced by a notebook cover
    val mediaDir = File(workspaceManager.getFolderDirectory(WorkspaceFolder.NOTES), "media").apply { mkdirs() }
    val referencedImg = File(mediaDir, "cover_used.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
    db.notesDao().upsertNotebook(
      NoteEntity(
        title = "دفترچه ریاضی",
        contentPreview = "محتوا",
        coverImagePath = referencedImg.absolutePath,
      ),
    )

    val entriesBeforeDelete = (repository.loadManagedEntries() as AppResult.Success).data
    val imgEntry = entriesBeforeDelete.first { it.name == "cover_used.jpg" }
    assertTrue(imgEntry.referencedByNotesOrStudy)

    val blockedDeleteRes = repository.deleteFiles(listOf(imgEntry))
    assertTrue(blockedDeleteRes is AppResult.Error)
    assertTrue(referencedImg.exists())

    // Deleting unreferenced renamed PDF succeeds
    val allowedDeleteRes = repository.deleteFiles(listOf(renamedEntry))
    assertTrue(allowedDeleteRes is AppResult.Success)
    assertFalse(File(renamedEntry.pathOrUri).exists())

    // 5. Temp file cleanup removes temp files without deleting workspace files
    val staleTemp = File(workspaceManager.getTempExportDirectory(), "stale_export.pdf").apply {
      writeBytes(byteArrayOf(9, 8, 7))
    }
    assertTrue(staleTemp.exists())
    val cleanRes = repository.cleanTempFiles()
    assertTrue(cleanRes is AppResult.Success && cleanRes.data >= 1)
    assertFalse(staleTemp.exists())
    assertTrue(referencedImg.exists())

    // 6. Broken external URI row is flagged and returns error cleanly on open/share
    db.workspaceContentDao().insertLocalFile(
      LocalFileEntity(
        name = "missing_external.pdf",
        folder = "IMPORTED",
        mimeType = "application/pdf",
        sizeBytes = 1024L,
        relativePath = "content://com.example.missing/document/404",
      ),
    )
    val loadedWithBroken = (repository.loadManagedEntries() as AppResult.Success).data
    val brokenEntry = loadedWithBroken.first { it.name == "missing_external.pdf" }
    assertTrue(brokenEntry.isBrokenReference)
    assertTrue(repository.createShareIntent(brokenEntry) is AppResult.Error)

    sourceDoc.delete()
    exportDest.delete()
  }

  @Test
  fun `encrypted backup inspect full restore remaps media paths and aborts safely on wrong password corruption or future version`() = runTest {
    // Seed realistic relational database + media image
    val semId = db.plannerDao().insertSemester(SemesterEntity(name = "بهار ۱۴۰۵", academicYear = "1405", isActive = true))
    val courseId = db.plannerDao().upsertCourse(
      CourseEntity(code = "CS301", name = "الگوریتم", instructor = "دکتر راد", credits = 3, semester = "بهار ۱۴۰۵", semesterId = semId),
    )

    val notesMedia = File(workspaceManager.getFolderDirectory(WorkspaceFolder.NOTES), "media").apply { mkdirs() }
    val coverImg = File(notesMedia, "alg_cover.png").apply { writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)) }
    val blockImg = File(notesMedia, "graph_block.png").apply { writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2)) }

    val noteId = db.notesDao().upsertNotebook(
      NoteEntity(
        courseId = courseId,
        semesterId = semId,
        title = "دفترچه الگوریتم",
        description = "جزوه رسمی",
        contentPreview = "مقدمه",
        coverImagePath = coverImg.absolutePath,
      ),
    )
    db.notesDao().upsertPage(
      NotebookPageEntity(
        notebookId = noteId,
        title = "صفحه ۱",
        pageOrder = 0,
        blocksJson = """[{"type":"red.line.studentsuite.feature.notes.domain.NoteBlock.ImageBlock","id":"b1","localPath":"${blockImg.absolutePath.replace("\\", "\\\\")}","caption":"گراف"}]""",
        plainTextCache = "گراف",
      ),
    )

    val studyMedia = File(workspaceManager.getFolderDirectory(WorkspaceFolder.STUDY), "media").apply { mkdirs() }
    val cardImg = File(studyMedia, "card_diagram.jpg").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2)) }
    val deckId = db.studyDao().upsertDeck(StudyDeckEntity(courseId = courseId, title = "فلش‌کارت الگوریتم", cardCount = 1))
    db.studyDao().upsertFlashcard(
      FlashcardEntity(deckId = deckId, frontText = "QuickSort", backText = "O(n log n)", imagePath = cardImg.absolutePath),
    )

    // Create AES-256-GCM encrypted backup
    val backupRes = repository.createBackup(password = "Student#1405")
    assertTrue(backupRes is AppResult.Success)
    val backupMeta = (backupRes as AppResult.Success).data
    assertTrue(backupMeta.isEncrypted)
    val backupFile = File(backupMeta.filePath)
    assertTrue(backupFile.exists())

    // Ensure password is not leaked inside plaintext manifest
    val manifestText = readManifestFromBackup(backupFile)
    assertFalse(manifestText.contains("Student#1405"))

    // Inspect backup preview
    val backupUri = Uri.fromFile(backupFile)
    val previewRes = repository.inspectBackup(backupUri)
    assertTrue(previewRes is AppResult.Success)
    val preview = (previewRes as AppResult.Success).data
    assertTrue(preview.isEncrypted)
    assertTrue(preview.checksumValid)
    assertTrue(preview.isVersionCompatible)
    assertEquals(3, preview.mediaFileCount)

    // Mutate live DB to simulate new state prior to restore failure/success tests
    db.notesDao().upsertNotebook(NoteEntity(title = "دفترچه موقت فعلی", contentPreview = "قبل بازیابی"))

    // Wrong password must fail WITHOUT wiping existing live data
    val wrongPwdRes = repository.restoreBackup(backupUri, password = "WrongPassword", createSafetyBackupFirst = false)
    assertTrue(wrongPwdRes is AppResult.Error)
    assertTrue(db.backupDao().getAllNotes().any { it.title == "دفترچه موقت فعلی" })

    // Tampered payload checksum must abort BEFORE DB modification
    val tamperedZip = tamperBackupPayload(backupFile, File(context.cacheDir, "tampered.ssbackup"))
    val tamperedRes = repository.restoreBackup(Uri.fromFile(tamperedZip), password = "Student#1405", createSafetyBackupFirst = false)
    assertTrue(tamperedRes is AppResult.Error)
    assertTrue(db.backupDao().getAllNotes().any { it.title == "دفترچه موقت فعلی" })

    // Incompatible future formatVersion must abort cleanly
    val futureZip = rewriteManifestVersion(backupFile, File(context.cacheDir, "future_v99.ssbackup"), 99)
    val futureInspect = (repository.inspectBackup(Uri.fromFile(futureZip)) as AppResult.Success).data
    assertFalse(futureInspect.isVersionCompatible)
    val futureRes = repository.restoreBackup(Uri.fromFile(futureZip), password = "Student#1405", createSafetyBackupFirst = false)
    assertTrue(futureRes is AppResult.Error)

    // Wipe original media files to prove full restore recreates them cleanly
    coverImg.delete()
    blockImg.delete()
    cardImg.delete()

    // Copy backup out to cache before clean wipe to test genuine fresh restore + safety backup
    val externalBackupCopy = File(context.cacheDir, "external_restore.ssbackup").apply {
      backupFile.copyTo(this, overwrite = true)
    }

    val restoreRes = repository.restoreBackup(
      uri = Uri.fromFile(externalBackupCopy),
      password = "Student#1405",
      createSafetyBackupFirst = true,
    )
    assertTrue(restoreRes is AppResult.Success)
    val restored = (restoreRes as AppResult.Success).data
    assertEquals(3, restored.restoredMediaCount)
    val safetyPath = restored.safetyBackupPath
    assertTrue(!safetyPath.isNullOrBlank() && File(safetyPath).exists())

    // Verify Room relational records and remapped existing image files on disk
    val restoredNotes = db.backupDao().getAllNotes()
    assertEquals(1, restoredNotes.size)
    val restoredNote = restoredNotes.first()
    assertEquals("دفترچه الگوریتم", restoredNote.title)
    assertTrue(File(restoredNote.coverImagePath!!).exists())

    val restoredPages = db.backupDao().getAllNotebookPages()
    assertEquals(1, restoredPages.size)
    assertTrue(restoredPages.first().blocksJson.contains("graph_block"))

    val restoredCard = db.backupDao().getAllFlashcards().first()
    assertTrue(File(restoredCard.imagePath!!).exists())
    assertEquals(1, db.plannerDao().observeAllCourses().first().size)

    tamperedZip.delete()
    futureZip.delete()
    externalBackupCopy.delete()
  }

  private fun readManifestFromBackup(zipFile: File): String {
    ZipInputStream(FileInputStream(zipFile)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (entry.name == "manifest.json") {
          return zis.readBytes().toString(Charsets.UTF_8)
        }
        entry = zis.nextEntry
      }
    }
    return ""
  }

  private fun tamperBackupPayload(srcZip: File, destZip: File): File {
    ZipInputStream(FileInputStream(srcZip)).use { zis ->
      ZipOutputStream(FileOutputStream(destZip)).use { zos ->
        var entry = zis.nextEntry
        while (entry != null) {
          zos.putNextEntry(ZipEntry(entry.name))
          val bytes = zis.readBytes()
          if (entry.name == "payload.dat" && bytes.isNotEmpty()) {
            bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0x55).toByte()
          }
          zos.write(bytes)
          zos.closeEntry()
          entry = zis.nextEntry
        }
      }
    }
    return destZip
  }

  private fun rewriteManifestVersion(srcZip: File, destZip: File, version: Int): File {
    ZipInputStream(FileInputStream(srcZip)).use { zis ->
      ZipOutputStream(FileOutputStream(destZip)).use { zos ->
        var entry = zis.nextEntry
        while (entry != null) {
          zos.putNextEntry(ZipEntry(entry.name))
          val bytes = zis.readBytes()
          if (entry.name == "manifest.json") {
            val updated = bytes.toString(Charsets.UTF_8)
              .replace("\"formatVersion\":1", "\"formatVersion\":$version")
            zos.write(updated.toByteArray(Charsets.UTF_8))
          } else {
            zos.write(bytes)
          }
          zos.closeEntry()
          entry = zis.nextEntry
        }
      }
    }
    return destZip
  }
}

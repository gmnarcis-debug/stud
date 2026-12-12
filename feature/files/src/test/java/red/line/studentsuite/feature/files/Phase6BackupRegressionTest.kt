package red.line.studentsuite.feature.files

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.database.StudentSuiteDatabase
import red.line.studentsuite.core.storage.preferences.DataStoreUserPreferencesRepository
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.feature.files.data.LocalFilesRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase6BackupRegressionTest {

  private lateinit var context: Context
  private lateinit var db: StudentSuiteDatabase
  private lateinit var workspaceManager: LocalWorkspaceManager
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
    repository = LocalFilesRepository(
      context = context,
      workspaceContentDao = db.workspaceContentDao(),
      backupDao = db.backupDao(),
      preferencesRepository = DataStoreUserPreferencesRepository(context),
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
  fun `backup and restore round-trips presentation project JSON and remaps presentation slide imagePath`() = runTest {
    val presMediaDir = File(workspaceManager.getFolderDirectory(WorkspaceFolder.PRESENTATIONS), "media").apply {
      mkdirs()
    }
    val expectedImageBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x42)
    val slideImage = File(presMediaDir, "slide_chart_diagram.png").apply {
      writeBytes(expectedImageBytes)
    }

    val projectsPresDir = File(workspaceManager.workspaceRoot, "_projects/presentations").apply { mkdirs() }
    val deckJsonFile = File(projectsPresDir, "deck_phase6.json")
    val escapedOldPath = slideImage.absolutePath.replace("\\", "\\\\")
    deckJsonFile.writeText(
      """
      {
        "id": "deck_phase6",
        "title": "ارائه فاز ششم",
        "slides": [
          {
            "id": "slide_1",
            "elements": [
              {
                "type": "image",
                "imagePath": "$escapedOldPath",
                "caption": "نمودار آزمایشی"
              }
            ]
          }
        ]
      }
      """.trimIndent(),
    )

    val backupRes = repository.createBackup(password = null)
    assertTrue(backupRes is AppResult.Success)
    val backupFile = File((backupRes as AppResult.Success).data.filePath)
    val externalCopy = File(context.cacheDir, "phase6_pres_restore.ssbackup").apply {
      backupFile.copyTo(this, overwrite = true)
    }

    // Wipe both the media file and the presentation project JSON
    assertTrue(slideImage.delete())
    assertTrue(deckJsonFile.delete())
    assertFalse(slideImage.exists())
    assertFalse(deckJsonFile.exists())

    val restoreRes = repository.restoreBackup(
      uri = Uri.fromFile(externalCopy),
      password = null,
      createSafetyBackupFirst = false,
    )
    assertTrue("Expected restore Success, got $restoreRes", restoreRes is AppResult.Success)

    assertTrue("Expected deck JSON restored", deckJsonFile.exists())
    val restoredJson = deckJsonFile.readText()
    val pathMatch = Regex(""""imagePath"\s*:\s*"([^"]+)"""").find(restoredJson)
    assertTrue("Expected imagePath in restored JSON: $restoredJson", pathMatch != null)
    val restoredImgFile = File(pathMatch!!.groupValues[1])
    assertTrue("Expected restored image file to exist at ${restoredImgFile.absolutePath}", restoredImgFile.exists())
    assertArrayEquals(expectedImageBytes, restoredImgFile.readBytes())

    externalCopy.delete()
  }
}

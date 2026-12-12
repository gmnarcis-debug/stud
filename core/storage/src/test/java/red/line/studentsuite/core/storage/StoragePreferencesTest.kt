package red.line.studentsuite.core.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.storage.preferences.DataStoreUserPreferencesRepository
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StoragePreferencesTest {
  @Test
  fun `datastore persists language theme font scale and notifications`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = DataStoreUserPreferencesRepository(context)

    val initial = repo.preferencesFlow.first()
    assertEquals(AppLanguage.PERSIAN, initial.language)
    assertEquals(ThemeMode.SYSTEM, initial.themeMode)
    assertTrue(initial.notificationsEnabled)

    repo.setLanguage(AppLanguage.ENGLISH)
    repo.setThemeMode(ThemeMode.DARK)
    repo.setFontScale(FontScaleOption.COMFORTABLE)
    repo.setNotificationsEnabled(false)

    val updated = repo.preferencesFlow.first()
    assertEquals(AppLanguage.ENGLISH, updated.language)
    assertEquals(ThemeMode.DARK, updated.themeMode)
    assertEquals(FontScaleOption.COMFORTABLE, updated.fontScale)
    assertFalse(updated.notificationsEnabled)
  }

  @Test
  fun `workspace manager initializes all offline folders`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = LocalWorkspaceManager(context)
    val result = manager.initializeWorkspace()
    assertTrue(result is AppResult.Success)
    val summary = (result as AppResult.Success).data
    assertEquals(WorkspaceFolder.entries.size, summary.folderCounts.size)
    WorkspaceFolder.entries.forEach { folder ->
      assertTrue(manager.getFolderDirectory(folder).exists())
    }
  }
}

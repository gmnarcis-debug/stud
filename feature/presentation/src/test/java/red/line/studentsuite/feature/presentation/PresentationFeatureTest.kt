package red.line.studentsuite.feature.presentation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.PresentationAspectRatio
import red.line.studentsuite.core.export.domain.PresentationTemplateStyle
import red.line.studentsuite.core.export.domain.SlideLayoutKind
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.feature.presentation.data.DefaultPresentationRepository
import red.line.studentsuite.feature.presentation.domain.PresentationElementKind
import red.line.studentsuite.feature.presentation.domain.PresentationTemplates
import red.line.studentsuite.feature.presentation.ui.PresentationViewModel

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PresentationFeatureTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `all 6 presentation templates and 8 slide layouts convert cleanly and export real PPTX`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = LocalWorkspaceManager(context)
    val registry = ExportEngineRegistry.createProductionRegistry(context, wm)
    val repo = DefaultPresentationRepository(exportRegistry = registry, workspaceManager = wm)

    assertTrue(repo.getCapabilities().exportEngineImplemented)

    PresentationTemplateStyle.entries.forEach { style ->
      val deck = PresentationTemplates.createDeckFromTemplate(style, PresentationAspectRatio.WIDESCREEN_16_9)
      val allLayouts = SlideLayoutKind.entries.map { layout ->
        PresentationTemplates.createSlideFromLayout(layout, style)
      }
      val fullDeck = deck.copy(slides = allLayouts)
      val saved = repo.saveDeck(fullDeck)
      val loaded = repo.loadDecks()
      assertTrue(loaded.any { it.id == saved.id && it.slides.size == 8 })

      val exportStatus = repo.exportDeckPptx(saved)
      assertTrue(exportStatus is ExportStatus.Completed)
      val outFile = File((exportStatus as ExportStatus.Completed).outputPath)
      assertTrue(outFile.exists())

      ZipFile(outFile).use { zip ->
        assertNotNull(zip.getEntry("ppt/presentation.xml"))
        assertNotNull(zip.getEntry("ppt/slides/slide8.xml"))
        assertNotNull(zip.getEntry("ppt/charts/chart1.xml"))
      }

      val dup = repo.duplicateDeck(saved.id)
      assertNotNull(dup)
      repo.deleteDeck(dup!!.id)
      repo.deleteDeck(saved.id)
      outFile.delete()
    }
  }

  @Test
  fun `presentation ViewModel manages slides elements z-order and exports PPTX`() = runTest(testDispatcher) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dispatchers = AppDispatchers(io = testDispatcher, default = testDispatcher, main = testDispatcher)
    val wm = LocalWorkspaceManager(context, dispatchers)
    val registry = ExportEngineRegistry.createProductionRegistry(context, wm, dispatchers = dispatchers)
    val repo = DefaultPresentationRepository(exportRegistry = registry, workspaceManager = wm, dispatchers = dispatchers)
    val vm = PresentationViewModel(repo)
    advanceUntilIdle()

    vm.createDeckFromTemplate(PresentationTemplateStyle.DEFENSE, PresentationAspectRatio.STANDARD_4_3)
    advanceUntilIdle()
    val initialSlides = vm.uiState.value.activeDeck!!.slides.size
    assertEquals(4, initialSlides)

    vm.addSlide(SlideLayoutKind.TWO_COLUMN)
    advanceUntilIdle()
    assertEquals(5, vm.uiState.value.activeDeck!!.slides.size)

    vm.duplicateActiveSlide()
    advanceUntilIdle()
    assertEquals(6, vm.uiState.value.activeDeck!!.slides.size)

    vm.moveActiveSlide(-1)
    advanceUntilIdle()

    vm.addElement(PresentationElementKind.SHAPE)
    vm.updateSelectedElement { it.copy(text = "نکته کلیدی دفاع") }
    vm.changeSelectedElementLayer(-1)
    advanceUntilIdle()

    vm.exportPptx()
    advanceUntilIdle()

    assertEquals(null, vm.uiState.value.errorMessage?.en)
    val exportedPath = vm.uiState.value.exportedPptxPath
    assertNotNull(exportedPath)
    val file = File(exportedPath!!)
    assertTrue(file.exists() && file.length() > 1000L)
    file.delete()
  }
}

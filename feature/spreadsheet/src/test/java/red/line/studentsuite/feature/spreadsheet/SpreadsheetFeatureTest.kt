package red.line.studentsuite.feature.spreadsheet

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
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.feature.spreadsheet.data.DefaultSpreadsheetRepository
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetFilterMode
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetTemplateKind
import red.line.studentsuite.feature.spreadsheet.ui.SpreadsheetViewModel

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpreadsheetFeatureTest {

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
  fun `gradebook template evaluates GPA formula locks protected cells sorts filters and exports XLSX`() = runTest(testDispatcher) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dispatchers = AppDispatchers(io = testDispatcher, default = testDispatcher, main = testDispatcher)
    val wm = LocalWorkspaceManager(context, dispatchers)
    val registry = ExportEngineRegistry.createProductionRegistry(context, wm, dispatchers = dispatchers)
    val repo = DefaultSpreadsheetRepository(exportRegistry = registry, workspaceManager = wm, dispatchers = dispatchers)
    assertTrue(repo.getCapabilities().xlsxEngineImplemented)

    val vm = SpreadsheetViewModel(repo)
    advanceUntilIdle()

    vm.createWorkbook(SpreadsheetTemplateKind.GRADEBOOK)
    advanceUntilIdle()

    // Check weighted GPA in C6 (row 5, col 2): =ROUND(D6/B6,2)
    // (3*18.5 + 3*17 + 3*19 + 2*16.5) / 11 = (55.5+51+57+33)/11 = 196.5/11 = 17.86
    val gpaEval = vm.uiState.value.evaluatedMap[5 to 2]
    assertNotNull(gpaEval)
    assertEquals(17.86, gpaEval!!.numericValue!!, 0.01)

    // Test sheet protection & cell locking
    vm.selectCell(0, 0)
    vm.toggleSelectedCellLocked()
    vm.toggleSheetProtected()
    vm.onFormulaInputChanged("تغییر غیرمجاز")
    vm.commitFormulaInput()
    assertNotNull(vm.uiState.value.errorMessage)
    assertEquals("نام درس", vm.uiState.value.activeSheet!!.cellAt(0, 0)!!.rawInput)
    vm.clearMessages()
    vm.toggleSheetProtected()

    // Test search & filter
    vm.searchAndJump("فیزیک")
    assertEquals(0, vm.uiState.value.searchMatches.size)
    vm.searchAndJump("ساختمان")
    assertEquals(1, vm.uiState.value.searchMatches.size)

    vm.selectCell(1, 2) // column C (scores)
    vm.applyFilter(SpreadsheetFilterMode.GREATER_THAN, "18")
    // Header row 0 + rows 1 (18.5), 3 (19), plus whatever rows >18 match (note row 5 C6=17.86 is NOT > 18)
    val visible = vm.uiState.value.visibleRowIndices
    assertTrue(visible.contains(0))
    assertTrue(visible.contains(1))
    assertTrue(visible.contains(3))
    assertTrue(!visible.contains(2)) // 17 is hidden
    vm.clearFilter()

    // Test sorting descending by score column while preserving header
    vm.sortBySelectedColumn(ascending = false, keepHeaderRow = true)
    advanceUntilIdle()
    val firstDataScore = vm.uiState.value.activeSheet!!.cellAt(1, 2)!!.rawInput.toDouble()
    assertEquals(19.0, firstDataScore, 0.01)

    // Test addSheet + merge + addChart + exportXlsx
    vm.addSheet()
    vm.mergeRange("A1:B1")
    vm.addChart("روند نمره", ExportChartKind.LINE, "A2:A4", "B2:B4")
    advanceUntilIdle()

    vm.exportXlsx()
    advanceUntilIdle()

    assertEquals(null, vm.uiState.value.errorMessage?.en)
    val exportedPath = vm.uiState.value.exportedXlsxPath
    assertNotNull(exportedPath)
    val xlsxFile = File(exportedPath!!)
    assertTrue(xlsxFile.exists() && xlsxFile.length() > 1500L)
    ZipFile(xlsxFile).use { zip ->
      assertNotNull(zip.getEntry("xl/workbook.xml"))
      assertNotNull(zip.getEntry("xl/worksheets/sheet1.xml"))
      assertNotNull(zip.getEntry("xl/worksheets/sheet2.xml"))
      assertNotNull(zip.getEntry("xl/charts/chart1.xml"))
    }
    xlsxFile.delete()
  }

  @Test
  fun `row insertion shifts formula references cleanly`() = runTest(testDispatcher) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dispatchers = AppDispatchers(io = testDispatcher, default = testDispatcher, main = testDispatcher)
    val wm = LocalWorkspaceManager(context, dispatchers)
    val registry = ExportEngineRegistry.createProductionRegistry(context, wm, dispatchers = dispatchers)
    val repo = DefaultSpreadsheetRepository(exportRegistry = registry, workspaceManager = wm, dispatchers = dispatchers)
    val vm = SpreadsheetViewModel(repo)
    advanceUntilIdle()

    vm.createWorkbook(SpreadsheetTemplateKind.BUDGET)
    advanceUntilIdle()

    // Row 5 (B6) has =SUM(B2:B5). Insert row before index 3 -> formula moves to row 6 and shifts range.
    vm.selectCell(3, 1)
    vm.insertRowBeforeSelected()
    advanceUntilIdle()

    val shiftedFormula = vm.uiState.value.activeSheet!!.cellAt(6, 1)!!.rawInput
    assertEquals("=SUM(B2:B6)", shiftedFormula)
  }
}

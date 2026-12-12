package red.line.studentsuite.feature.spreadsheet

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.domain.SpreadsheetCellDataType
import red.line.studentsuite.core.export.xlsx.SpreadsheetFormulaEvaluator
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.feature.spreadsheet.data.DefaultSpreadsheetRepository
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetCell
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetSheet
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetWorkbook
import red.line.studentsuite.feature.spreadsheet.ui.SpreadsheetViewModel

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase6SpreadsheetRegressionTest {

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
  fun `viewmodel and export model evaluate cross sheet references accurately`() = runTest(testDispatcher) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dispatchers = AppDispatchers(io = testDispatcher, default = testDispatcher, main = testDispatcher)
    val wm = LocalWorkspaceManager(context, dispatchers)
    val registry = ExportEngineRegistry.createProductionRegistry(context, wm, dispatchers = dispatchers)
    val repo = DefaultSpreadsheetRepository(exportRegistry = registry, workspaceManager = wm, dispatchers = dispatchers)
    val vm = SpreadsheetViewModel(repo)
    advanceUntilIdle()

    val sheet1 = SpreadsheetSheet(
      id = "s1",
      name = "جمع‌بندی",
      cells = mapOf(
        SpreadsheetSheet.cellKey(0, 0) to SpreadsheetCell(0, 0, SpreadsheetCellDataType.FORMULA, "='داده‌ها'!B2+10"),
        SpreadsheetSheet.cellKey(1, 0) to SpreadsheetCell(1, 0, SpreadsheetCellDataType.FORMULA, "=SUM('داده‌ها'!B2:B3)"),
      ),
    )
    val sheet2 = SpreadsheetSheet(
      id = "s2",
      name = "داده‌ها",
      cells = mapOf(
        SpreadsheetSheet.cellKey(1, 1) to SpreadsheetCell(1, 1, SpreadsheetCellDataType.NUMBER, "15"),
        SpreadsheetSheet.cellKey(2, 1) to SpreadsheetCell(2, 1, SpreadsheetCellDataType.NUMBER, "25"),
      ),
    )
    val workbook = SpreadsheetWorkbook(
      id = "wb-cross",
      title = "آزمون ارجاع بین‌برگه‌ای",
      sheets = listOf(sheet1, sheet2),
    )

    vm.openWorkbook(workbook)
    val a1 = vm.uiState.value.evaluatedMap[0 to 0]
    val a2 = vm.uiState.value.evaluatedMap[1 to 0]
    assertNotNull(a1)
    assertNotNull(a2)
    assertEquals(25.0, a1!!.numericValue!!, 1e-6)
    assertEquals(40.0, a2!!.numericValue!!, 1e-6)

    val exportModel = workbook.toExportWorkbook(SpreadsheetFormulaEvaluator())
    val exportCells = exportModel.sheets[0].cells.associateBy { it.row to it.col }
    assertEquals(25.0, exportCells[0 to 0]!!.evaluatedNumber!!, 1e-6)
    assertEquals(40.0, exportCells[1 to 0]!!.evaluatedNumber!!, 1e-6)
  }
}

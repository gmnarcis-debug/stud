package red.line.studentsuite.core.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExportRegistryTest {
  @Test
  fun `default contract registry keeps scheduled placeholders for all formats`() = runTest {
    val registry = ExportEngineRegistry()
    assertEquals(4, registry.supportedFormats().size)
    ExportFormat.entries.forEach { format ->
      val engine = registry.getEngine(format)
      assertNotNull(engine)
      assertFalse(engine!!.isImplemented)
      val status = engine.export(
        ExportRequest(
          sourceId = "doc-1",
          title = "Sample",
          format = format,
        ),
      )
      assertTrue(status is ExportStatus.EngineScheduled)
    }
  }

  @Test
  fun `production registry enables real PDF engine while keeping DOCX XLSX PPTX scheduled`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val workspaceManager = LocalWorkspaceManager(context)
    val registry = ExportEngineRegistry.createWithPdfEngine(
      context = context,
      workspaceManager = workspaceManager,
    )

    val pdfEngine = registry.getEngine(ExportFormat.PDF)!!
    assertTrue(pdfEngine.isImplemented)
    val pdfStatus = pdfEngine.export(
      ExportRequest(
        sourceId = "doc-pdf-1",
        title = "گزارش آزمایشی",
        format = ExportFormat.PDF,
        plainTextContent = "متن آزمایشی PDF",
      ),
    )
    assertTrue(pdfStatus is ExportStatus.Completed)
    val outFile = File((pdfStatus as ExportStatus.Completed).outputPath)
    assertTrue(outFile.exists() && outFile.length() > 100L)
    outFile.delete()

    listOf(ExportFormat.DOCX, ExportFormat.XLSX, ExportFormat.PPTX).forEach { format ->
      val engine = registry.getEngine(format)!!
      assertFalse(engine.isImplemented)
      val st = engine.export(ExportRequest(sourceId = "doc", title = "Sample", format = format))
      assertTrue(st is ExportStatus.EngineScheduled)
    }
  }

  @Test
  fun `full production registry implements PDF DOCX XLSX and PPTX engines`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val workspaceManager = LocalWorkspaceManager(context)
    val registry = ExportEngineRegistry.createProductionRegistry(
      context = context,
      workspaceManager = workspaceManager,
    )

    ExportFormat.entries.forEach { format ->
      val engine = registry.getEngine(format)!!
      assertTrue("Expected $format engine to be implemented", engine.isImplemented)
      val res = engine.export(
        ExportRequest(
          sourceId = "prod-${format.name}",
          title = "خروجی تست ${format.name}",
          format = format,
          plainTextContent = "محتوای تست فارسی و English",
        ),
      )
      assertTrue("Expected $format export to complete", res is ExportStatus.Completed)
      val outFile = File((res as ExportStatus.Completed).outputPath)
      assertTrue(outFile.exists() && outFile.length() > 128L)
      outFile.delete()
    }
  }
}

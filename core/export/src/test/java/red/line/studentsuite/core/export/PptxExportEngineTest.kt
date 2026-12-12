package red.line.studentsuite.core.export

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.ExportChartSeries
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.PresentationAspectRatio
import red.line.studentsuite.core.export.domain.PresentationExportDocument
import red.line.studentsuite.core.export.domain.PresentationSlideExport
import red.line.studentsuite.core.export.domain.PresentationTemplateStyle
import red.line.studentsuite.core.export.domain.SlideElementExport
import red.line.studentsuite.core.export.domain.SlideLayoutKind
import red.line.studentsuite.core.export.domain.SlideShapeKind
import red.line.studentsuite.core.export.pptx.PptxExportEngine
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PptxExportEngineTest {

  @Test
  fun `exports empty deck and multi-slide rich deck with images tables shapes charts and valid XML`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = LocalWorkspaceManager(context)
    val engine = PptxExportEngine(context, wm)

    // 1. Empty fallback deck
    val emptyRes = engine.export(
      ExportRequest(
        sourceId = "empty-deck",
        title = "ارائه خالی",
        format = ExportFormat.PPTX,
        targetFolder = WorkspaceFolder.PRESENTATIONS,
        presentationDocument = PresentationExportDocument(
          presentationId = "empty-deck",
          title = "ارائه خالی",
          slides = emptyList(),
        ),
      ),
    )
    assertTrue(emptyRes is ExportStatus.Completed)
    val emptyFile = File((emptyRes as ExportStatus.Completed).outputPath)
    val emptyEntries = OoxmlTestHelper.readZipEntries(emptyFile)
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(emptyEntries)
    assertTrue(emptyEntries.containsKey("ppt/presentation.xml"))
    assertTrue(emptyEntries.containsKey("ppt/slides/slide1.xml"))
    emptyFile.delete()

    // 2. Rich deck (4:3 + all element types)
    val imgFile = File(context.cacheDir, "pptx_test_img.png")
    val bmp = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
    FileOutputStream(imgFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    bmp.recycle()

    val deck = PresentationExportDocument(
      presentationId = "rich-deck",
      title = "ارائه دفاع پایان‌نامه",
      author = "مهدی رضایی",
      aspectRatio = PresentationAspectRatio.STANDARD_4_3,
      templateStyle = PresentationTemplateStyle.DEFENSE,
      slides = listOf(
        PresentationSlideExport(
          id = "s1",
          layoutKind = SlideLayoutKind.TITLE,
          elements = listOf(
            SlideElementExport.TextBox(
              id = "t1",
              xFraction = 0.08f,
              yFraction = 0.20f,
              widthFraction = 0.84f,
              heightFraction = 0.25f,
              zOrder = 2,
              text = "تحلیل سیستم‌های Kotlin آفلاین",
              bold = true,
            ),
            SlideElementExport.ShapeBox(
              id = "sh1",
              xFraction = 0.1f,
              yFraction = 0.55f,
              widthFraction = 0.8f,
              heightFraction = 0.15f,
              zOrder = 1,
              shapeKind = SlideShapeKind.ARROW,
            ),
          ),
        ),
        PresentationSlideExport(
          id = "s2",
          layoutKind = SlideLayoutKind.CHART,
          elements = listOf(
            SlideElementExport.ImageBox(
              id = "im1",
              xFraction = 0.05f,
              yFraction = 0.15f,
              widthFraction = 0.35f,
              heightFraction = 0.6f,
              localPath = imgFile.absolutePath,
            ),
            SlideElementExport.ChartBox(
              id = "ch1",
              xFraction = 0.45f,
              yFraction = 0.15f,
              widthFraction = 0.5f,
              heightFraction = 0.6f,
              title = "مقایسه دقت",
              chartKind = ExportChartKind.BAR,
              categories = listOf("روش ۱", "روش ۲"),
              series = listOf(ExportChartSeries("دقت", listOf(82.0, 94.5))),
            ),
            SlideElementExport.TableBox(
              id = "tb1",
              xFraction = 0.05f,
              yFraction = 0.78f,
              widthFraction = 0.9f,
              heightFraction = 0.18f,
              rows = listOf(listOf("معیار", "مقدار"), listOf("زمان", "۱۲ms")),
            ),
          ),
        ),
      ),
    )

    val richRes = engine.export(
      ExportRequest(
        sourceId = deck.presentationId,
        title = deck.title,
        format = ExportFormat.PPTX,
        targetFolder = WorkspaceFolder.PRESENTATIONS,
        presentationDocument = deck,
      ),
    )
    assertTrue(richRes is ExportStatus.Completed)
    val richFile = File((richRes as ExportStatus.Completed).outputPath)
    val entries = OoxmlTestHelper.readZipEntries(richFile)
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(entries)
    assertTrue(entries.containsKey("ppt/slides/slide1.xml"))
    assertTrue(entries.containsKey("ppt/slides/slide2.xml"))
    assertTrue(entries.containsKey("ppt/charts/chart1.xml"))
    assertTrue(entries.keys.any { it.startsWith("ppt/media/image") })
    val slide2Xml = entries["ppt/slides/slide2.xml"]!!.toString(Charsets.UTF_8)
    assertTrue(slide2Xml.contains("<a:tbl>"))
    assertTrue(slide2Xml.contains("<p:pic>"))
    assertTrue(slide2Xml.contains("c:chart"))
    assertEquals(1, entries["ppt/presentation.xml"]!!.toString(Charsets.UTF_8).let { if (it.contains("screen4x3")) 1 else 0 })

    richFile.delete()
    imgFile.delete()
  }

  @Test
  fun `stress exports 25-slide deck cleanly`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = LocalWorkspaceManager(context)
    val engine = PptxExportEngine(context, wm)

    val slides = (1..25).map { idx ->
      PresentationSlideExport(
        id = "slide_$idx",
        layoutKind = SlideLayoutKind.TITLE_CONTENT,
        elements = listOf(
          SlideElementExport.TextBox(
            id = "txt_$idx",
            xFraction = 0.08f,
            yFraction = 0.15f,
            widthFraction = 0.84f,
            heightFraction = 0.30f,
            text = "اسلاید شماره $idx درباره موضوع Presentation $idx",
          ),
          SlideElementExport.ShapeBox(
            id = "shp_$idx",
            xFraction = 0.12f,
            yFraction = 0.55f,
            widthFraction = 0.76f,
            heightFraction = 0.25f,
            shapeKind = SlideShapeKind.ROUNDED_RECTANGLE,
            text = "خلاصه $idx",
          ),
        ),
      )
    }

    val res = engine.export(
      ExportRequest(
        sourceId = "deck-25",
        title = "ارائه ۲۵ اسلایدی",
        format = ExportFormat.PPTX,
        targetFolder = WorkspaceFolder.PRESENTATIONS,
        presentationDocument = PresentationExportDocument("deck-25", "ارائه ۲۵ اسلایدی", slides = slides),
      ),
    )
    assertTrue(res is ExportStatus.Completed)
    val outFile = File((res as ExportStatus.Completed).outputPath)
    val entries = OoxmlTestHelper.readZipEntries(outFile)
    OoxmlTestHelper.assertAllXmlEntriesWellFormed(entries)
    assertTrue(entries.containsKey("ppt/slides/slide25.xml"))
    outFile.delete()
  }
}

package red.line.studentsuite.feature.presentation.domain

import android.content.Intent
import android.net.Uri
import java.util.UUID
import kotlinx.serialization.Serializable
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.ExportChartSeries
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.PdfTextDirectionHint
import red.line.studentsuite.core.export.domain.PresentationAspectRatio
import red.line.studentsuite.core.export.domain.PresentationExportDocument
import red.line.studentsuite.core.export.domain.PresentationSlideExport
import red.line.studentsuite.core.export.domain.PresentationTemplateStyle
import red.line.studentsuite.core.export.domain.SlideElementExport
import red.line.studentsuite.core.export.domain.SlideLayoutKind
import red.line.studentsuite.core.export.domain.SlideShapeKind

@Serializable
enum class PresentationElementKind {
  TEXT,
  IMAGE,
  TABLE,
  CHART,
  SHAPE,
}

@Serializable
data class PresentationElement(
  val id: String = UUID.randomUUID().toString(),
  val kind: PresentationElementKind = PresentationElementKind.TEXT,
  val xFraction: Float = 0.08f,
  val yFraction: Float = 0.16f,
  val widthFraction: Float = 0.84f,
  val heightFraction: Float = 0.22f,
  val zOrder: Int = 0,
  val text: String = "",
  val fontSizePt: Float = 20f,
  val bold: Boolean = false,
  val italic: Boolean = false,
  val textColorHex: Long = 0xFF0F172A,
  val backgroundColorHex: Long = 0L,
  val alignment: PdfTextAlignmentHint = PdfTextAlignmentHint.START,
  val direction: PdfTextDirectionHint = PdfTextDirectionHint.AUTO,
  val imagePath: String = "",
  val caption: String = "",
  val tableRows: List<List<String>> = listOf(
    listOf("شاخص", "مقدار", "وضعیت"),
    listOf("نمونه ۱", "۸۵٪", "مطلوب"),
    listOf("نمونه ۲", "۹۲٪", "عالی"),
  ),
  val chartKind: ExportChartKind = ExportChartKind.BAR,
  val chartTitle: String = "نمودار مقایسه نتایج",
  val chartCategories: List<String> = listOf("گروه الف", "گروه ب", "گروه ج"),
  val chartSeriesName: String = "امتیاز",
  val chartValues: List<Double> = listOf(68.0, 84.0, 91.0),
  val shapeKind: SlideShapeKind = SlideShapeKind.ROUNDED_RECTANGLE,
  val fillColorHex: Long = 0xFFE0E7FF,
  val borderColorHex: Long = 0xFF4338CA,
) {
  fun toExportElement(): SlideElementExport = when (kind) {
    PresentationElementKind.TEXT -> SlideElementExport.TextBox(
      id = id,
      xFraction = xFraction,
      yFraction = yFraction,
      widthFraction = widthFraction,
      heightFraction = heightFraction,
      zOrder = zOrder,
      text = text,
      fontSizePt = fontSizePt,
      bold = bold,
      italic = italic,
      colorHex = textColorHex,
      fillColorHex = backgroundColorHex,
      horizontalAlignment = alignment,
      direction = direction,
    )
    PresentationElementKind.IMAGE -> SlideElementExport.ImageBox(
      id = id,
      xFraction = xFraction,
      yFraction = yFraction,
      widthFraction = widthFraction,
      heightFraction = heightFraction,
      zOrder = zOrder,
      localPath = imagePath,
      caption = caption,
    )
    PresentationElementKind.TABLE -> SlideElementExport.TableBox(
      id = id,
      xFraction = xFraction,
      yFraction = yFraction,
      widthFraction = widthFraction,
      heightFraction = heightFraction,
      zOrder = zOrder,
      rows = tableRows,
    )
    PresentationElementKind.CHART -> SlideElementExport.ChartBox(
      id = id,
      xFraction = xFraction,
      yFraction = yFraction,
      widthFraction = widthFraction,
      heightFraction = heightFraction,
      zOrder = zOrder,
      title = chartTitle,
      chartKind = chartKind,
      categories = chartCategories,
      series = listOf(ExportChartSeries(name = chartSeriesName, values = chartValues)),
    )
    PresentationElementKind.SHAPE -> SlideElementExport.ShapeBox(
      id = id,
      xFraction = xFraction,
      yFraction = yFraction,
      widthFraction = widthFraction,
      heightFraction = heightFraction,
      zOrder = zOrder,
      shapeKind = shapeKind,
      fillColorHex = fillColorHex,
      borderColorHex = borderColorHex,
      text = text,
      textColorHex = textColorHex,
    )
  }
}

@Serializable
data class PresentationSlide(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "اسلاید جدید",
  val layoutKind: SlideLayoutKind = SlideLayoutKind.TITLE_CONTENT,
  val backgroundColorHex: Long = 0xFFFFFFFF,
  val accentColorHex: Long = 0xFF4338CA,
  val showSlideNumber: Boolean = true,
  val elements: List<PresentationElement> = emptyList(),
) {
  fun toExportSlide(): PresentationSlideExport =
    PresentationSlideExport(
      id = id,
      layoutKind = layoutKind,
      backgroundColorHex = backgroundColorHex,
      accentColorHex = accentColorHex,
      showSlideNumber = showSlideNumber,
      elements = elements.map { it.toExportElement() },
    )
}

@Serializable
data class PresentationDeck(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "ارائه دانشگاهی جدید",
  val author: String = "Student Suite",
  val aspectRatio: PresentationAspectRatio = PresentationAspectRatio.WIDESCREEN_16_9,
  val templateStyle: PresentationTemplateStyle = PresentationTemplateStyle.ACADEMIC,
  val slides: List<PresentationSlide> = emptyList(),
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
) {
  fun toExportDocument(): PresentationExportDocument =
    PresentationExportDocument(
      presentationId = id,
      title = title.ifBlank { "Student Suite Presentation" },
      author = author.ifBlank { "Student Suite" },
      aspectRatio = aspectRatio,
      templateStyle = templateStyle,
      slides = slides.map { it.toExportSlide() },
    )
}

data class PresentationCapabilities(
  val items: List<LocalizedText> = listOf(
    LocalizedText("۶ قالب آماده دانشگاهی، دفاع و کلاسی", "6 Academic, Defense & Classroom Templates"),
    LocalizedText("۸ نوع چیدمان اسلاید و چینش لایه‌ها", "8 Slide Layouts & Z-Order Layering"),
    LocalizedText("متن فارسی، تصویر، جدول، نمودار و اشکال", "Persian Text, Images, Tables, Charts & Shapes"),
    LocalizedText("نمایش تمام‌صفحه ارائه بدون نیاز به ابزار جانبی", "Fullscreen Presentation Player"),
    LocalizedText("خروجی واقعی PPTX قابل ویرایش در پاورپوینت", "Real Editable PPTX Export"),
  ),
  val exportEngineReady: Boolean,
  val exportEngineImplemented: Boolean = false,
)

object PresentationTemplates {
  data class PaletteSpec(
    val bgHex: Long,
    val accentHex: Long,
    val textHex: Long,
    val cardBgHex: Long,
  )

  fun paletteFor(style: PresentationTemplateStyle): PaletteSpec = when (style) {
    PresentationTemplateStyle.ACADEMIC -> PaletteSpec(0xFFF8FAFC, 0xFF3730A3, 0xFF0F172A, 0xFFE0E7FF)
    PresentationTemplateStyle.CLASSROOM -> PaletteSpec(0xFFF0F9FF, 0xFF0284C7, 0xFF0C4A6E, 0xFFE0F2FE)
    PresentationTemplateStyle.DEFENSE -> PaletteSpec(0xFFFFFFFF, 0xFFB45309, 0xFF1E293B, 0xFFFEF3C7)
    PresentationTemplateStyle.MINIMAL -> PaletteSpec(0xFFFFFFFF, 0xFF334155, 0xFF0F172A, 0xFFF1F5F9)
    PresentationTemplateStyle.VISUAL -> PaletteSpec(0xFF0F172A, 0xFF10B981, 0xFFF8FAFC, 0xFF1E293B)
    PresentationTemplateStyle.FORMAL -> PaletteSpec(0xFFECFDF5, 0xFF065F46, 0xFF064E3B, 0xFFD1FAE5)
  }

  fun createDeckFromTemplate(
    style: PresentationTemplateStyle,
    aspectRatio: PresentationAspectRatio = PresentationAspectRatio.WIDESCREEN_16_9,
  ): PresentationDeck {
    val now = System.currentTimeMillis()
    val title = localizedTemplateTitle(style)
    return PresentationDeck(
      title = title,
      aspectRatio = aspectRatio,
      templateStyle = style,
      slides = listOf(
        createSlideFromLayout(SlideLayoutKind.TITLE, style),
        createSlideFromLayout(SlideLayoutKind.TITLE_CONTENT, style),
        createSlideFromLayout(SlideLayoutKind.CHART, style),
        createSlideFromLayout(SlideLayoutKind.CLOSING, style),
      ),
      createdAtMillis = now,
      updatedAtMillis = now,
    )
  }

  private fun localizedTemplateTitle(style: PresentationTemplateStyle): String = when (style) {
    PresentationTemplateStyle.ACADEMIC -> "ارائه تحقیق دانشگاهی"
    PresentationTemplateStyle.CLASSROOM -> "اسلاید درس کلاسی"
    PresentationTemplateStyle.DEFENSE -> "جلسه دفاع پایان‌نامه"
    PresentationTemplateStyle.MINIMAL -> "ارائه مینیمال"
    PresentationTemplateStyle.VISUAL -> "ارائه مدرن و تصویری"
    PresentationTemplateStyle.FORMAL -> "گزارش رسمی همایش"
  }

  fun createSlideFromLayout(
    layout: SlideLayoutKind,
    style: PresentationTemplateStyle,
  ): PresentationSlide {
    val p = paletteFor(style)
    return when (layout) {
      SlideLayoutKind.TITLE -> PresentationSlide(
        title = "اسلاید عنوان",
        layoutKind = layout,
        backgroundColorHex = p.bgHex,
        accentColorHex = p.accentHex,
        elements = listOf(
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.08f,
            yFraction = 0.24f,
            widthFraction = 0.84f,
            heightFraction = 0.22f,
            zOrder = 1,
            text = localizedTemplateTitle(style),
            fontSizePt = 32f,
            bold = true,
            textColorHex = p.accentHex,
            alignment = PdfTextAlignmentHint.CENTER,
          ),
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.14f,
            yFraction = 0.50f,
            widthFraction = 0.72f,
            heightFraction = 0.20f,
            zOrder = 2,
            text = "ارائه‌دهنده: دانشجو  •  استاد راهنما  •  نیمسال تحصیلی",
            fontSizePt = 18f,
            textColorHex = p.textHex,
            alignment = PdfTextAlignmentHint.CENTER,
          ),
        ),
      )
      SlideLayoutKind.TITLE_CONTENT -> PresentationSlide(
        title = "مفاهیم اصلی",
        layoutKind = layout,
        backgroundColorHex = p.bgHex,
        accentColorHex = p.accentHex,
        elements = listOf(
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.06f,
            yFraction = 0.08f,
            widthFraction = 0.88f,
            heightFraction = 0.14f,
            zOrder = 1,
            text = "بیان مسأله و اهداف ارائه",
            fontSizePt = 24f,
            bold = true,
            textColorHex = p.accentHex,
          ),
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.06f,
            yFraction = 0.25f,
            widthFraction = 0.88f,
            heightFraction = 0.60f,
            zOrder = 2,
            text = "• تعریف دقیق مسأله و دامنه تحقیق\n• مرور کارهای پیشین و چالش‌ها\n• روش پیشنهادی و معیارهای ارزیابی",
            fontSizePt = 17f,
            textColorHex = p.textHex,
            backgroundColorHex = p.cardBgHex,
          ),
        ),
      )
      SlideLayoutKind.TWO_COLUMN -> PresentationSlide(
        title = "مقایسه دو ستونه",
        layoutKind = layout,
        backgroundColorHex = p.bgHex,
        accentColorHex = p.accentHex,
        elements = listOf(
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.06f,
            yFraction = 0.08f,
            widthFraction = 0.88f,
            heightFraction = 0.12f,
            zOrder = 1,
            text = "مقایسه رویکردها",
            fontSizePt = 24f,
            bold = true,
            textColorHex = p.accentHex,
          ),
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.06f,
            yFraction = 0.24f,
            widthFraction = 0.41f,
            heightFraction = 0.62f,
            zOrder = 2,
            text = "مزایا و نقاط قوت:\n• سرعت اجرای بالا\n• خوانایی و ساختار ماژولار",
            fontSizePt = 16f,
            textColorHex = p.textHex,
            backgroundColorHex = p.cardBgHex,
          ),
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.53f,
            yFraction = 0.24f,
            widthFraction = 0.41f,
            heightFraction = 0.62f,
            zOrder = 3,
            text = "محدودیت‌ها و راهکارها:\n• کنترل مصرف حافظه\n• تست‌های جامع پیش از انتشار",
            fontSizePt = 16f,
            textColorHex = p.textHex,
            backgroundColorHex = p.cardBgHex,
          ),
        ),
      )
      SlideLayoutKind.IMAGE_CAPTION -> PresentationSlide(
        title = "تصویر و توضیح",
        layoutKind = layout,
        backgroundColorHex = p.bgHex,
        accentColorHex = p.accentHex,
        elements = listOf(
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.06f,
            yFraction = 0.08f,
            widthFraction = 0.88f,
            heightFraction = 0.12f,
            zOrder = 1,
            text = "نمودار معماری یا تصویر آزمایش",
            fontSizePt = 22f,
            bold = true,
            textColorHex = p.accentHex,
          ),
          PresentationElement(
            kind = PresentationElementKind.IMAGE,
            xFraction = 0.08f,
            yFraction = 0.24f,
            widthFraction = 0.52f,
            heightFraction = 0.58f,
            zOrder = 2,
            caption = "تصویر پیوست (از ابزار + تصویر انتخاب کنید)",
          ),
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.63f,
            yFraction = 0.24f,
            widthFraction = 0.31f,
            heightFraction = 0.58f,
            zOrder = 3,
            text = "توضیحات تصویر:\nاین شکل اجزای اصلی سامانه و جریان داده را نمایش می‌دهد.",
            fontSizePt = 15f,
            textColorHex = p.textHex,
            backgroundColorHex = p.cardBgHex,
          ),
        ),
      )
      SlideLayoutKind.TABLE -> PresentationSlide(
        title = "جدول مقایسه",
        layoutKind = layout,
        backgroundColorHex = p.bgHex,
        accentColorHex = p.accentHex,
        elements = listOf(
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.06f,
            yFraction = 0.08f,
            widthFraction = 0.88f,
            heightFraction = 0.12f,
            zOrder = 1,
            text = "جدول داده‌ها و نتایج",
            fontSizePt = 22f,
            bold = true,
            textColorHex = p.accentHex,
          ),
          PresentationElement(
            kind = PresentationElementKind.TABLE,
            xFraction = 0.06f,
            yFraction = 0.24f,
            widthFraction = 0.88f,
            heightFraction = 0.58f,
            zOrder = 2,
          ),
        ),
      )
      SlideLayoutKind.CHART -> PresentationSlide(
        title = "تحلیل آماری و نمودار",
        layoutKind = layout,
        backgroundColorHex = p.bgHex,
        accentColorHex = p.accentHex,
        elements = listOf(
          PresentationElement(
            kind = PresentationElementKind.TEXT,
            xFraction = 0.06f,
            yFraction = 0.08f,
            widthFraction = 0.88f,
            heightFraction = 0.12f,
            zOrder = 1,
            text = "ارزیابی کمی نتایج",
            fontSizePt = 22f,
            bold = true,
            textColorHex = p.accentHex,
          ),
          PresentationElement(
            kind = PresentationElementKind.CHART,
            xFraction = 0.08f,
            yFraction = 0.22f,
            widthFraction = 0.84f,
            heightFraction = 0.65f,
            zOrder = 2,
          ),
        ),
      )
      SlideLayoutKind.CLOSING -> PresentationSlide(
        title = "جمع‌بندی و سپاس",
        layoutKind = layout,
        backgroundColorHex = p.bgHex,
        accentColorHex = p.accentHex,
        elements = listOf(
          PresentationElement(
            kind = PresentationElementKind.SHAPE,
            xFraction = 0.14f,
            yFraction = 0.25f,
            widthFraction = 0.72f,
            heightFraction = 0.45f,
            zOrder = 1,
            shapeKind = SlideShapeKind.ROUNDED_RECTANGLE,
            fillColorHex = p.cardBgHex,
            borderColorHex = p.accentHex,
            text = "با سپاس از توجه شما\nآماده پاسخ‌گویی به پرسش‌ها هستم",
            textColorHex = p.textHex,
          ),
        ),
      )
      SlideLayoutKind.BLANK -> PresentationSlide(
        title = "اسلاید آزاد",
        layoutKind = layout,
        backgroundColorHex = p.bgHex,
        accentColorHex = p.accentHex,
        elements = emptyList(),
      )
    }
  }
}

interface PresentationRepository {
  fun getCapabilities(): PresentationCapabilities

  suspend fun loadDecks(): List<PresentationDeck>

  suspend fun saveDeck(deck: PresentationDeck): PresentationDeck

  suspend fun duplicateDeck(deckId: String): PresentationDeck?

  suspend fun deleteDeck(deckId: String)

  suspend fun importSlideImage(uri: Uri): AppResult<String>

  suspend fun exportDeckPptx(deck: PresentationDeck): ExportStatus

  suspend fun copyExportedToUri(sourcePath: String, destinationUri: Uri): AppResult<Long>

  fun createShareIntent(sourcePath: String): AppResult<Intent>
}

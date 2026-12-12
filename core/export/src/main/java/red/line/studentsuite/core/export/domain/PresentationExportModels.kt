package red.line.studentsuite.core.export.domain

enum class PresentationAspectRatio(
  val widthEmu: Long,
  val heightEmu: Long,
  val labelFa: String,
  val labelEn: String,
) {
  WIDESCREEN_16_9(12_192_000L, 6_858_000L, "۱۶:۹ عریض", "16:9 Widescreen"),
  STANDARD_4_3(9_144_000L, 6_858_000L, "۴:۳ کلاسیک", "4:3 Standard"),
}

enum class PresentationTemplateStyle(
  val defaultBgHex: Long,
  val defaultAccentHex: Long,
  val defaultTextHex: Long,
  val labelFa: String,
  val labelEn: String,
) {
  ACADEMIC(0xFFF8FAFC, 0xFF3730A3, 0xFF0F172A, "ارائه علمی", "Scientific"),
  CLASSROOM(0xFFFFFBEB, 0xFF0369A1, 0xFF1E293B, "ارائه کلاسی", "Classroom"),
  DEFENSE(0xFF0F172A, 0xFF818CF8, 0xFFF8FAFC, "دفاع پروژه", "Thesis Defense"),
  MINIMAL(0xFFFFFFFF, 0xFF334155, 0xFF0F172A, "ساده و مینیمال", "Minimal Clean"),
  VISUAL(0xFFF5F3FF, 0xFF7C3AED, 0xFF1E1B4B, "ارائه تصویری", "Visual Showcase"),
  FORMAL(0xFFF1F5F9, 0xFF1E3A8A, 0xFF0F172A, "ارائه رسمی", "Formal Executive"),
}

enum class SlideLayoutKind(
  val labelFa: String,
  val labelEn: String,
) {
  TITLE("اسلاید عنوان", "Title Slide"),
  TITLE_CONTENT("عنوان و محتوا", "Title & Content"),
  TWO_COLUMN("متن دو ستونه", "Two Columns"),
  IMAGE_CAPTION("تصویر و توضیح", "Image & Caption"),
  TABLE("جدول", "Table"),
  CHART("نمودار", "Chart"),
  CLOSING("اسلاید پایانی", "Closing Slide"),
  BLANK("اسلاید خالی", "Blank Slide"),
}

enum class SlideVerticalAlign {
  TOP,
  MIDDLE,
  BOTTOM,
}

enum class SlideShapeKind(
  val ooxmlPrst: String,
  val labelFa: String,
  val labelEn: String,
) {
  RECTANGLE("rect", "مستطیل", "Rectangle"),
  ROUNDED_RECTANGLE("roundRect", "مستطیل گرد", "Rounded Rect"),
  ELLIPSE("ellipse", "بیضی", "Ellipse"),
  TRIANGLE("triangle", "مثلث", "Triangle"),
  CALLOUT("wedgeRoundRectCallout", "کادر راهنما", "Callout"),
  LINE("line", "خط", "Line"),
  ARROW("rightArrow", "فلش", "Arrow"),
}

enum class ExportChartKind(
  val labelFa: String,
  val labelEn: String,
) {
  BAR("ستونی", "Column / Bar"),
  LINE("خطی", "Line"),
  PIE("دایره‌ای", "Pie"),
}

data class ExportChartSeries(
  val name: String,
  val values: List<Double>,
  val colorHex: Long = 0xFF4F46E5,
)

sealed interface SlideElementExport {
  val id: String
  val xFraction: Float
  val yFraction: Float
  val widthFraction: Float
  val heightFraction: Float
  val zOrder: Int

  data class TextBox(
    override val id: String,
    override val xFraction: Float,
    override val yFraction: Float,
    override val widthFraction: Float,
    override val heightFraction: Float,
    override val zOrder: Int = 0,
    val text: String,
    val fontSizePt: Float = 20f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val colorHex: Long = 0xFF0F172A,
    val fillColorHex: Long = 0L,
    val borderColorHex: Long = 0L,
    val direction: PdfTextDirectionHint = PdfTextDirectionHint.AUTO,
    val horizontalAlignment: PdfTextAlignmentHint = PdfTextAlignmentHint.START,
    val verticalAlignment: SlideVerticalAlign = SlideVerticalAlign.TOP,
    val fontStyle: PdfFontStyleHint = PdfFontStyleHint.PERSIAN_SANS,
  ) : SlideElementExport

  data class ImageBox(
    override val id: String,
    override val xFraction: Float,
    override val yFraction: Float,
    override val widthFraction: Float,
    override val heightFraction: Float,
    override val zOrder: Int = 0,
    val localPath: String,
    val caption: String = "",
  ) : SlideElementExport

  data class TableBox(
    override val id: String,
    override val xFraction: Float,
    override val yFraction: Float,
    override val widthFraction: Float,
    override val heightFraction: Float,
    override val zOrder: Int = 0,
    val rows: List<List<String>>,
    val headerFillColorHex: Long = 0xFF3730A3,
    val isRtl: Boolean = true,
  ) : SlideElementExport

  data class ChartBox(
    override val id: String,
    override val xFraction: Float,
    override val yFraction: Float,
    override val widthFraction: Float,
    override val heightFraction: Float,
    override val zOrder: Int = 0,
    val title: String,
    val chartKind: ExportChartKind,
    val categories: List<String>,
    val series: List<ExportChartSeries>,
  ) : SlideElementExport

  data class ShapeBox(
    override val id: String,
    override val xFraction: Float,
    override val yFraction: Float,
    override val widthFraction: Float,
    override val heightFraction: Float,
    override val zOrder: Int = 0,
    val shapeKind: SlideShapeKind,
    val fillColorHex: Long = 0xFFE0E7FF,
    val borderColorHex: Long = 0xFF4338CA,
    val strokeWidthPt: Float = 1.5f,
    val text: String = "",
    val textColorHex: Long = 0xFF1E1B4B,
  ) : SlideElementExport
}

data class PresentationSlideExport(
  val id: String,
  val layoutKind: SlideLayoutKind,
  val backgroundColorHex: Long = 0xFFFFFFFF,
  val accentColorHex: Long = 0xFF4338CA,
  val showSlideNumber: Boolean = true,
  val notes: String = "",
  val elements: List<SlideElementExport>,
)

data class PresentationExportDocument(
  val presentationId: String,
  val title: String,
  val author: String = "",
  val aspectRatio: PresentationAspectRatio = PresentationAspectRatio.WIDESCREEN_16_9,
  val templateStyle: PresentationTemplateStyle = PresentationTemplateStyle.ACADEMIC,
  val slides: List<PresentationSlideExport>,
)

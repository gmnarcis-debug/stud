package red.line.studentsuite.core.export.pdf

import android.content.Context
import android.graphics.Typeface

data class PdfTypefaces(
  val regular: Typeface,
  val bold: Typeface,
  val italic: Typeface,
  val boldItalic: Typeface,
  val latinRegular: Typeface,
  val monospace: Typeface,
)

interface PdfFontProvider {
  fun loadTypefaces(context: Context): PdfTypefaces
}

class DefaultSystemPdfFontProvider : PdfFontProvider {
  override fun loadTypefaces(context: Context): PdfTypefaces {
    val sans = Typeface.SANS_SERIF
    val mono = Typeface.MONOSPACE
    return PdfTypefaces(
      regular = sans,
      bold = Typeface.create(sans, Typeface.BOLD),
      italic = Typeface.create(sans, Typeface.ITALIC),
      boldItalic = Typeface.create(sans, Typeface.BOLD_ITALIC),
      latinRegular = sans,
      monospace = mono,
    )
  }
}

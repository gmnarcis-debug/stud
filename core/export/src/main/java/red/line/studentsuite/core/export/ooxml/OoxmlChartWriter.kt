package red.line.studentsuite.core.export.ooxml

import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.ExportChartSeries

internal object OoxmlChartWriter {

  fun buildChartXml(
    title: String,
    chartKind: ExportChartKind,
    categories: List<String>,
    series: List<ExportChartSeries>,
    categoriesFormula: String? = null,
    seriesValueFormulas: List<String?> = emptyList(),
  ): String {
    val safeCats = if (categories.isEmpty()) listOf("۱") else categories
    val safeSeries = if (series.isEmpty()) {
      listOf(ExportChartSeries(name = "Series 1", values = listOf(1.0)))
    } else {
      series
    }

    return buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<c:chartSpace xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
      append("""<c:lang val="fa-IR"/><c:roundedCorners val="0"/>""")
      append("<c:chart>")
      if (title.isNotBlank()) {
        append("<c:title><c:tx><c:rich><a:bodyPr/><a:lstStyle/>")
        append("""<a:p><a:pPr rtl="${if (OoxmlCommon.containsRtlScript(title)) 1 else 0}" algn="ctr"/><a:r><a:rPr lang="fa-IR" sz="1300" b="1"><a:latin typeface="Plus Jakarta Sans"/><a:cs typeface="Vazirmatn"/></a:rPr><a:t>${OoxmlCommon.escapeXml(title)}</a:t></a:r></a:p>""")
        append("</c:rich></c:tx><c:overlay val=\"0\"/></c:title>")
      } else {
        append("""<c:autoTitleDeleted val="1"/>""")
      }

      append("<c:plotArea><c:layout/>")
      when (chartKind) {
        ExportChartKind.BAR -> {
          append("""<c:barChart><c:barDir val="col"/><c:grouping val="clustered"/><c:varyColors val="0"/>""")
          safeSeries.forEachIndexed { idx, ser ->
            appendSeriesXml(idx, ser, safeCats, categoriesFormula, seriesValueFormulas.getOrNull(idx), includeColor = true)
          }
          append("""<c:axId val="1001"/><c:axId val="1002"/></c:barChart>""")
          appendCategoryAndValueAxesXml()
        }
        ExportChartKind.LINE -> {
          append("""<c:lineChart><c:grouping val="standard"/><c:varyColors val="0"/>""")
          safeSeries.forEachIndexed { idx, ser ->
            appendSeriesXml(idx, ser, safeCats, categoriesFormula, seriesValueFormulas.getOrNull(idx), includeColor = true)
          }
          append("""<c:axId val="1001"/><c:axId val="1002"/></c:lineChart>""")
          appendCategoryAndValueAxesXml()
        }
        ExportChartKind.PIE -> {
          append("""<c:pieChart><c:varyColors val="1"/>""")
          val primary = safeSeries.first()
          appendSeriesXml(0, primary, safeCats, categoriesFormula, seriesValueFormulas.firstOrNull(), includeColor = false)
          append("""<c:firstSliceAng val="0"/></c:pieChart>""")
        }
      }
      append("</c:plotArea>")
      append("""<c:legend><c:legendPos val="b"/><c:overlay val="0"/></c:legend>""")
      append("""<c:plotVisOnly val="1"/>""")
      append("</c:chart></c:chartSpace>")
    }
  }

  private fun StringBuilder.appendSeriesXml(
    index: Int,
    series: ExportChartSeries,
    categories: List<String>,
    categoriesFormula: String?,
    valuesFormula: String?,
    includeColor: Boolean,
  ) {
    val palette = listOf("4F46E5", "0EA5E9", "10B981", "F59E0B", "EC4899")
    val hex = OoxmlCommon.argbToRgbHex(series.colorHex, palette[index % palette.size])
    append("<c:ser><c:idx val=\"$index\"/><c:order val=\"$index\"/>")
    append("<c:tx><c:v>${OoxmlCommon.escapeXml(series.name)}</c:v></c:tx>")
    if (includeColor) {
      append("""<c:spPr><a:solidFill><a:srgbClr val="$hex"/></a:solidFill></c:spPr>""")
    }
    append("<c:cat>")
    if (!categoriesFormula.isNullOrBlank()) {
      append("<c:strRef><c:f>${OoxmlCommon.escapeXml(categoriesFormula)}</c:f>")
      appendStrCache(categories)
      append("</c:strRef>")
    } else {
      appendStrLit(categories)
    }
    append("</c:cat>")

    val vals = categories.indices.map { i -> series.values.getOrElse(i) { 0.0 } }
    append("<c:val>")
    if (!valuesFormula.isNullOrBlank()) {
      append("<c:numRef><c:f>${OoxmlCommon.escapeXml(valuesFormula)}</c:f>")
      appendNumCache(vals)
      append("</c:numRef>")
    } else {
      appendNumLit(vals)
    }
    append("</c:val>")
    append("</c:ser>")
  }

  private fun StringBuilder.appendStrRefHeader(tag: String, items: List<String>) {
    append("""<$tag><c:ptCount val="${items.size}"/>""")
    items.forEachIndexed { idx, value ->
      append("""<c:pt idx="$idx"><c:v>${OoxmlCommon.escapeXml(value)}</c:v></c:pt>""")
    }
    append("</$tag>")
  }

  private fun StringBuilder.appendStrCache(items: List<String>) = appendStrRefHeader("c:strCache", items)
  private fun StringBuilder.appendStrLit(items: List<String>) = appendStrRefHeader("c:strLit", items)

  private fun StringBuilder.appendNumValues(tag: String, values: List<Double>) {
    append("""<$tag><c:formatCode>General</c:formatCode><c:ptCount val="${values.size}"/>""")
    values.forEachIndexed { idx, v ->
      val safe = if (v.isFinite()) v else 0.0
      append("""<c:pt idx="$idx"><c:v>$safe</c:v></c:pt>""")
    }
    append("</$tag>")
  }

  private fun StringBuilder.appendNumCache(values: List<Double>) = appendNumValues("c:numCache", values)
  private fun StringBuilder.appendNumLit(values: List<Double>) = appendNumValues("c:numLit", values)

  private fun StringBuilder.appendCategoryAndValueAxesXml() {
    append(
      """<c:catAx><c:axId val="1001"/><c:scaling><c:orientation val="minMax"/></c:scaling><c:delete val="0"/><c:axPos val="b"/>""" +
        """<c:tickLblPos val="nextTo"/><c:crossAx val="1002"/><c:crosses val="autoZero"/><c:auto val="1"/><c:lblAlgn val="ctr"/></c:catAx>""" +
        """<c:valAx><c:axId val="1002"/><c:scaling><c:orientation val="minMax"/></c:scaling><c:delete val="0"/><c:axPos val="l"/>""" +
        """<c:majorGridlines/><c:tickLblPos val="nextTo"/><c:crossAx val="1001"/><c:crosses val="autoZero"/></c:valAx>""",
    )
  }
}

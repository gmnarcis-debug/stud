package red.line.studentsuite.core.export.pptx

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.PdfFontStyleHint
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.PresentationAspectRatio
import red.line.studentsuite.core.export.domain.PresentationExportDocument
import red.line.studentsuite.core.export.domain.PresentationSlideExport
import red.line.studentsuite.core.export.domain.PresentationTemplateStyle
import red.line.studentsuite.core.export.domain.SlideElementExport
import red.line.studentsuite.core.export.domain.SlideLayoutKind
import red.line.studentsuite.core.export.domain.SlideShapeKind
import red.line.studentsuite.core.export.domain.SlideVerticalAlign
import red.line.studentsuite.core.export.ooxml.OoxmlChartWriter
import red.line.studentsuite.core.export.ooxml.OoxmlCommon

internal class PptxWriter {

  private data class SlideImageRef(
    val rId: String,
    val media: OoxmlCommon.PreparedMediaImage,
  )

  private data class SlideChartRef(
    val rId: String,
    val chartIndex: Int,
    val chartXml: String,
  )

  fun writePptx(
    request: ExportRequest,
    outputFile: File,
    cancelCheck: () -> Unit = {},
  ) {
    outputFile.parentFile?.mkdirs()
    val tempZip = File(outputFile.parentFile, "${outputFile.name}.tmp_${System.nanoTime()}")

    val deck = request.presentationDocument ?: buildFallbackDeck(request)
    val slides = if (deck.slides.isEmpty()) {
      listOf(
        PresentationSlideExport(
          id = "empty_1",
          layoutKind = SlideLayoutKind.TITLE,
          backgroundColorHex = deck.templateStyle.defaultBgHex,
          accentColorHex = deck.templateStyle.defaultAccentHex,
          elements = listOf(
            SlideElementExport.TextBox(
              id = "title_1",
              xFraction = 0.08f,
              yFraction = 0.35f,
              widthFraction = 0.84f,
              heightFraction = 0.25f,
              text = deck.title.ifBlank { "Student Suite Presentation" },
              fontSizePt = 34f,
              bold = true,
              colorHex = deck.templateStyle.defaultTextHex,
              horizontalAlignment = PdfTextAlignmentHint.CENTER,
              verticalAlignment = SlideVerticalAlign.MIDDLE,
            ),
          ),
        ),
      )
    } else {
      deck.slides
    }

    val slideWidthEmu = deck.aspectRatio.widthEmu
    val slideHeightEmu = deck.aspectRatio.heightEmu
    val isoTimestamp = DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC))

    val allMedia = mutableListOf<OoxmlCommon.PreparedMediaImage>()
    val allCharts = mutableListOf<SlideChartRef>()

    val slideMediaMap = HashMap<Int, Map<String, SlideImageRef>>()
    val slideChartMap = HashMap<Int, Map<String, SlideChartRef>>()

    slides.forEachIndexed { sIdx, slide ->
      val mediaForSlide = LinkedHashMap<String, SlideImageRef>()
      val chartsForSlide = LinkedHashMap<String, SlideChartRef>()
      var nextRId = 2 // rId1 -> slideLayout1.xml

      slide.elements.forEach { el ->
        when (el) {
          is SlideElementExport.ImageBox -> {
            if (el.localPath.isNotBlank() && !mediaForSlide.containsKey(el.localPath)) {
              val media = OoxmlCommon.prepareImageForOoxml(
                localPath = el.localPath,
                targetIndex = allMedia.size + 1,
                maxDimensionPx = 1600,
              )
              if (media != null) {
                allMedia.add(media)
                mediaForSlide[el.localPath] = SlideImageRef(rId = "rId${nextRId++}", media = media)
              }
            }
          }
          is SlideElementExport.ChartBox -> {
            val chartIndex = allCharts.size + 1
            val chartXml = OoxmlChartWriter.buildChartXml(
              title = el.title,
              chartKind = el.chartKind,
              categories = el.categories,
              series = el.series,
            )
            val ref = SlideChartRef(rId = "rId${nextRId++}", chartIndex = chartIndex, chartXml = chartXml)
            allCharts.add(ref)
            chartsForSlide[el.id] = ref
          }
          else -> Unit
        }
      }
      slideMediaMap[sIdx] = mediaForSlide
      slideChartMap[sIdx] = chartsForSlide
    }

    try {
      ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip), 16 * 1024)).use { zos ->
        cancelCheck()
        OoxmlCommon.writeZipEntryUtf8(
          zos,
          "[Content_Types].xml",
          buildContentTypesXml(allMedia, slides.size, allCharts.size),
        )
        OoxmlCommon.writeZipEntryUtf8(zos, "_rels/.rels", buildRootRelsXml())
        OoxmlCommon.writeZipEntryUtf8(
          zos,
          "docProps/core.xml",
          buildCorePropsXml(deck.title, deck.author.ifBlank { request.pdfOptions.author }, isoTimestamp),
        )
        OoxmlCommon.writeZipEntryUtf8(zos, "docProps/app.xml", buildAppPropsXml(slides.size))

        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/presentation.xml", buildPresentationXml(slides.size, deck.aspectRatio))
        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/_rels/presentation.xml.rels", buildPresentationRelsXml(slides.size))
        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/presProps.xml", buildPresPropsXml())
        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/viewProps.xml", buildViewPropsXml())
        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/tableStyles.xml", buildTableStylesXml())
        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/theme/theme1.xml", buildThemeXml())
        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/slideMasters/slideMaster1.xml", buildSlideMasterXml())
        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/slideMasters/_rels/slideMaster1.xml.rels", buildSlideMasterRelsXml())
        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/slideLayouts/slideLayout1.xml", buildBlankSlideLayoutXml())
        OoxmlCommon.writeZipEntryUtf8(zos, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", buildSlideLayoutRelsXml())

        allMedia.forEach { media ->
          cancelCheck()
          zos.putNextEntry(ZipEntry("ppt/media/${media.zipFileName}"))
          media.writeTo(zos)
          zos.closeEntry()
        }

        allCharts.forEach { chart ->
          cancelCheck()
          OoxmlCommon.writeZipEntryUtf8(zos, "ppt/charts/chart${chart.chartIndex}.xml", chart.chartXml)
        }

        slides.forEachIndexed { sIdx, slide ->
          cancelCheck()
          val slideNum = sIdx + 1
          val sMedia = slideMediaMap[sIdx].orEmpty()
          val sCharts = slideChartMap[sIdx].orEmpty()

          OoxmlCommon.writeZipEntryUtf8(
            zos,
            "ppt/slides/_rels/slide$slideNum.xml.rels",
            buildSlideRelsXml(sMedia.values.toList(), sCharts.values.toList()),
          )
          OoxmlCommon.writeZipEntryUtf8(
            zos,
            "ppt/slides/slide$slideNum.xml",
            buildSlideXml(
              slide = slide,
              slideNum = slideNum,
              slideWidthEmu = slideWidthEmu,
              slideHeightEmu = slideHeightEmu,
              mediaLookup = { path -> sMedia[path] },
              chartLookup = { elId -> sCharts[elId] },
            ),
          )
        }
        zos.flush()
      }

      if (outputFile.exists()) outputFile.delete()
      if (!tempZip.renameTo(outputFile)) {
        tempZip.copyTo(outputFile, overwrite = true)
        tempZip.delete()
      }
    } catch (t: Throwable) {
      tempZip.delete()
      throw t
    }
  }

  private fun buildSlideXml(
    slide: PresentationSlideExport,
    slideNum: Int,
    slideWidthEmu: Long,
    slideHeightEmu: Long,
    mediaLookup: (String) -> SlideImageRef?,
    chartLookup: (String) -> SlideChartRef?,
  ): String {
    val bgHex = OoxmlCommon.argbToRgbHex(slide.backgroundColorHex, "FFFFFF")
    val accentHex = OoxmlCommon.argbToRgbHex(slide.accentColorHex, "4338CA")
    var nextSpId = 2

    return buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
      append("<p:cSld>")
      append("""<p:bg><p:bgPr><a:solidFill><a:srgbClr val="$bgHex"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>""")
      append("<p:spTree>")
      append("""<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>""")
      append("""<p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>""")

      // Accent top bar for non-blank slides
      if (slide.layoutKind != SlideLayoutKind.BLANK) {
        val barId = nextSpId++
        val barH = 72_000L
        append(
          """<p:sp><p:nvSpPr><p:cNvPr id="$barId" name="AccentBar"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>""" +
            """<p:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$slideWidthEmu" cy="$barH"/></a:xfrm>""" +
            """<a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val="$accentHex"/></a:solidFill><a:ln><a:noFill/></a:ln></p:spPr>""" +
            """<p:txBody><a:bodyPr/><a:lstStyle/><a:p/></p:txBody></p:sp>""",
        )
      }

      slide.elements.sortedBy { it.zOrder }.forEach { el ->
        val x = (el.xFraction.coerceIn(0f, 0.96f) * slideWidthEmu).toLong()
        val y = (el.yFraction.coerceIn(0f, 0.96f) * slideHeightEmu).toLong()
        val cx = (el.widthFraction.coerceIn(0.05f, 1.0f - el.xFraction.coerceIn(0f, 0.94f)) * slideWidthEmu).toLong()
        val cy = (el.heightFraction.coerceIn(0.03f, 1.0f - el.yFraction.coerceIn(0f, 0.94f)) * slideHeightEmu).toLong()

        when (el) {
          is SlideElementExport.TextBox -> {
            val spId = nextSpId++
            appendTextBoxSp(spId, el, x, y, cx, cy)
          }
          is SlideElementExport.ShapeBox -> {
            val spId = nextSpId++
            appendShapeSp(spId, el, x, y, cx, cy)
          }
          is SlideElementExport.ImageBox -> {
            val ref = mediaLookup(el.localPath)
            if (ref != null) {
              val picId = nextSpId++
              val imgHeight = if (el.caption.isNotBlank()) (cy * 0.86).toLong() else cy
              appendImagePic(picId, ref, x, y, cx, imgHeight)
              if (el.caption.isNotBlank()) {
                val capId = nextSpId++
                appendTextBoxSp(
                  spId = capId,
                  box = SlideElementExport.TextBox(
                    id = "${el.id}_cap",
                    xFraction = el.xFraction,
                    yFraction = el.yFraction + el.heightFraction * 0.86f,
                    widthFraction = el.widthFraction,
                    heightFraction = el.heightFraction * 0.14f,
                    text = el.caption,
                    fontSizePt = 13f,
                    italic = true,
                    colorHex = 0xFF475569,
                    horizontalAlignment = PdfTextAlignmentHint.CENTER,
                    verticalAlignment = SlideVerticalAlign.MIDDLE,
                  ),
                  x = x,
                  y = y + imgHeight + 25_000L,
                  cx = cx,
                  cy = (cy - imgHeight).coerceAtLeast(220_000L),
                )
              }
            }
          }
          is SlideElementExport.TableBox -> {
            val tblId = nextSpId++
            appendTableGraphicFrame(tblId, el, x, y, cx, cy)
          }
          is SlideElementExport.ChartBox -> {
            val chartRef = chartLookup(el.id)
            if (chartRef != null) {
              val chId = nextSpId++
              appendChartGraphicFrame(chId, el.title, chartRef.rId, x, y, cx, cy)
            }
          }
        }
      }

      if (slide.showSlideNumber) {
        val numId = nextSpId++
        val boxW = 650_000L
        val boxH = 300_000L
        val boxX = slideWidthEmu - boxW - 240_000L
        val boxY = slideHeightEmu - boxH - 140_000L
        append(
          """<p:sp><p:nvSpPr><p:cNvPr id="$numId" name="SlideNumber"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>""" +
            """<p:spPr><a:xfrm><a:off x="$boxX" y="$boxY"/><a:ext cx="$boxW" cy="$boxH"/></a:xfrm>""" +
            """<a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:noFill/><a:ln><a:noFill/></a:ln></p:spPr>""" +
            """<p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:pPr algn="r"/>""" +
            """<a:fld id="{11223344-5566-7788-99AA-BBCCDDEEFF01}" type="slidenum"><a:rPr lang="fa-IR" sz="1200"><a:solidFill><a:srgbClr val="64748B"/></a:solidFill></a:rPr><a:t>$slideNum</a:t></a:fld>""" +
            """</a:p></p:txBody></p:sp>""",
        )
      }

      append("</p:spTree></p:cSld>")
      append("""<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>""")
      append("</p:sld>")
    }
  }

  private fun StringBuilder.appendTextBoxSp(
    spId: Int,
    box: SlideElementExport.TextBox,
    x: Long,
    y: Long,
    cx: Long,
    cy: Long,
  ) {
    val fillTag = if (box.fillColorHex != 0L) {
      """<a:solidFill><a:srgbClr val="${OoxmlCommon.argbToRgbHex(box.fillColorHex)}"/></a:solidFill>"""
    } else {
      "<a:noFill/>"
    }
    val lineTag = if (box.borderColorHex != 0L) {
      """<a:ln w="19050"><a:solidFill><a:srgbClr val="${OoxmlCommon.argbToRgbHex(box.borderColorHex)}"/></a:solidFill></a:ln>"""
    } else {
      "<a:ln><a:noFill/></a:ln>"
    }
    val anchor = when (box.verticalAlignment) {
      SlideVerticalAlign.TOP -> "t"
      SlideVerticalAlign.MIDDLE -> "ctr"
      SlideVerticalAlign.BOTTOM -> "b"
    }
    append("""<p:sp><p:nvSpPr><p:cNvPr id="$spId" name="TextBox $spId"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>""")
    append("""<p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom>$fillTag$lineTag</p:spPr>""")
    append("""<p:txBody><a:bodyPr wrap="square" anchor="$anchor" lIns="91440" tIns="54864" rIns="91440" bIns="54864"/><a:lstStyle/>""")
    val lines = box.text.split('\n')
    val szHundredth = (box.fontSizePt.coerceIn(9f, 64f) * 100f).toInt()
    val colorHex = OoxmlCommon.argbToRgbHex(box.colorHex, "0F172A")
    val (latinFont, csFont) = when (box.fontStyle) {
      PdfFontStyleHint.MONOSPACE -> "JetBrains Mono" to "JetBrains Mono"
      else -> "Plus Jakarta Sans" to "Vazirmatn"
    }

    lines.forEach { line ->
      val isRtl = OoxmlCommon.isStrongRtlParagraph(line, box.direction)
      val algn = when (box.horizontalAlignment) {
        PdfTextAlignmentHint.CENTER -> "ctr"
        PdfTextAlignmentHint.START -> if (isRtl) "r" else "l"
        PdfTextAlignmentHint.END -> if (isRtl) "l" else "r"
      }
      append("""<a:p><a:pPr rtl="${if (isRtl) 1 else 0}" algn="$algn"/>""")
      val runs = OoxmlCommon.splitBiDiRuns(line, isRtl)
      runs.forEach { run ->
        val langAttr = if (run.isRtl) "fa-IR" else "en-US"
        val bAttr = if (box.bold) """ b="1"""" else ""
        val iAttr = if (box.italic) """ i="1"""" else ""
        append("""<a:r><a:rPr lang="$langAttr" sz="$szHundredth"$bAttr$iAttr dirty="0">""")
        append("""<a:solidFill><a:srgbClr val="$colorHex"/></a:solidFill>""")
        append("""<a:latin typeface="$latinFont"/><a:cs typeface="$csFont"/>""")
        append("""</a:rPr><a:t>${OoxmlCommon.escapeXml(run.text)}</a:t></a:r>""")
      }
      append("""<a:endParaRPr lang="${if (isRtl) "fa-IR" else "en-US"}" sz="$szHundredth"/>""")
      append("</a:p>")
    }
    append("</p:txBody></p:sp>")
  }

  private fun StringBuilder.appendShapeSp(
    spId: Int,
    shape: SlideElementExport.ShapeBox,
    x: Long,
    y: Long,
    cx: Long,
    cy: Long,
  ) {
    val fillHex = OoxmlCommon.argbToRgbHex(shape.fillColorHex, "E0E7FF")
    val borderHex = OoxmlCommon.argbToRgbHex(shape.borderColorHex, "4338CA")
    val strokeEmu = (shape.strokeWidthPt.coerceIn(0.5f, 8f) * 12_700f).toLong()

    if (shape.shapeKind == SlideShapeKind.LINE) {
      append("""<p:cxnSp><p:nvCxnSpPr><p:cNvPr id="$spId" name="Line $spId"/><p:cNvCxnSpPr/><p:nvPr/></p:nvCxnSpPr>""")
      append("""<p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="0"/></a:xfrm>""")
      append("""<a:prstGeom prst="line"><a:avLst/></a:prstGeom><a:ln w="$strokeEmu"><a:solidFill><a:srgbClr val="$borderHex"/></a:solidFill></a:ln></p:spPr></p:cxnSp>""")
      return
    }

    append("""<p:sp><p:nvSpPr><p:cNvPr id="$spId" name="Shape $spId"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>""")
    append("""<p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></a:xfrm>""")
    append("""<a:prstGeom prst="${shape.shapeKind.ooxmlPrst}"><a:avLst/></a:prstGeom>""")
    append("""<a:solidFill><a:srgbClr val="$fillHex"/></a:solidFill>""")
    append("""<a:ln w="$strokeEmu"><a:solidFill><a:srgbClr val="$borderHex"/></a:solidFill></a:ln></p:spPr>""")
    append("""<p:txBody><a:bodyPr wrap="square" anchor="ctr"/><a:lstStyle/>""")
    if (shape.text.isNotBlank()) {
      val isRtl = OoxmlCommon.containsRtlScript(shape.text)
      val txtHex = OoxmlCommon.argbToRgbHex(shape.textColorHex, "1E1B4B")
      append("""<a:p><a:pPr rtl="${if (isRtl) 1 else 0}" algn="ctr"/>""")
      OoxmlCommon.splitBiDiRuns(shape.text, isRtl).forEach { run ->
        append("""<a:r><a:rPr lang="${if (run.isRtl) "fa-IR" else "en-US"}" sz="1500" b="1"><a:solidFill><a:srgbClr val="$txtHex"/></a:solidFill><a:latin typeface="Plus Jakarta Sans"/><a:cs typeface="Vazirmatn"/></a:rPr><a:t>${OoxmlCommon.escapeXml(run.text)}</a:t></a:r>""")
      }
      append("</a:p>")
    } else {
      append("<a:p/>")
    }
    append("</p:txBody></p:sp>")
  }

  private fun StringBuilder.appendImagePic(
    picId: Int,
    ref: SlideImageRef,
    x: Long,
    y: Long,
    cx: Long,
    cy: Long,
  ) {
    append("""<p:pic><p:nvPicPr><p:cNvPr id="$picId" name="${OoxmlCommon.escapeXml(ref.media.zipFileName)}"/><p:cNvPicPr><a:picLocks noChangeAspect="1"/></p:cNvPicPr><p:nvPr/></p:nvPicPr>""")
    append("""<p:blipFill><a:blip r:embed="${ref.rId}"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>""")
    append("""<p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr></p:pic>""")
  }

  private fun StringBuilder.appendTableGraphicFrame(
    tblId: Int,
    table: SlideElementExport.TableBox,
    x: Long,
    y: Long,
    cx: Long,
    cy: Long,
  ) {
    val rows = table.rows.ifEmpty { listOf(listOf(" ")) }
    val colCount = rows.maxOf { it.size }.coerceAtLeast(1)
    val colW = (cx / colCount).coerceAtLeast(457_200L)
    val rowH = (cy / rows.size.coerceAtLeast(1)).coerceIn(320_000L, 900_000L)
    val headerHex = OoxmlCommon.argbToRgbHex(table.headerFillColorHex, "3730A3")

    append("""<p:graphicFrame><p:nvGraphicFramePr><p:cNvPr id="$tblId" name="Table $tblId"/><p:cNvGraphicFramePr><a:graphicFrameLocks noGrp="1"/></p:cNvGraphicFramePr><p:nvPr/></p:nvGraphicFramePr>""")
    append("""<p:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></p:xfrm>""")
    append("""<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/table">""")
    append("""<a:tbl><a:tblPr firstRow="1" bandRow="1"${if (table.isRtl) """ rtl="1"""" else ""}/>""")
    append("<a:tblGrid>")
    repeat(colCount) { append("""<a:gridCol w="$colW"/>""") }
    append("</a:tblGrid>")

    rows.forEachIndexed { rIdx, row ->
      val isHeader = rIdx == 0
      append("""<a:tr h="$rowH">""")
      for (cIdx in 0 until colCount) {
        val text = row.getOrElse(cIdx) { "" }
        val cellRtl = table.isRtl || OoxmlCommon.containsRtlScript(text)
        val fill = when {
          isHeader -> headerHex
          rIdx % 2 == 1 -> "F8FAFC"
          else -> "FFFFFF"
        }
        val textHex = if (isHeader) "FFFFFF" else "1E293B"
        append("""<a:tc><a:txBody><a:bodyPr/><a:lstStyle/><a:p><a:pPr rtl="${if (cellRtl) 1 else 0}" algn="ctr"/>""")
        OoxmlCommon.splitBiDiRuns(text, cellRtl).forEach { run ->
          append("""<a:r><a:rPr lang="${if (run.isRtl) "fa-IR" else "en-US"}" sz="${if (isHeader) 1400 else 1300}"${if (isHeader) """ b="1"""" else ""}><a:solidFill><a:srgbClr val="$textHex"/></a:solidFill><a:latin typeface="Plus Jakarta Sans"/><a:cs typeface="Vazirmatn"/></a:rPr><a:t>${OoxmlCommon.escapeXml(run.text)}</a:t></a:r>""")
        }
        append("""</a:p></a:txBody><a:tcPr><a:solidFill><a:srgbClr val="$fill"/></a:solidFill></a:tcPr></a:tc>""")
      }
      append("</a:tr>")
    }
    append("</a:tbl></a:graphicData></a:graphic></p:graphicFrame>")
  }

  private fun StringBuilder.appendChartGraphicFrame(
    chId: Int,
    title: String,
    rId: String,
    x: Long,
    y: Long,
    cx: Long,
    cy: Long,
  ) {
    append("""<p:graphicFrame><p:nvGraphicFramePr><p:cNvPr id="$chId" name="${OoxmlCommon.escapeXml(title.ifBlank { "Chart $chId" })}"/><p:cNvGraphicFramePr><a:graphicFrameLocks noGrp="1"/></p:cNvGraphicFramePr><p:nvPr/></p:nvGraphicFramePr>""")
    append("""<p:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></p:xfrm>""")
    append("""<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/chart">""")
    append("""<c:chart xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" r:id="$rId"/>""")
    append("""</a:graphicData></a:graphic></p:graphicFrame>""")
  }

  private fun buildFallbackDeck(request: ExportRequest): PresentationExportDocument {
    val lines = request.plainTextContent.orEmpty().lines().filter { it.isNotBlank() }
    val slide = PresentationSlideExport(
      id = "fallback_1",
      layoutKind = SlideLayoutKind.TITLE_CONTENT,
      elements = listOf(
        SlideElementExport.TextBox(
          id = "title",
          xFraction = 0.06f,
          yFraction = 0.08f,
          widthFraction = 0.88f,
          heightFraction = 0.16f,
          text = request.title.ifBlank { "Student Suite" },
          fontSizePt = 28f,
          bold = true,
        ),
        SlideElementExport.TextBox(
          id = "body",
          xFraction = 0.06f,
          yFraction = 0.28f,
          widthFraction = 0.88f,
          heightFraction = 0.62f,
          text = lines.joinToString("\n"),
          fontSizePt = 18f,
        ),
      ),
    )
    return PresentationExportDocument(
      presentationId = request.sourceId,
      title = request.title,
      slides = listOf(slide),
    )
  }

  private fun buildContentTypesXml(
    media: List<OoxmlCommon.PreparedMediaImage>,
    slideCount: Int,
    chartCount: Int,
  ): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
    append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
    append("""<Default Extension="xml" ContentType="application/xml"/>""")
    val exts = media.map { it.extension }.toSet()
    if ("png" in exts) append("""<Default Extension="png" ContentType="image/png"/>""")
    if ("jpg" in exts) append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
    append("""<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""")
    append("""<Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>""")
    append("""<Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""")
    append("""<Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>""")
    append("""<Override PartName="/ppt/presProps.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presProps+xml"/>""")
    append("""<Override PartName="/ppt/viewProps.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.viewProps+xml"/>""")
    append("""<Override PartName="/ppt/tableStyles.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.tableStyles+xml"/>""")
    for (i in 1..slideCount) {
      append("""<Override PartName="/ppt/slides/slide$i.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""")
    }
    for (c in 1..chartCount) {
      append("""<Override PartName="/ppt/charts/chart$c.xml" ContentType="application/vnd.openxmlformats-officedocument.drawingml.chart+xml"/>""")
    }
    append("""<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-officedocument.package.core-properties+xml"/>""")
    append("""<Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>""")
    append("</Types>")
  }

  private fun buildRootRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
      """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>""" +
      """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>""" +
      """<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>""" +
      """</Relationships>"""

  private fun buildCorePropsXml(title: String, author: String, isoDate: String): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" """ +
      """xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/" """ +
      """xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">""" +
      """<dc:title>${OoxmlCommon.escapeXml(title.ifBlank { "Student Suite Presentation" })}</dc:title>""" +
      """<dc:creator>${OoxmlCommon.escapeXml(author.ifBlank { "Student Suite" })}</dc:creator>""" +
      """<dcterms:created xsi:type="dcterms:W3CDTF">$isoDate</dcterms:created>""" +
      """<dcterms:modified xsi:type="dcterms:W3CDTF">$isoDate</dcterms:modified>""" +
      """</cp:coreProperties>"""

  private fun buildAppPropsXml(slideCount: Int): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties">""" +
      """<Application>Student Suite Android</Application><Slides>$slideCount</Slides></Properties>"""

  private fun buildPresentationXml(slideCount: Int, ratio: PresentationAspectRatio): String = buildString {
    val typeAttr = if (ratio == PresentationAspectRatio.WIDESCREEN_16_9) "screen16x9" else "screen4x3"
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" saveSubsetFonts="1">""")
    append("""<p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>""")
    append("<p:sldIdLst>")
    for (i in 1..slideCount) {
      val sldId = 255 + i
      val rId = "rId${i + 5}"
      append("""<p:sldId id="$sldId" r:id="$rId"/>""")
    }
    append("</p:sldIdLst>")
    append("""<p:sldSz cx="${ratio.widthEmu}" cy="${ratio.heightEmu}" type="$typeAttr"/>""")
    append("""<p:notesSz cx="6858000" cy="9144000"/>""")
    append("</p:presentation>")
  }

  private fun buildPresentationRelsXml(slideCount: Int): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
    append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
    append("""<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/presProps" Target="presProps.xml"/>""")
    append("""<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/viewProps" Target="viewProps.xml"/>""")
    append("""<Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/tableStyles" Target="tableStyles.xml"/>""")
    append("""<Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>""")
    for (i in 1..slideCount) {
      append("""<Relationship Id="rId${i + 5}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide$i.xml"/>""")
    }
    append("</Relationships>")
  }

  private fun buildSlideRelsXml(
    images: List<SlideImageRef>,
    charts: List<SlideChartRef>,
  ): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
    append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>""")
    images.forEach { img ->
      append("""<Relationship Id="${img.rId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/${img.media.zipFileName}"/>""")
    }
    charts.forEach { ch ->
      append("""<Relationship Id="${ch.rId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart" Target="../charts/chart${ch.chartIndex}.xml"/>""")
    }
    append("</Relationships>")
  }

  private fun buildSlideMasterXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""" +
      """<p:cSld><p:bg><p:bgRef idx="1001"><a:schemeClr val="bg1"/></p:bgRef></p:bg><p:spTree>""" +
      """<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>""" +
      """<p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>""" +
      """</p:spTree></p:cSld>""" +
      """<p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>""" +
      """<p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst></p:sldMaster>"""

  private fun buildSlideMasterRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
      """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>""" +
      """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>""" +
      """</Relationships>"""

  private fun buildBlankSlideLayoutXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1">""" +
      """<p:cSld name="Blank"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>""" +
      """<p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>""" +
      """</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>"""

  private fun buildSlideLayoutRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
      """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>""" +
      """</Relationships>"""

  private fun buildPresPropsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:presentationPr xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"/>"""

  private fun buildViewPropsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:viewPr xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"/>"""

  private fun buildTableStylesXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><a:tblStyleLst xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" def="{5C22544A-7EE6-4342-B048-85BDC9FD1C3A}"/>"""

  private fun buildThemeXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="StudentSuiteTheme">""" +
      """<a:themeElements><a:clrScheme name="StudentSuite">""" +
      """<a:dk1><a:srgbClr val="0F172A"/></a:dk1><a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>""" +
      """<a:dk2><a:srgbClr val="1E293B"/></a:dk2><a:lt2><a:srgbClr val="F8FAFC"/></a:lt2>""" +
      """<a:accent1><a:srgbClr val="4F46E5"/></a:accent1><a:accent2><a:srgbClr val="0EA5E9"/></a:accent2>""" +
      """<a:accent3><a:srgbClr val="10B981"/></a:accent3><a:accent4><a:srgbClr val="F59E0B"/></a:accent4>""" +
      """<a:accent5><a:srgbClr val="7C3AED"/></a:accent5><a:accent6><a:srgbClr val="EC4899"/></a:accent6>""" +
      """<a:hlink><a:srgbClr val="2563EB"/></a:hlink><a:folHlink><a:srgbClr val="7C3AED"/></a:folHlink>""" +
      """</a:clrScheme><a:fontScheme name="StudentSuiteFonts">""" +
      """<a:majorFont><a:latin typeface="Plus Jakarta Sans"/><a:ea typeface=""/><a:cs typeface="Vazirmatn"/></a:majorFont>""" +
      """<a:minorFont><a:latin typeface="Plus Jakarta Sans"/><a:ea typeface=""/><a:cs typeface="Vazirmatn"/></a:minorFont>""" +
      """</a:fontScheme><a:fmtScheme name="StudentSuiteFormats"><a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst><a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst></a:fmtScheme>""" +
      """</a:themeElements></a:theme>"""
}

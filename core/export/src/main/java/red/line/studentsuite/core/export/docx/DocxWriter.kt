package red.line.studentsuite.core.export.docx

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import red.line.studentsuite.core.export.domain.AcademicResearchDocument
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.export.domain.PdfFontStyleHint
import red.line.studentsuite.core.export.domain.PdfOrientation
import red.line.studentsuite.core.export.domain.PdfPageSize
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.PdfTextDirectionHint
import red.line.studentsuite.core.export.ooxml.OoxmlCommon

internal class DocxWriter {

  private data class ImageRel(
    val rId: String,
    val media: OoxmlCommon.PreparedMediaImage,
  )

  fun writeDocx(
    request: ExportRequest,
    outputFile: File,
    cancelCheck: () -> Unit = {},
  ) {
    outputFile.parentFile?.mkdirs()
    val tempZip = File(outputFile.parentFile, "${outputFile.name}.tmp_${System.nanoTime()}")

    val options = request.pdfOptions
    val pageWidthPt = options.effectivePageWidthPt()
    val pageHeightPt = options.effectivePageHeightPt()
    val marginTwips = (options.marginPt.coerceIn(24, 96) * 20)
    val contentWidthEmu = ((pageWidthPt - 2 * options.marginPt.coerceIn(24, 96)).coerceAtLeast(180) * 12_700L)

    val isDocRtl = detectDocumentRtl(request)
    val generatedDate = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
    val isoTimestamp = DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC))

    val imageRels = mutableListOf<ImageRel>()
    val preparedImagesByPath = LinkedHashMap<String, ImageRel>()
    var nextRelNumber = 7 // rId1..rId6 reserved for styles, numbering, settings, header, footer, footnotes

    fun registerImage(path: String): ImageRel? {
      if (path.isBlank()) return null
      preparedImagesByPath[path]?.let { return it }
      val media = OoxmlCommon.prepareImageForOoxml(path, targetIndex = imageRels.size + 1, maxDimensionPx = 1600)
        ?: return null
      val rel = ImageRel(rId = "rId${nextRelNumber++}", media = media)
      preparedImagesByPath[path] = rel
      imageRels.add(rel)
      return rel
    }

    // Pre-scan image references (streamed metadata only, bitmaps scaled on demand if oversized)
    collectImagePaths(request).forEach { registerImage(it) }

    val footnotes = request.academicDocument?.footnotes.orEmpty().filter { it.isNotBlank() }

    try {
      ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip), 16 * 1024)).use { zos ->
        cancelCheck()
        OoxmlCommon.writeZipEntryUtf8(
          zos,
          "[Content_Types].xml",
          buildContentTypesXml(imageRels.map { it.media }, footnotes.isNotEmpty()),
        )
        OoxmlCommon.writeZipEntryUtf8(zos, "_rels/.rels", buildRootRelsXml())
        OoxmlCommon.writeZipEntryUtf8(zos, "docProps/core.xml", buildCorePropsXml(request.title, options.author, isoTimestamp))
        OoxmlCommon.writeZipEntryUtf8(zos, "docProps/app.xml", buildAppPropsXml())
        OoxmlCommon.writeZipEntryUtf8(zos, "word/_rels/document.xml.rels", buildDocumentRelsXml(imageRels, footnotes.isNotEmpty()))
        OoxmlCommon.writeZipEntryUtf8(zos, "word/styles.xml", buildStylesXml(options, isDocRtl))
        OoxmlCommon.writeZipEntryUtf8(zos, "word/numbering.xml", buildNumberingXml(isDocRtl))
        OoxmlCommon.writeZipEntryUtf8(zos, "word/settings.xml", buildSettingsXml(hasToc = request.academicDocument?.includeTableOfContents == true))
        OoxmlCommon.writeZipEntryUtf8(zos, "word/header1.xml", buildHeaderXml(request, options, generatedDate, isDocRtl))
        OoxmlCommon.writeZipEntryUtf8(zos, "word/footer1.xml", buildFooterXml(options, isDocRtl))
        if (footnotes.isNotEmpty()) {
          OoxmlCommon.writeZipEntryUtf8(zos, "word/footnotes.xml", buildFootnotesXml(footnotes, isDocRtl))
        }

        // Write media entries
        imageRels.forEach { rel ->
          cancelCheck()
          zos.putNextEntry(ZipEntry("word/media/${rel.media.zipFileName}"))
          rel.media.writeTo(zos)
          zos.closeEntry()
        }

        // Stream word/document.xml directly to ZipOutputStream to keep memory constant even for huge docs
        cancelCheck()
        zos.putNextEntry(ZipEntry("word/document.xml"))
        val writer = OutputStreamWriter(zos, Charsets.UTF_8)
        writeDocumentBodyXml(
          writer = writer,
          request = request,
          options = options,
          pageWidthPt = pageWidthPt,
          pageHeightPt = pageHeightPt,
          marginTwips = marginTwips,
          contentWidthEmu = contentWidthEmu,
          isDocRtl = isDocRtl,
          generatedDate = generatedDate,
          imageResolver = { path -> preparedImagesByPath[path] },
          footnotes = footnotes,
          cancelCheck = cancelCheck,
        )
        writer.flush()
        zos.closeEntry()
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

  private fun collectImagePaths(request: ExportRequest): List<String> {
    val paths = mutableListOf<String>()
    request.notebookDocument?.pages?.forEach { page ->
      page.blocks.forEach { block ->
        if (block is NotebookExportBlock.ImageRef) paths.add(block.localPath)
      }
    }
    request.academicDocument?.chapters?.forEach { ch ->
      ch.bodyBlocks.forEach { block ->
        if (block is NotebookExportBlock.ImageRef) paths.add(block.localPath)
      }
    }
    return paths
  }

  private fun writeDocumentBodyXml(
    writer: OutputStreamWriter,
    request: ExportRequest,
    options: PdfExportOptions,
    pageWidthPt: Int,
    pageHeightPt: Int,
    marginTwips: Int,
    contentWidthEmu: Long,
    isDocRtl: Boolean,
    generatedDate: String,
    imageResolver: (String) -> ImageRel?,
    footnotes: List<String>,
    cancelCheck: () -> Unit,
  ) {
    writer.write(
      """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
        """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" """ +
        """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" """ +
        """xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" """ +
        """xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" """ +
        """xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture" """ +
        """xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math">""" +
        "<w:body>",
    )

    var nextShapeId = 1
    var blockCounter = 0

    fun writeBlock(block: NotebookExportBlock) {
      if (++blockCounter % 50 == 0) cancelCheck()
      when (block) {
        is NotebookExportBlock.Heading -> {
          val styleId = when {
            block.level <= 1 -> "Heading1"
            block.level == 2 -> "Heading2"
            else -> "Heading3"
          }
          val sizePt = when {
            block.level <= 1 -> 18f
            block.level == 2 -> 15f
            else -> 13f
          }
          writeStyledParagraph(
            writer = writer,
            text = block.text,
            styleId = styleId,
            fontSizePt = sizePt,
            bold = true,
            colorHex = "1E1B4B",
            direction = block.direction,
            options = options,
            spaceBeforePt = 10f,
            spaceAfterPt = 4f,
          )
        }
        is NotebookExportBlock.Paragraph -> {
          writeStyledParagraph(
            writer = writer,
            text = block.text,
            styleId = if (block.isBullet || block.indexNumber != null) "ListParagraph" else "Normal",
            fontSizePt = block.fontSizePt ?: options.baseFontSizePt,
            bold = block.bold,
            italic = block.italic,
            underline = block.underline,
            strikethrough = block.strikethrough,
            colorHex = OoxmlCommon.argbToRgbHex(block.textColorHex, "181822"),
            direction = block.direction,
            alignment = block.alignment,
            fontStyle = block.fontStyle,
            indentLevel = block.indentLevel,
            numId = when {
              block.isBullet -> 1
              block.indexNumber != null -> 2
              else -> null
            },
            options = options,
          )
        }
        is NotebookExportBlock.Table -> {
          writeTable(writer, block.rows, options, defaultRtl = isDocRtl)
        }
        is NotebookExportBlock.Formula -> {
          if (block.expression.isNotBlank()) {
            writeFormulaParagraph(writer, block.expression)
          }
        }
        is NotebookExportBlock.Callout -> {
          writeCalloutBox(writer, block.kind, block.text, options, defaultRtl = isDocRtl)
        }
        is NotebookExportBlock.ImageRef -> {
          val rel = imageResolver(block.localPath)
          if (rel != null) {
            writeImageParagraph(writer, rel, nextShapeId++, contentWidthEmu, block.caption, options)
          } else if (block.caption.isNotBlank()) {
            writeStyledParagraph(
              writer = writer,
              text = "[تصویر: ${block.caption}]",
              italic = true,
              colorHex = "64748B",
              options = options,
            )
          }
        }
        is NotebookExportBlock.DatePageStamp -> {
          if (block.label.isNotBlank()) {
            writeStyledParagraph(
              writer = writer,
              text = block.label,
              fontSizePt = 9.5f,
              colorHex = "64748B",
              alignment = PdfTextAlignmentHint.END,
              options = options,
            )
          }
        }
      }
    }

    when {
      request.academicDocument != null -> {
        val doc = request.academicDocument
        writeAcademicCoverPage(writer, doc, generatedDate, options, isDocRtl)
        if (doc.includeTableOfContents && doc.chapters.isNotEmpty()) {
          writeAcademicTocPage(writer, doc, options, isDocRtl)
        }
        if (doc.abstractText.isNotBlank()) {
          writeStyledParagraph(
            writer = writer,
            text = if (isDocRtl) "چکیده" else "Abstract",
            styleId = "Heading1",
            fontSizePt = 16f,
            bold = true,
            colorHex = "312E81",
            direction = if (isDocRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
            options = options,
            spaceAfterPt = 6f,
          )
          writeStyledParagraph(
            writer = writer,
            text = doc.abstractText,
            fontSizePt = options.baseFontSizePt,
            options = options,
            spaceAfterPt = 10f,
          )
        }

        if (footnotes.isNotEmpty()) {
          // Attach footnote references cleanly at bottom of first chapter or opening summary
          // Wait: attach references on first chapter heading or after abstract if chapters empty
        }

        doc.chapters.forEachIndexed { chIdx, chapter ->
          cancelCheck()
          if (chIdx > 0) {
            writer.write("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
          }
          val chRtl = OoxmlCommon.isStrongRtlParagraph(chapter.title, PdfTextDirectionHint.AUTO)
          writeStyledParagraph(
            writer = writer,
            text = chapter.title,
            styleId = "Heading1",
            fontSizePt = 16f,
            bold = true,
            colorHex = "312E81",
            direction = if (chRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
            options = options,
            spaceAfterPt = 6f,
            footnoteIdsToAttach = if (chIdx == 0) (1..footnotes.size).toList() else emptyList(),
          )
          chapter.bodyBlocks.forEach { block -> writeBlock(block) }
        }

        if (doc.chapters.isEmpty() && footnotes.isNotEmpty()) {
          writeStyledParagraph(
            writer = writer,
            text = if (isDocRtl) "یادداشت‌های تکمیلی" else "Notes",
            fontSizePt = options.baseFontSizePt,
            options = options,
            footnoteIdsToAttach = (1..footnotes.size).toList(),
          )
        }

        if (doc.references.isNotEmpty()) {
          writeStyledParagraph(
            writer = writer,
            text = if (isDocRtl) "منابع و مآخذ" else "References",
            styleId = "Heading1",
            fontSizePt = 15f,
            bold = true,
            colorHex = "312E81",
            direction = if (isDocRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
            options = options,
            spaceBeforePt = 14f,
            spaceAfterPt = 6f,
          )
          doc.references.forEachIndexed { i, refText ->
            writeStyledParagraph(
              writer = writer,
              text = refText,
              styleId = "ListParagraph",
              fontSizePt = (options.baseFontSizePt - 0.5f).coerceAtLeast(10f),
              numId = 2,
              options = options,
            )
          }
        }
      }

      request.notebookDocument != null -> {
        val nb = request.notebookDocument
        writeStyledParagraph(
          writer = writer,
          text = nb.title,
          styleId = "Title",
          fontSizePt = 20f,
          bold = true,
          colorHex = "1E1B4B",
          options = options,
          spaceAfterPt = 4f,
        )
        val meta = listOf(nb.courseName, nb.semesterName).filter { it.isNotBlank() }.joinToString(" • ")
        if (meta.isNotBlank()) {
          writeStyledParagraph(
            writer = writer,
            text = meta,
            styleId = "Subtitle",
            fontSizePt = 11f,
            colorHex = "475569",
            options = options,
            spaceAfterPt = 10f,
          )
        }
        nb.pages.forEachIndexed { idx, page ->
          cancelCheck()
          if (idx > 0) {
            writer.write("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
          }
          if (page.title.isNotBlank()) {
            writeStyledParagraph(
              writer = writer,
              text = "${page.pageNumber}. ${page.title}",
              styleId = "Heading1",
              fontSizePt = 15f,
              bold = true,
              colorHex = "3730A3",
              options = options,
              spaceAfterPt = 6f,
            )
          }
          page.blocks.forEach { block -> writeBlock(block) }
        }
      }

      else -> {
        if (request.title.isNotBlank()) {
          writeStyledParagraph(
            writer = writer,
            text = request.title,
            styleId = "Title",
            fontSizePt = 19f,
            bold = true,
            colorHex = "1E1B4B",
            options = options,
            spaceAfterPt = 8f,
          )
        }
        val lines = request.plainTextContent.orEmpty().split('\n')
        if (lines.isEmpty()) {
          writer.write("<w:p/>")
        } else {
          lines.forEach { line ->
            cancelCheck()
            writeStyledParagraph(writer = writer, text = line, options = options)
          }
        }
      }
    }

    // Ensure non-empty body before sectPr
    writer.write("<w:p/>")

    // Section Properties (Page size, orientation, margins, RTL page grid, headers & footers)
    val wTwips = pageWidthPt * 20
    val hTwips = pageHeightPt * 20
    val orientAttr = if (options.orientation == PdfOrientation.LANDSCAPE) """ w:orient="landscape"""" else ""
    val hasCover = request.academicDocument != null

    writer.write("<w:sectPr>")
    writer.write("""<w:headerReference w:type="default" r:id="rId4"/>""")
    writer.write("""<w:footerReference w:type="default" r:id="rId5"/>""")
    writer.write("""<w:pgSz w:w="$wTwips" w:h="$hTwips"$orientAttr/>""")
    writer.write("""<w:pgMar w:top="$marginTwips" w:right="$marginTwips" w:bottom="$marginTwips" w:left="$marginTwips" w:header="540" w:footer="540" w:gutter="0"/>""")
    if (hasCover) {
      writer.write("<w:titlePg/>")
    }
    if (isDocRtl) {
      writer.write("<w:bidi/>")
    }
    writer.write("</w:sectPr>")
    writer.write("</w:body></w:document>")
  }

  private fun writeAcademicCoverPage(
    writer: OutputStreamWriter,
    doc: AcademicResearchDocument,
    generatedDate: String,
    options: PdfExportOptions,
    isDocRtl: Boolean,
  ) {
    val coverRtl = OoxmlCommon.isStrongRtlParagraph(doc.title + doc.universityName, PdfTextDirectionHint.AUTO)
    val typeLabel = if (coverRtl) doc.documentType.labelFa else doc.documentType.labelEn

    if (doc.universityName.isNotBlank()) {
      writeStyledParagraph(
        writer = writer,
        text = doc.universityName,
        fontSizePt = 14f,
        bold = true,
        colorHex = "334155",
        alignment = PdfTextAlignmentHint.CENTER,
        direction = if (coverRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
        options = options,
        spaceBeforePt = 24f,
        spaceAfterPt = 6f,
      )
    }
    writeStyledParagraph(
      writer = writer,
      text = typeLabel,
      fontSizePt = 11.5f,
      bold = true,
      colorHex = "4338CA",
      alignment = PdfTextAlignmentHint.CENTER,
      direction = if (coverRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
      options = options,
      spaceAfterPt = 28f,
    )
    if (doc.courseName.isNotBlank()) {
      writeStyledParagraph(
        writer = writer,
        text = doc.courseName,
        fontSizePt = 13f,
        colorHex = "4F46E5",
        alignment = PdfTextAlignmentHint.CENTER,
        direction = if (coverRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
        options = options,
        spaceAfterPt = 16f,
      )
    }

    writeStyledParagraph(
      writer = writer,
      text = doc.title,
      styleId = "Title",
      fontSizePt = 24f,
      bold = true,
      colorHex = "1E1B4B",
      alignment = PdfTextAlignmentHint.CENTER,
      direction = if (coverRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
      options = options,
      spaceAfterPt = 10f,
    )
    if (doc.subtitle.isNotBlank()) {
      writeStyledParagraph(
        writer = writer,
        text = doc.subtitle,
        styleId = "Subtitle",
        fontSizePt = 14f,
        colorHex = "475569",
        alignment = PdfTextAlignmentHint.CENTER,
        direction = if (coverRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
        options = options,
        spaceAfterPt = 28f,
      )
    }
    if (doc.recipientLine.isNotBlank()) {
      writeStyledParagraph(
        writer = writer,
        text = doc.recipientLine,
        fontSizePt = 12f,
        bold = true,
        colorHex = "1E293B",
        alignment = PdfTextAlignmentHint.CENTER,
        direction = if (coverRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
        options = options,
        spaceAfterPt = 12f,
      )
    }

    val metaLines = buildList {
      if (doc.studentName.isNotBlank()) {
        add(if (coverRtl) "نگارش / پژوهشگر: ${doc.studentName}" else "Author / Student: ${doc.studentName}")
      }
      if (doc.professorName.isNotBlank()) {
        add(if (coverRtl) "استاد راهنما / درس: ${doc.professorName}" else "Instructor / Advisor: ${doc.professorName}")
      }
      if (doc.academicYear.isNotBlank()) {
        add(if (coverRtl) "نیمسال / سال تحصیلی: ${doc.academicYear}" else "Term / Year: ${doc.academicYear}")
      }
      if (options.showGeneratedDate) {
        add(generatedDate)
      }
    }
    metaLines.forEachIndexed { idx, line ->
      writeStyledParagraph(
        writer = writer,
        text = line,
        fontSizePt = 12f,
        colorHex = "334155",
        alignment = PdfTextAlignmentHint.CENTER,
        direction = if (coverRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
        options = options,
        spaceBeforePt = if (idx == 0) 36f else 2f,
        spaceAfterPt = 4f,
      )
    }
    writer.write("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
  }

  private fun writeAcademicTocPage(
    writer: OutputStreamWriter,
    doc: AcademicResearchDocument,
    options: PdfExportOptions,
    isDocRtl: Boolean,
  ) {
    writeStyledParagraph(
      writer = writer,
      text = if (isDocRtl) "فهرست مطالب" else "Table of Contents",
      styleId = "TOCHeading",
      fontSizePt = 16f,
      bold = true,
      colorHex = "1E1B4B",
      direction = if (isDocRtl) PdfTextDirectionHint.RTL else PdfTextDirectionHint.LTR,
      options = options,
      spaceAfterPt = 8f,
    )
    // Standard Word TOC field (automatically updated by Word on open because settings.xml has updateFields=true)
    writer.write(
      """<w:p><w:pPr>${if (isDocRtl) "<w:bidi/>" else ""}</w:pPr>""" +
        """<w:fldSimple w:instr="TOC \o &quot;1-3&quot; \h \z \u">""" +
        """<w:r><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Vazirmatn"/>${if (isDocRtl) "<w:rtl/>" else ""}</w:rPr>""" +
        """<w:t>${OoxmlCommon.escapeXml(if (isDocRtl) "فهرست سرصفحه‌ها (برای به‌روزرسانی شماره صفحات در Word راست‌کلیک و Update Field را بزنید)" else "Automatic Table of Contents (Right-click -> Update Field in Word)")}</w:t></w:r>""" +
        """</w:fldSimple></w:p>""",
    )
    doc.chapters.forEachIndexed { idx, chapter ->
      writeStyledParagraph(
        writer = writer,
        text = "${idx + 1}. ${chapter.title}",
        fontSizePt = 11.5f,
        colorHex = "334155",
        indentLevel = 1,
        options = options,
        spaceAfterPt = 3f,
      )
    }
    writer.write("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
  }

  private fun writeStyledParagraph(
    writer: OutputStreamWriter,
    text: String,
    styleId: String? = null,
    fontSizePt: Float = 12f,
    bold: Boolean = false,
    italic: Boolean = false,
    underline: Boolean = false,
    strikethrough: Boolean = false,
    colorHex: String = "181822",
    direction: PdfTextDirectionHint = PdfTextDirectionHint.AUTO,
    alignment: PdfTextAlignmentHint = PdfTextAlignmentHint.START,
    fontStyle: PdfFontStyleHint = PdfFontStyleHint.PERSIAN_SANS,
    indentLevel: Int = 0,
    numId: Int? = null,
    options: PdfExportOptions = PdfExportOptions(),
    spaceBeforePt: Float = 0f,
    spaceAfterPt: Float = options.paragraphSpacingAfterPt,
    footnoteIdsToAttach: List<Int> = emptyList(),
  ) {
    val isRtl = OoxmlCommon.isStrongRtlParagraph(text, direction)
    val jcVal = when (alignment) {
      PdfTextAlignmentHint.CENTER -> "center"
      PdfTextAlignmentHint.START -> if (isRtl) "right" else "left"
      PdfTextAlignmentHint.END -> if (isRtl) "left" else "right"
    }
    val line240 = (options.lineSpacingMultiplier.coerceIn(1.0f, 2.2f) * 240f).toInt()
    val beforeTwips = (spaceBeforePt.coerceAtLeast(0f) * 20f).toInt()
    val afterTwips = (spaceAfterPt.coerceAtLeast(0f) * 20f).toInt()
    val halfPt = (fontSizePt.coerceIn(8f, 48f) * 2f).toInt()

    val (asciiFont, csFont) = when (fontStyle) {
      PdfFontStyleHint.MONOSPACE -> "JetBrains Mono" to "JetBrains Mono"
      PdfFontStyleHint.LATIN_SANS -> "Plus Jakarta Sans" to "Vazirmatn"
      PdfFontStyleHint.PERSIAN_SANS -> "Plus Jakarta Sans" to "Vazirmatn"
    }

    writer.write("<w:p><w:pPr>")
    if (!styleId.isNullOrBlank()) {
      writer.write("""<w:pStyle w:val="$styleId"/>""")
    }
    if (numId != null) {
      val ilvl = indentLevel.coerceIn(0, 2)
      writer.write("""<w:numPr><w:ilvl w:val="$ilvl"/><w:numId w:val="$numId"/></w:numPr>""")
    } else if (indentLevel > 0) {
      val indentTwips = indentLevel.coerceIn(1, 4) * 420
      writer.write("""<w:ind w:start="$indentTwips"/>""")
    }
    if (isRtl) {
      writer.write("<w:bidi/>")
    }
    writer.write("""<w:spacing w:before="$beforeTwips" w:after="$afterTwips" w:line="$line240" w:lineRule="auto"/>""")
    writer.write("""<w:jc w:val="$jcVal"/>""")
    writer.write("</w:pPr>")

    val runs = OoxmlCommon.splitBiDiRuns(text, isRtl)
    runs.forEach { run ->
      writer.write("<w:r><w:rPr>")
      writer.write("""<w:rFonts w:ascii="$asciiFont" w:hAnsi="$asciiFont" w:cs="$csFont"/>""")
      if (bold) writer.write("<w:b/><w:bCs/>")
      if (italic) writer.write("<w:i/><w:iCs/>")
      if (underline) writer.write("""<w:u w:val="single"/>""")
      if (strikethrough) writer.write("<w:strike/>")
      writer.write("""<w:color w:val="$colorHex"/>""")
      writer.write("""<w:sz w:val="$halfPt"/><w:szCs w:val="$halfPt"/>""")
      if (run.isRtl) {
        writer.write("<w:rtl/>")
        writer.write("""<w:lang w:val="en-US" w:bidi="fa-IR"/>""")
      } else {
        writer.write("""<w:lang w:val="en-US"/>""")
      }
      writer.write("</w:rPr>")
      writer.write("""<w:t xml:space="preserve">${OoxmlCommon.escapeXml(run.text)}</w:t></w:r>""")
    }

    footnoteIdsToAttach.forEach { fnId ->
      writer.write("""<w:r><w:rPr><w:rStyle w:val="FootnoteReference"/></w:rPr><w:footnoteReference w:id="$fnId"/></w:r>""")
    }

    writer.write("</w:p>")
  }

  private fun writeFormulaParagraph(writer: OutputStreamWriter, expression: String) {
    writer.write(
      """<w:p><w:pPr><w:spacing w:before="80" w:after="100"/><w:jc w:val="center"/>""" +
        """<w:shd w:val="clear" w:color="auto" w:fill="F1F5F9"/></w:pPr>""" +
        """<m:oMathPara><m:oMath><m:r>""" +
        """<w:rPr><w:rFonts w:ascii="Cambria Math" w:hAnsi="Cambria Math" w:cs="Vazirmatn"/><w:sz w:val="24"/><w:szCs w:val="24"/><w:color w:val="1E293B"/></w:rPr>""" +
        """<m:t xml:space="preserve">${OoxmlCommon.escapeXml(expression)}</m:t>""" +
        """</m:r></m:oMath></m:oMathPara></w:p>""",
    )
  }

  private fun writeCalloutBox(
    writer: OutputStreamWriter,
    kind: String,
    text: String,
    options: PdfExportOptions,
    defaultRtl: Boolean,
  ) {
    val isRtl = OoxmlCommon.isStrongRtlParagraph(kind + text, PdfTextDirectionHint.AUTO) || defaultRtl
    val borderHex = when {
      kind.contains("هشدار") || kind.contains("Warning", ignoreCase = true) -> "D97706"
      kind.contains("تعریف") || kind.contains("Definition", ignoreCase = true) -> "059669"
      else -> "4F46E5"
    }
    val fillHex = when {
      kind.contains("هشدار") || kind.contains("Warning", ignoreCase = true) -> "FEF3C7"
      kind.contains("تعریف") || kind.contains("Definition", ignoreCase = true) -> "D1FAE5"
      else -> "EEF2FF"
    }
    val activeSideTag = if (isRtl) "w:right" else "w:left"
    writer.write("<w:tbl><w:tblPr><w:tblW w:w=\"5000\" w:type=\"pct\"/>")
    if (isRtl) writer.write("<w:bidiVisual/>")
    writer.write(
      """<w:tblCellMar><w:top w:w="100" w:type="dxa"/><w:bottom w:w="100" w:type="dxa"/><w:left w:w="160" w:type="dxa"/><w:right w:w="160" w:type="dxa"/></w:tblCellMar>""",
    )
    writer.write("</w:tblPr><w:tblGrid><w:gridCol w:w=\"9000\"/></w:tblGrid><w:tr><w:tc><w:tcPr>")
    writer.write("""<w:shd w:val="clear" w:color="auto" w:fill="$fillHex"/>""")
    writer.write("""<w:tcBorders><$activeSideTag w:val="single" w:sz="24" w:space="0" w:color="$borderHex"/></w:tcBorders>""")
    writer.write("</w:tcPr>")
    if (kind.isNotBlank()) {
      writeStyledParagraph(
        writer = writer,
        text = kind,
        fontSizePt = 11.5f,
        bold = true,
        colorHex = borderHex,
        options = options,
        spaceAfterPt = 3f,
      )
    }
    writeStyledParagraph(
      writer = writer,
      text = text,
      fontSizePt = options.baseFontSizePt,
      colorHex = "1E293B",
      options = options,
      spaceAfterPt = 2f,
    )
    writer.write("</w:tc></w:tr></w:tbl><w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"60\"/></w:pPr></w:p>")
  }

  private fun writeTable(
    writer: OutputStreamWriter,
    rows: List<List<String>>,
    options: PdfExportOptions,
    defaultRtl: Boolean,
  ) {
    val cleanRows = rows.filter { row -> row.any { it.isNotBlank() } }
    if (cleanRows.isEmpty()) return
    val colCount = cleanRows.maxOf { it.size }.coerceAtLeast(1)
    val tableRtl = defaultRtl || cleanRows.flatten().any { OoxmlCommon.containsRtlScript(it) }
    val colPct = (5000 / colCount).coerceAtLeast(400)

    writer.write("<w:tbl><w:tblPr>")
    writer.write("""<w:tblStyle w:val="TableGrid"/><w:tblW w:w="5000" w:type="pct"/>""")
    if (tableRtl) writer.write("<w:bidiVisual/>")
    writer.write(
      """<w:tblBorders>""" +
        """<w:top w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>""" +
        """<w:left w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>""" +
        """<w:bottom w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>""" +
        """<w:right w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>""" +
        """<w:insideH w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>""" +
        """<w:insideV w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>""" +
        """</w:tblBorders>""",
    )
    writer.write(
      """<w:tblCellMar><w:top w:w="70" w:type="dxa"/><w:bottom w:w="70" w:type="dxa"/><w:left w:w="110" w:type="dxa"/><w:right w:w="110" w:type="dxa"/></w:tblCellMar>""",
    )
    writer.write("</w:tblPr><w:tblGrid>")
    val gridColTwips = (9000 / colCount).coerceAtLeast(900)
    repeat(colCount) { writer.write("""<w:gridCol w:w="$gridColTwips"/>""") }
    writer.write("</w:tblGrid>")

    cleanRows.forEachIndexed { rIdx, row ->
      val isHeader = rIdx == 0
      writer.write("<w:tr>")
      if (isHeader) {
        writer.write("<w:trPr><w:cantSplit/><w:tblHeader/></w:trPr>")
      } else {
        writer.write("<w:trPr><w:cantSplit/></w:trPr>")
      }
      for (cIdx in 0 until colCount) {
        val cellText = row.getOrElse(cIdx) { "" }
        writer.write("<w:tc><w:tcPr><w:tcW w:w=\"$colPct\" w:type=\"pct\"/>")
        if (isHeader) {
          writer.write("""<w:shd w:val="clear" w:color="auto" w:fill="EEF2FF"/>""")
        } else if (rIdx % 2 == 1) {
          writer.write("""<w:shd w:val="clear" w:color="auto" w:fill="F8FAFC"/>""")
        }
        writer.write("</w:tcPr>")
        writeStyledParagraph(
          writer = writer,
          text = cellText,
          fontSizePt = if (isHeader) 11f else 10.5f,
          bold = isHeader,
          colorHex = if (isHeader) "1E1B4B" else "1E293B",
          options = options,
          spaceAfterPt = 2f,
        )
        writer.write("</w:tc>")
      }
      writer.write("</w:tr>")
    }
    writer.write("</w:tbl><w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"60\"/></w:pPr></w:p>")
  }

  private fun writeImageParagraph(
    writer: OutputStreamWriter,
    rel: ImageRel,
    shapeId: Int,
    maxContentWidthEmu: Long,
    caption: String,
    options: PdfExportOptions,
  ) {
    val pxW = rel.media.widthPx.coerceAtLeast(1)
    val pxH = rel.media.heightPx.coerceAtLeast(1)
    val maxImgWidthEmu = (maxContentWidthEmu * 0.88).toLong().coerceAtLeast(914_400L)
    val maxImgHeightEmu = 4_000_000L // ~11cm
    val rawEmuW = pxW.toLong() * 9525L
    val rawEmuH = pxH.toLong() * 9525L
    val scale = minOf(
      maxImgWidthEmu.toDouble() / rawEmuW.toDouble(),
      maxImgHeightEmu.toDouble() / rawEmuH.toDouble(),
      1.0,
    )
    val cx = (rawEmuW * scale).toLong().coerceAtLeast(457_200L)
    val cy = (rawEmuH * scale).toLong().coerceAtLeast(457_200L)

    writer.write(
      """<w:p><w:pPr><w:jc w:val="center"/><w:spacing w:before="80" w:after="60"/></w:pPr><w:r><w:drawing>""" +
        """<wp:inline distT="0" distB="0" distL="0" distR="0">""" +
        """<wp:extent cx="$cx" cy="$cy"/><wp:docPr id="$shapeId" name="Picture $shapeId"/>""" +
        """<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">""" +
        """<pic:pic>""" +
        """<pic:nvPicPr><pic:cNvPr id="$shapeId" name="${OoxmlCommon.escapeXml(rel.media.zipFileName)}"/><pic:cNvPicPr/></pic:nvPicPr>""" +
        """<pic:blipFill><a:blip r:embed="${rel.rId}"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>""" +
        """<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr>""" +
        """</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>""",
    )
    if (caption.isNotBlank()) {
      writeStyledParagraph(
        writer = writer,
        text = caption,
        fontSizePt = 9.5f,
        italic = true,
        colorHex = "475569",
        alignment = PdfTextAlignmentHint.CENTER,
        options = options,
        spaceAfterPt = 8f,
      )
    }
  }

  private fun detectDocumentRtl(request: ExportRequest): Boolean {
    val sample = buildString {
      append(request.title)
      append(request.plainTextContent.orEmpty().take(200))
      request.notebookDocument?.pages?.take(2)?.forEach { p ->
        append(p.title)
        p.blocks.take(4).forEach { b ->
          if (b is NotebookExportBlock.Paragraph) append(b.text.take(80))
          if (b is NotebookExportBlock.Heading) append(b.text.take(80))
        }
      }
      request.academicDocument?.let {
        append(it.title)
        append(it.abstractText.take(120))
      }
    }
    return OoxmlCommon.containsRtlScript(sample)
  }

  private fun buildContentTypesXml(mediaList: List<OoxmlCommon.PreparedMediaImage>, hasFootnotes: Boolean): String {
    val imgDefaults = buildString {
      val exts = mediaList.map { it.extension }.toSet()
      if ("png" in exts) append("""<Default Extension="png" ContentType="image/png"/>""")
      if ("jpg" in exts) append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
    }
    val fnOverride = if (hasFootnotes) {
      """<Override PartName="/word/footnotes.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml"/>"""
    } else ""
    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
      """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
      """<Default Extension="xml" ContentType="application/xml"/>""" +
      imgDefaults +
      """<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""" +
      """<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""" +
      """<Override PartName="/word/numbering.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/>""" +
      """<Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>""" +
      """<Override PartName="/word/header1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/>""" +
      """<Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/>""" +
      fnOverride +
      """<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>""" +
      """<Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>""" +
      """</Types>"""
  }

  private fun buildRootRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
      """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>""" +
      """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>""" +
      """<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>""" +
      """</Relationships>"""

  private fun buildDocumentRelsXml(imageRels: List<ImageRel>, hasFootnotes: Boolean): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
    append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
    append("""<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering" Target="numbering.xml"/>""")
    append("""<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>""")
    append("""<Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/>""")
    append("""<Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>""")
    if (hasFootnotes) {
      append("""<Relationship Id="rId6" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footnotes" Target="footnotes.xml"/>""")
    }
    imageRels.forEach { rel ->
      append("""<Relationship Id="${rel.rId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/${rel.media.zipFileName}"/>""")
    }
    append("</Relationships>")
  }

  private fun buildCorePropsXml(title: String, author: String, isoDate: String): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" """ +
      """xmlns:dc="http://purl.org/dc/elements/1.1/" """ +
      """xmlns:dcterms="http://purl.org/dc/terms/" """ +
      """xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">""" +
      """<dc:title>${OoxmlCommon.escapeXml(title.ifBlank { "Student Suite Document" })}</dc:title>""" +
      """<dc:creator>${OoxmlCommon.escapeXml(author.ifBlank { "Student Suite" })}</dc:creator>""" +
      """<cp:lastModifiedBy>Student Suite</cp:lastModifiedBy>""" +
      """<dcterms:created xsi:type="dcterms:W3CDTF">$isoDate</dcterms:created>""" +
      """<dcterms:modified xsi:type="dcterms:W3CDTF">$isoDate</dcterms:modified>""" +
      """</cp:coreProperties>"""

  private fun buildAppPropsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties">""" +
      """<Application>Student Suite Android</Application>""" +
      """</Properties>"""

  private fun buildStylesXml(options: PdfExportOptions, isDocRtl: Boolean): String {
    val halfPt = (options.baseFontSizePt.coerceIn(9f, 20f) * 2f).toInt()
    val bidiTag = if (isDocRtl) "<w:bidi/>" else ""
    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
      """<w:docDefaults><w:rPrDefault><w:rPr>""" +
      """<w:rFonts w:ascii="Plus Jakarta Sans" w:hAnsi="Plus Jakarta Sans" w:cs="Vazirmatn"/>""" +
      """<w:sz w:val="$halfPt"/><w:szCs w:val="$halfPt"/>""" +
      """<w:lang w:val="en-US" w:bidi="fa-IR"/>""" +
      """</w:rPr></w:rPrDefault><w:pPrDefault><w:pPr>$bidiTag</w:pPr></w:pPrDefault></w:docDefaults>""" +
      """<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>""" +
      """<w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/><w:basedOn w:val="Normal"/><w:qFormat/>""" +
      """<w:rPr><w:b/><w:bCs/><w:sz w:val="40"/><w:szCs w:val="40"/><w:color w:val="1E1B4B"/></w:rPr></w:style>""" +
      """<w:style w:type="paragraph" w:styleId="Subtitle"><w:name w:val="Subtitle"/><w:basedOn w:val="Normal"/><w:qFormat/>""" +
      """<w:rPr><w:sz w:val="26"/><w:szCs w:val="26"/><w:color w:val="475569"/></w:rPr></w:style>""" +
      """<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:qFormat/>""" +
      """<w:pPr><w:keepNext/><w:outlineLvl w:val="0"/></w:pPr>""" +
      """<w:rPr><w:b/><w:bCs/><w:sz w:val="32"/><w:szCs w:val="32"/><w:color w:val="312E81"/></w:rPr></w:style>""" +
      """<w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:basedOn w:val="Normal"/><w:qFormat/>""" +
      """<w:pPr><w:keepNext/><w:outlineLvl w:val="1"/></w:pPr>""" +
      """<w:rPr><w:b/><w:bCs/><w:sz w:val="28"/><w:szCs w:val="28"/><w:color w:val="3730A3"/></w:rPr></w:style>""" +
      """<w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:basedOn w:val="Normal"/><w:qFormat/>""" +
      """<w:pPr><w:keepNext/><w:outlineLvl w:val="2"/></w:pPr>""" +
      """<w:rPr><w:b/><w:bCs/><w:sz w:val="24"/><w:szCs w:val="24"/><w:color w:val="4338CA"/></w:rPr></w:style>""" +
      """<w:style w:type="paragraph" w:styleId="ListParagraph"><w:name w:val="List Paragraph"/><w:basedOn w:val="Normal"/></w:style>""" +
      """<w:style w:type="paragraph" w:styleId="TOCHeading"><w:name w:val="TOC Heading"/><w:basedOn w:val="Heading1"/></w:style>""" +
      """<w:style w:type="character" w:styleId="FootnoteReference"><w:name w:val="footnote reference"/><w:rPr><w:vertAlign w:val="superscript"/></w:rPr></w:style>""" +
      """<w:style w:type="paragraph" w:styleId="FootnoteText"><w:name w:val="footnote text"/><w:basedOn w:val="Normal"/><w:rPr><w:sz w:val="20"/><w:szCs w:val="20"/></w:rPr></w:style>""" +
      """<w:style w:type="table" w:styleId="TableGrid"><w:name w:val="Table Grid"/></w:style>""" +
      """</w:styles>"""
  }

  private fun buildNumberingXml(isDocRtl: Boolean): String {
    val bidiTag = if (isDocRtl) "<w:bidi/>" else ""
    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
      """<w:abstractNum w:abstractNumId="1">""" +
      """<w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="bullet"/><w:lvlText w:val="•"/><w:lvlJc w:val="left"/>""" +
      """<w:pPr>$bidiTag<w:ind w:left="540" w:hanging="260"/></w:pPr></w:lvl>""" +
      """<w:lvl w:ilvl="1"><w:start w:val="1"/><w:numFmt w:val="bullet"/><w:lvlText w:val="◦"/><w:lvlJc w:val="left"/>""" +
      """<w:pPr>$bidiTag<w:ind w:left="900" w:hanging="260"/></w:pPr></w:lvl>""" +
      """</w:abstractNum>""" +
      """<w:abstractNum w:abstractNumId="2">""" +
      """<w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="decimal"/><w:lvlText w:val="%1."/><w:lvlJc w:val="left"/>""" +
      """<w:pPr>$bidiTag<w:ind w:left="540" w:hanging="280"/></w:pPr></w:lvl>""" +
      """<w:lvl w:ilvl="1"><w:start w:val="1"/><w:numFmt w:val="decimal"/><w:lvlText w:val="%1.%2."/><w:lvlJc w:val="left"/>""" +
      """<w:pPr>$bidiTag<w:ind w:left="900" w:hanging="340"/></w:pPr></w:lvl>""" +
      """</w:abstractNum>""" +
      """<w:num w:numId="1"><w:abstractNumId w:val="1"/></w:num>""" +
      """<w:num w:numId="2"><w:abstractNumId w:val="2"/></w:num>""" +
      """</w:numbering>"""
  }

  private fun buildSettingsXml(hasToc: Boolean): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<w:settings xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
      (if (hasToc) """<w:updateFields w:val="true"/>""" else "") +
      """<w:characterSpacingControl w:val="doNotCompress"/>""" +
      """<w:compat><w:compatSetting w:name="compatibilityMode" w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat>""" +
      """</w:settings>"""

  private fun buildHeaderXml(
    request: ExportRequest,
    options: PdfExportOptions,
    generatedDate: String,
    isDocRtl: Boolean,
  ): String {
    if (!options.showHeader) {
      return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:p/></w:hdr>"""
    }
    val headerLabel = options.customHeaderText.ifBlank { request.title.ifBlank { "Student Suite" } }
    val dateSuffix = if (options.showGeneratedDate) "  •  $generatedDate" else ""
    val text = headerLabel + dateSuffix
    val bidiTag = if (isDocRtl) "<w:bidi/>" else ""
    val rtlRun = if (OoxmlCommon.containsRtlScript(text)) "<w:rtl/>" else ""
    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
      """<w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
      """<w:p><w:pPr>$bidiTag<w:jc w:val="center"/></w:pPr><w:r><w:rPr>""" +
      """<w:rFonts w:ascii="Plus Jakarta Sans" w:hAnsi="Plus Jakarta Sans" w:cs="Vazirmatn"/>""" +
      """<w:sz w:val="18"/><w:szCs w:val="18"/><w:color w:val="64748B"/>$rtlRun</w:rPr>""" +
      """<w:t xml:space="preserve">${OoxmlCommon.escapeXml(text)}</w:t></w:r></w:p></w:hdr>"""
  }

  private fun buildFooterXml(options: PdfExportOptions, isDocRtl: Boolean): String {
    if (!options.showFooter && !options.showPageNumbers) {
      return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:p/></w:ftr>"""
    }
    val bidiTag = if (isDocRtl) "<w:bidi/>" else ""
    return buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
      append("""<w:p><w:pPr>$bidiTag<w:jc w:val="center"/></w:pPr>""")
      if (options.showPageNumbers) {
        val label = if (isDocRtl) "صفحه " else "Page "
        val ofLabel = if (isDocRtl) " از " else " of "
        append("""<w:r><w:rPr><w:sz w:val="18"/><w:szCs w:val="18"/><w:color w:val="64748B"/>${if (isDocRtl) "<w:rtl/>" else ""}</w:rPr><w:t xml:space="preserve">${OoxmlCommon.escapeXml(label)}</w:t></w:r>""")
        append("""<w:r><w:fldChar w:fldCharType="begin"/></w:r><w:r><w:instrText xml:space="preserve"> PAGE </w:instrText></w:r><w:r><w:fldChar w:fldCharType="separate"/></w:r><w:r><w:t>1</w:t></w:r><w:r><w:fldChar w:fldCharType="end"/></w:r>""")
        append("""<w:r><w:rPr><w:sz w:val="18"/><w:szCs w:val="18"/><w:color w:val="64748B"/>${if (isDocRtl) "<w:rtl/>" else ""}</w:rPr><w:t xml:space="preserve">${OoxmlCommon.escapeXml(ofLabel)}</w:t></w:r>""")
        append("""<w:r><w:fldChar w:fldCharType="begin"/></w:r><w:r><w:instrText xml:space="preserve"> NUMPAGES </w:instrText></w:r><w:r><w:fldChar w:fldCharType="separate"/></w:r><w:r><w:t>1</w:t></w:r><w:r><w:fldChar w:fldCharType="end"/></w:r>""")
      } else if (options.showFooter) {
        append("""<w:r><w:rPr><w:sz w:val="18"/><w:szCs w:val="18"/><w:color w:val="64748B"/></w:rPr><w:t>Student Suite</w:t></w:r>""")
      }
      append("</w:p></w:ftr>")
    }
  }

  private fun buildFootnotesXml(footnotes: List<String>, isDocRtl: Boolean): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<w:footnotes xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
    append("""<w:footnote w:type="separator" w:id="-1"><w:p><w:r><w:separator/></w:r></w:p></w:footnote>""")
    append("""<w:footnote w:type="continuationSeparator" w:id="0"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>""")
    footnotes.forEachIndexed { idx, noteText ->
      val fnId = idx + 1
      val rtl = OoxmlCommon.containsRtlScript(noteText) || isDocRtl
      append("""<w:footnote w:id="$fnId"><w:p><w:pPr><w:pStyle w:val="FootnoteText"/>${if (rtl) "<w:bidi/>" else ""}</w:pPr>""")
      append("""<w:r><w:rPr><w:rStyle w:val="FootnoteReference"/></w:rPr><w:footnoteRef/></w:r>""")
      append("""<w:r><w:rPr><w:rFonts w:ascii="Plus Jakarta Sans" w:hAnsi="Plus Jakarta Sans" w:cs="Vazirmatn"/>${if (rtl) "<w:rtl/>" else ""}</w:rPr>""")
      append("""<w:t xml:space="preserve"> ${OoxmlCommon.escapeXml(noteText)}</w:t></w:r></w:p></w:footnote>""")
    }
    append("</w:footnotes>")
  }
}

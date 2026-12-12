package red.line.studentsuite.core.export.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristic
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import red.line.studentsuite.core.export.domain.AcademicResearchDocument
import red.line.studentsuite.core.export.domain.ExportRequest
import red.line.studentsuite.core.export.domain.NotebookExportBlock
import red.line.studentsuite.core.export.domain.NotebookExportDocument
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.export.domain.PdfFontStyleHint
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.PdfTextDirectionHint

data class PdfRenderSummary(
  val pageCount: Int,
  val renderedBlocks: Int,
  val chapterStartPages: Map<String, Int>,
)

internal sealed interface PdfLayoutElement {
  data class PageBreak(val onlyIfNotAtTop: Boolean = true) : PdfLayoutElement
  data class TitleBanner(
    val title: String,
    val subtitle: String = "",
    val metaLines: List<String> = emptyList(),
  ) : PdfLayoutElement

  data class AcademicCover(
    val doc: AcademicResearchDocument,
    val generatedDate: String,
  ) : PdfLayoutElement

  data class TocSection(
    val isRtl: Boolean,
    val entries: List<Pair<String, Int>>,
  ) : PdfLayoutElement

  data class SectionDivider(val label: String) : PdfLayoutElement

  data class TextElement(
    val text: String,
    val fontSizePt: Float,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val colorInt: Int = Color.rgb(24, 24, 34),
    val direction: PdfTextDirectionHint = PdfTextDirectionHint.AUTO,
    val alignment: PdfTextAlignmentHint = PdfTextAlignmentHint.START,
    val fontStyle: PdfFontStyleHint = PdfFontStyleHint.PERSIAN_SANS,
    val indentPt: Float = 0f,
    val spaceBeforePt: Float = 4f,
    val spaceAfterPt: Float = 6f,
    val drawUnderlineRule: Boolean = false,
  ) : PdfLayoutElement

  data class TableElement(
    val rows: List<List<String>>,
  ) : PdfLayoutElement

  data class FormulaElement(
    val expression: String,
  ) : PdfLayoutElement

  data class CalloutElement(
    val kindLabel: String,
    val text: String,
  ) : PdfLayoutElement

  data class ImageElement(
    val localPath: String,
    val caption: String,
  ) : PdfLayoutElement

  data class StampElement(
    val label: String,
  ) : PdfLayoutElement
}

internal interface PdfPageSink {
  fun startNewPage(pageWidthPt: Int, pageHeightPt: Int, pageNumberOneBased: Int): Canvas
  fun finishCurrentPage()
  fun writeAndClose(outputFile: File)
  fun closeQuietly()
}

private class NativeAndroidPdfPageSink : PdfPageSink {
  private val document = PdfDocument()
  private var currentPage: PdfDocument.Page? = null

  override fun startNewPage(pageWidthPt: Int, pageHeightPt: Int, pageNumberOneBased: Int): Canvas {
    val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageNumberOneBased).create()
    val page = document.startPage(pageInfo)
    currentPage = page
    return page.canvas
  }

  override fun finishCurrentPage() {
    currentPage?.let { document.finishPage(it) }
    currentPage = null
  }

  override fun writeAndClose(outputFile: File) {
    finishCurrentPage()
    outputFile.parentFile?.mkdirs()
    FileOutputStream(outputFile).use { fos ->
      document.writeTo(fos)
      fos.flush()
    }
    document.close()
  }

  override fun closeQuietly() {
    runCatching { finishCurrentPage() }
    runCatching { document.close() }
  }
}

private class RobolectricBitmapPdfPageSink(
  private val scaleFactor: Float = 1.5f,
) : PdfPageSink {
  private data class RecordedPage(
    val widthPt: Int,
    val heightPt: Int,
    val bitmap: Bitmap,
  )

  private val pages = mutableListOf<RecordedPage>()
  private var currentBitmap: Bitmap? = null
  private var currentW: Int = 595
  private var currentH: Int = 842

  override fun startNewPage(pageWidthPt: Int, pageHeightPt: Int, pageNumberOneBased: Int): Canvas {
    currentW = pageWidthPt
    currentH = pageHeightPt
    val bmpW = (pageWidthPt * scaleFactor).toInt().coerceAtLeast(100)
    val bmpH = (pageHeightPt * scaleFactor).toInt().coerceAtLeast(100)
    val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(Color.WHITE)
    currentBitmap = bmp
    val canvas = Canvas(bmp)
    canvas.scale(scaleFactor, scaleFactor)
    return canvas
  }

  override fun finishCurrentPage() {
    currentBitmap?.let { bmp ->
      pages.add(RecordedPage(currentW, currentH, bmp))
    }
    currentBitmap = null
  }

  override fun writeAndClose(outputFile: File) {
    finishCurrentPage()
    if (pages.isEmpty()) return
    val first = pages.first()
    PdfBinaryCodec.writeBitmapPagesToPdf(
      pageWidthPt = first.widthPt.toFloat(),
      pageHeightPt = first.heightPt.toFloat(),
      pageCount = pages.size,
      renderPage = { idx -> pages[idx].bitmap },
      outputFile = outputFile,
      jpegQuality = 88,
    )
    pages.clear()
  }

  override fun closeQuietly() {
    currentBitmap?.recycle()
    currentBitmap = null
    pages.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
    pages.clear()
  }
}

class PdfLayoutRenderer(
  private val context: Context,
  private val fontProvider: PdfFontProvider = DefaultSystemPdfFontProvider(),
) {

  fun renderToFile(
    request: ExportRequest,
    outputFile: File,
  ): PdfRenderSummary {
    val typefaces = fontProvider.loadTypefaces(context)
    val options = request.pdfOptions
    val generatedDate = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    val elements = when {
      request.academicDocument != null -> buildAcademicElements(request.academicDocument, generatedDate, options)
      request.notebookDocument != null -> buildNotebookElements(request.notebookDocument)
      else -> buildPlainTextElements(request.title, request.plainTextContent.orEmpty())
    }

    val isDocRtl = detectDocumentRtl(request)
    val headerTitle = options.customHeaderText.ifBlank { request.title }

    // Pass 1 (Measure only): computes exact total page count and chapter start pages for TOC!
    val measureResult = executePass(
      elements = elements,
      options = options,
      typefaces = typefaces,
      headerTitle = headerTitle,
      generatedDate = generatedDate,
      isDocRtl = isDocRtl,
      totalPagesKnown = 1,
      sink = null,
    )

    // Rebuild academic TOC with measured real page numbers if needed
    val finalElements = if (request.academicDocument != null && request.academicDocument.includeTableOfContents && request.academicDocument.chapters.isNotEmpty()) {
      buildAcademicElements(
        doc = request.academicDocument,
        generatedDate = generatedDate,
        options = options,
        chapterPages = measureResult.chapterStartPages,
      )
    } else {
      elements
    }

    // Re-measure if TOC could shift page count
    val finalPageCount = if (finalElements !== elements) {
      executePass(
        elements = finalElements,
        options = options,
        typefaces = typefaces,
        headerTitle = headerTitle,
        generatedDate = generatedDate,
        isDocRtl = isDocRtl,
        totalPagesKnown = measureResult.pageCount,
        sink = null,
      ).pageCount
    } else {
      measureResult.pageCount
    }

    val sink = createSink()
    return try {
      val rendered = executePass(
        elements = finalElements,
        options = options,
        typefaces = typefaces,
        headerTitle = headerTitle,
        generatedDate = generatedDate,
        isDocRtl = isDocRtl,
        totalPagesKnown = finalPageCount.coerceAtLeast(1),
        sink = sink,
      )
      sink.writeAndClose(outputFile)
      rendered
    } catch (t: Throwable) {
      sink.closeQuietly()
      throw t
    }
  }

  private fun createSink(): PdfPageSink =
    if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
      RobolectricBitmapPdfPageSink()
    } else {
      NativeAndroidPdfPageSink()
    }

  private fun executePass(
    elements: List<PdfLayoutElement>,
    options: PdfExportOptions,
    typefaces: PdfTypefaces,
    headerTitle: String,
    generatedDate: String,
    isDocRtl: Boolean,
    totalPagesKnown: Int,
    sink: PdfPageSink?,
  ): PdfRenderSummary {
    val pageW = options.effectivePageWidthPt()
    val pageH = options.effectivePageHeightPt()
    val margin = options.marginPt.coerceIn(24, 96).toFloat()
    val headerSpace = if (options.showHeader) 30f else 0f
    val footerSpace = if (options.showFooter || options.showPageNumbers) 30f else 0f
    val contentTop = margin + headerSpace
    val contentBottom = pageH - margin - footerSpace
    val contentW = (pageW - 2f * margin).coerceAtLeast(120f)
    val contentH = (contentBottom - contentTop).coerceAtLeast(120f)

    var pageCount = 0
    var currentCanvas: Canvas? = null
    var currentY = contentTop
    var hasDrawnOnCurrentPage = false
    var currentPageSuppressChrome = false
    var renderedCount = 0
    val chapterStartPages = LinkedHashMap<String, Int>()

    fun closeCurrentPageIfOpen() {
      if (currentPageOpenFlag(pageCount, currentCanvas, sink)) {
        if (!currentPageSuppressChrome && sink != null && currentCanvas != null) {
          drawHeaderFooter(
            canvas = currentCanvas!!,
            pageNumber = pageCount,
            totalPages = totalPagesKnown,
            pageW = pageW.toFloat(),
            pageH = pageH.toFloat(),
            margin = margin,
            options = options,
            typefaces = typefaces,
            headerTitle = headerTitle,
            generatedDate = generatedDate,
            isDocRtl = isDocRtl,
          )
        }
        sink?.finishCurrentPage()
        currentCanvas = null
      }
    }

    fun startPage(suppressChrome: Boolean = false) {
      if (pageCount > 0) {
        closeCurrentPageIfOpen()
      }
      pageCount++
      currentPageSuppressChrome = suppressChrome
      currentY = if (suppressChrome) margin else contentTop
      hasDrawnOnCurrentPage = false
      if (sink != null) {
        currentCanvas = sink.startNewPage(pageW, pageH, pageCount)
        currentCanvas?.drawColor(Color.WHITE)
      }
    }

    fun ensurePageOpen(suppressChrome: Boolean = false) {
      if (pageCount == 0) startPage(suppressChrome)
    }

    startPage(suppressChrome = elements.firstOrNull() is PdfLayoutElement.AcademicCover)

    for (element in elements) {
      when (element) {
        is PdfLayoutElement.PageBreak -> {
          if (!element.onlyIfNotAtTop || hasDrawnOnCurrentPage) {
            startPage(suppressChrome = false)
          }
        }

        is PdfLayoutElement.AcademicCover -> {
          if (hasDrawnOnCurrentPage) startPage(suppressChrome = true)
          currentPageSuppressChrome = true
          drawAcademicCover(
            canvas = currentCanvas,
            doc = element.doc,
            generatedDate = element.generatedDate,
            pageW = pageW.toFloat(),
            pageH = pageH.toFloat(),
            margin = margin,
            typefaces = typefaces,
          )
          hasDrawnOnCurrentPage = true
          renderedCount++
        }

        is PdfLayoutElement.TitleBanner -> {
          ensurePageOpen()
          val paintTitle = buildTextPaint(typefaces, 18f, bold = true, color = Color.rgb(30, 27, 75))
          val titleLayout = buildStaticLayout(element.title, paintTitle, (contentW - 24f).toInt(), PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.START)
          val subPaint = buildTextPaint(typefaces, 11f, color = Color.rgb(71, 85, 105))
          val metaText = (listOfNotNull(element.subtitle.takeIf { it.isNotBlank() }) + element.metaLines).joinToString(" • ")
          val metaLayout = if (metaText.isNotBlank()) buildStaticLayout(metaText, subPaint, (contentW - 24f).toInt(), PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.START) else null
          val boxH = titleLayout.height + (metaLayout?.height?.plus(6f) ?: 0f) + 22f
          if (hasDrawnOnCurrentPage && currentY + boxH > contentBottom) {
            startPage(suppressChrome = false)
          }
          currentCanvas?.let { c ->
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(238, 242, 255) }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(67, 56, 202) }
            val rect = RectF(margin, currentY, margin + contentW, currentY + boxH)
            c.drawRoundRect(rect, 8f, 8f, bgPaint)
            val barLeft = if (isDocRtl) margin + contentW - 4f else margin
            c.drawRect(barLeft, currentY + 4f, barLeft + 4f, currentY + boxH - 4f, accentPaint)
            drawStaticLayoutAt(c, titleLayout, margin + 12f, currentY + 10f)
            if (metaLayout != null) {
              drawStaticLayoutAt(c, metaLayout, margin + 12f, currentY + 14f + titleLayout.height)
            }
          }
          currentY += boxH + 10f
          hasDrawnOnCurrentPage = true
          renderedCount++
        }

        is PdfLayoutElement.SectionDivider -> {
          if (element.label.startsWith("__CHAPTER__:")) {
            val chapterTitle = element.label.removePrefix("__CHAPTER__:")
            ensurePageOpen()
            if (hasDrawnOnCurrentPage && currentY + 44f > contentBottom) {
              startPage(suppressChrome = false)
            }
            chapterStartPages[chapterTitle] = pageCount
            currentCanvas?.let { c ->
              val paint = buildTextPaint(typefaces, 15f, bold = true, color = Color.rgb(49, 46, 129))
              val layout = buildStaticLayout(chapterTitle, paint, contentW.toInt(), PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.START)
              drawStaticLayoutAt(c, layout, margin, currentY + 4f)
              val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(199, 210, 254)
                strokeWidth = 1.2f
              }
              c.drawLine(margin, currentY + layout.height + 8f, margin + contentW, currentY + layout.height + 8f, linePaint)
            }
            val measuredH = buildStaticLayout(
              chapterTitle,
              buildTextPaint(typefaces, 15f, bold = true),
              contentW.toInt(),
              PdfTextDirectionHint.AUTO,
              PdfTextAlignmentHint.START,
            ).height + 16f
            currentY += measuredH
            hasDrawnOnCurrentPage = true
            renderedCount++
          } else {
            ensurePageOpen()
            val paint = buildTextPaint(typefaces, 10.5f, bold = true, color = Color.rgb(79, 70, 229))
            val layout = buildStaticLayout(element.label, paint, contentW.toInt(), PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.START)
            val needed = layout.height + 14f
            if (hasDrawnOnCurrentPage && currentY + needed > contentBottom) {
              startPage(suppressChrome = false)
            }
            currentCanvas?.let { c ->
              drawStaticLayoutAt(c, layout, margin, currentY + 4f)
              val rulePaint = Paint().apply {
                color = Color.rgb(226, 232, 240)
                strokeWidth = 0.8f
              }
              c.drawLine(margin, currentY + layout.height + 7f, margin + contentW, currentY + layout.height + 7f, rulePaint)
            }
            currentY += needed
            hasDrawnOnCurrentPage = true
            renderedCount++
          }
        }

        is PdfLayoutElement.TocSection -> {
          ensurePageOpen()
          val headingText = if (element.isRtl) "فهرست مطالب" else "Table of Contents"
          val hPaint = buildTextPaint(typefaces, 15f, bold = true, color = Color.rgb(30, 27, 75))
          val hLayout = buildStaticLayout(headingText, hPaint, contentW.toInt(), PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.START)
          currentCanvas?.let { drawStaticLayoutAt(it, hLayout, margin, currentY) }
          currentY += hLayout.height + 12f
          hasDrawnOnCurrentPage = true
          val rowPaint = buildTextPaint(typefaces, 11.5f, color = Color.rgb(30, 41, 59))
          element.entries.forEach { (title, pg) ->
            val label = if (element.isRtl) "$title .......... صفحه $pg" else "$title .......... Page $pg"
            val rLayout = buildStaticLayout(label, rowPaint, contentW.toInt(), PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.START)
            if (currentY + rLayout.height + 6f > contentBottom) {
              startPage(suppressChrome = false)
            }
            currentCanvas?.let { drawStaticLayoutAt(it, rLayout, margin, currentY) }
            currentY += rLayout.height + 6f
          }
          currentY += 8f
          renderedCount++
        }

        is PdfLayoutElement.TextElement -> {
          ensurePageOpen()
          val text = element.text
          if (text.isNotEmpty()) {
            val paint = buildTextPaint(
              typefaces = typefaces,
              sizePt = element.fontSizePt,
              bold = element.bold,
              italic = element.italic,
              underline = element.underline,
              strikethrough = element.strikethrough,
              color = element.colorInt,
              fontStyle = element.fontStyle,
            )
            val availW = (contentW - element.indentPt).coerceAtLeast(100f).toInt()
            val xOffset = if (isDocRtl && element.direction != PdfTextDirectionHint.LTR) {
              margin
            } else {
              margin + element.indentPt
            }
            val layout = buildStaticLayout(text, paint, availW, element.direction, element.alignment)
            if (hasDrawnOnCurrentPage && currentY + element.spaceBeforePt + layout.getLineBottom(0) > contentBottom) {
              startPage(suppressChrome = false)
            } else if (hasDrawnOnCurrentPage) {
              currentY += element.spaceBeforePt
            }

            var lineIdx = 0
            while (lineIdx < layout.lineCount) {
              val lineTop = layout.getLineTop(lineIdx)
              val lineBottom = layout.getLineBottom(lineIdx)
              val lineH = (lineBottom - lineTop).toFloat()
              if (hasDrawnOnCurrentPage && currentY + lineH > contentBottom) {
                startPage(suppressChrome = false)
              }
              currentCanvas?.let { c ->
                c.save()
                val clipTop = currentY
                c.clipRect(xOffset - 2f, clipTop, xOffset + availW + 2f, clipTop + lineH + 1f)
                c.translate(xOffset, clipTop - lineTop.toFloat())
                layout.draw(c)
                c.restore()
              }
              currentY += lineH
              hasDrawnOnCurrentPage = true
              lineIdx++
            }
            if (element.drawUnderlineRule && currentY + 4f <= contentBottom) {
              currentCanvas?.let { c ->
                val rulePaint = Paint().apply {
                  color = Color.rgb(203, 213, 225)
                  strokeWidth = 0.8f
                }
                c.drawLine(margin, currentY + 2f, margin + contentW, currentY + 2f, rulePaint)
              }
              currentY += 4f
            }
            currentY += element.spaceAfterPt
            renderedCount++
          }
        }

        is PdfLayoutElement.TableElement -> {
          ensurePageOpen()
          val rows = element.rows.filter { it.isNotEmpty() }
          if (rows.isNotEmpty()) {
            val colCount = rows.maxOf { it.size }.coerceAtLeast(1)
            val colW = contentW / colCount.toFloat()
            val cellPadH = 5f
            val cellPadV = 5f
            val headerPaint = buildTextPaint(typefaces, (options.baseFontSizePt - 0.5f).coerceAtLeast(9.5f), bold = true, color = Color.rgb(30, 27, 75))
            val cellPaint = buildTextPaint(typefaces, (options.baseFontSizePt - 1f).coerceAtLeast(9f), color = Color.rgb(30, 41, 59))
            val borderPaint = Paint().apply {
              color = Color.rgb(148, 163, 184)
              style = Paint.Style.STROKE
              strokeWidth = 0.75f
            }
            val headerFillPaint = Paint().apply {
              color = Color.rgb(238, 242, 255)
              style = Paint.Style.FILL
            }

            fun measureRow(row: List<String>, isHeader: Boolean): Pair<Float, List<StaticLayout>> {
              val p = if (isHeader) headerPaint else cellPaint
              val layouts = (0 until colCount).map { col ->
                val cellText = row.getOrNull(col).orEmpty().ifBlank { " " }
                buildStaticLayout(
                  cellText,
                  p,
                  (colW - 2f * cellPadH).toInt().coerceAtLeast(24),
                  PdfTextDirectionHint.AUTO,
                  PdfTextAlignmentHint.START,
                )
              }
              val maxH = (layouts.maxOfOrNull { it.height.toFloat() } ?: 14f) + 2f * cellPadV
              return maxH to layouts
            }

            fun drawRow(rowLayouts: List<StaticLayout>, rowH: Float, isHeader: Boolean) {
              currentCanvas?.let { c ->
                if (isHeader) {
                  c.drawRect(margin, currentY, margin + contentW, currentY + rowH, headerFillPaint)
                }
                for (col in 0 until colCount) {
                  val cellX = if (isDocRtl) margin + (colCount - 1 - col) * colW else margin + col * colW
                  c.drawRect(cellX, currentY, cellX + colW, currentY + rowH, borderPaint)
                  drawStaticLayoutAt(c, rowLayouts[col], cellX + cellPadH, currentY + cellPadV)
                }
              }
              currentY += rowH
              hasDrawnOnCurrentPage = true
            }

            val headerRow = rows.first()
            val (headerH, headerLayouts) = measureRow(headerRow, isHeader = true)
            if (hasDrawnOnCurrentPage && currentY + headerH > contentBottom) {
              startPage(suppressChrome = false)
            }
            drawRow(headerLayouts, headerH, isHeader = true)

            for (rIdx in 1 until rows.size) {
              val (rowH, rowLayouts) = measureRow(rows[rIdx], isHeader = false)
              // Keep every single row atomic; repeat header if moving to a new page
              if (currentY + rowH > contentBottom && rowH <= contentH) {
                startPage(suppressChrome = false)
                if (currentY + headerH + rowH <= contentBottom) {
                  drawRow(headerLayouts, headerH, isHeader = true)
                }
              }
              drawRow(rowLayouts, rowH, isHeader = false)
            }
            currentY += 8f
            renderedCount++
          }
        }

        is PdfLayoutElement.FormulaElement -> {
          ensurePageOpen()
          val paint = buildTextPaint(
            typefaces = typefaces,
            sizePt = options.baseFontSizePt,
            color = Color.rgb(30, 58, 138),
            fontStyle = PdfFontStyleHint.MONOSPACE,
          )
          val layout = buildStaticLayout(element.expression, paint, (contentW - 24f).toInt(), PdfTextDirectionHint.LTR, PdfTextAlignmentHint.CENTER)
          val boxH = layout.height + 16f
          if (hasDrawnOnCurrentPage && currentY + boxH > contentBottom) {
            startPage(suppressChrome = false)
          }
          currentCanvas?.let { c ->
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(241, 245, 249) }
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
              color = Color.rgb(199, 210, 254)
              style = Paint.Style.STROKE
              strokeWidth = 0.9f
            }
            val rect = RectF(margin, currentY, margin + contentW, currentY + boxH)
            c.drawRoundRect(rect, 6f, 6f, bg)
            c.drawRoundRect(rect, 6f, 6f, stroke)
            drawStaticLayoutAt(c, layout, margin + 12f, currentY + 8f)
          }
          currentY += boxH + 8f
          hasDrawnOnCurrentPage = true
          renderedCount++
        }

        is PdfLayoutElement.CalloutElement -> {
          ensurePageOpen()
          val titlePaint = buildTextPaint(typefaces, options.baseFontSizePt - 0.5f, bold = true, color = Color.rgb(15, 23, 42))
          val bodyPaint = buildTextPaint(typefaces, options.baseFontSizePt - 0.5f, color = Color.rgb(51, 65, 85))
          val titleLayout = buildStaticLayout(element.kindLabel, titlePaint, (contentW - 24f).toInt(), PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.START)
          val bodyLayout = buildStaticLayout(element.text.ifBlank { " " }, bodyPaint, (contentW - 24f).toInt(), PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.START)
          val boxH = titleLayout.height + bodyLayout.height + 20f
          if (hasDrawnOnCurrentPage && currentY + boxH > contentBottom) {
            startPage(suppressChrome = false)
          }
          val (fillColor, barColor) = when {
            element.kindLabel.contains("هشدار") || element.kindLabel.contains("Warn", ignoreCase = true) ->
              Color.rgb(254, 243, 199) to Color.rgb(217, 119, 6)
            element.kindLabel.contains("تعریف") || element.kindLabel.contains("Def", ignoreCase = true) ->
              Color.rgb(238, 242, 255) to Color.rgb(79, 70, 229)
            else -> Color.rgb(236, 253, 245) to Color.rgb(16, 185, 129)
          }
          currentCanvas?.let { c ->
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
            val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = barColor }
            val rect = RectF(margin, currentY, margin + contentW, currentY + boxH)
            c.drawRoundRect(rect, 6f, 6f, bg)
            val barLeft = if (isDocRtl) margin + contentW - 4f else margin
            c.drawRect(barLeft, currentY + 3f, barLeft + 4f, currentY + boxH - 3f, bar)
            drawStaticLayoutAt(c, titleLayout, margin + 12f, currentY + 8f)
            drawStaticLayoutAt(c, bodyLayout, margin + 12f, currentY + 12f + titleLayout.height)
          }
          currentY += boxH + 8f
          hasDrawnOnCurrentPage = true
          renderedCount++
        }

        is PdfLayoutElement.ImageElement -> {
          val imgFile = File(element.localPath)
          if (imgFile.exists()) {
            ensurePageOpen()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(imgFile.absolutePath, bounds)
            val srcW = bounds.outWidth.coerceAtLeast(1)
            val srcH = bounds.outHeight.coerceAtLeast(1)
            val maxImgW = contentW
            val maxImgH = (contentH * 0.65f).coerceAtLeast(120f)
            val ratio = minOf(maxImgW / srcW.toFloat(), maxImgH / srcH.toFloat(), 1.5f)
            val drawW = srcW * ratio
            val drawH = srcH * ratio
            val captionLayout = if (element.caption.isNotBlank()) {
              buildStaticLayout(
                element.caption,
                buildTextPaint(typefaces, 10f, italic = true, color = Color.rgb(100, 116, 139)),
                contentW.toInt(),
                PdfTextDirectionHint.AUTO,
                PdfTextAlignmentHint.CENTER,
              )
            } else {
              null
            }
            val totalBlockH = drawH + (captionLayout?.height?.plus(4f) ?: 0f) + 6f
            if (hasDrawnOnCurrentPage && currentY + totalBlockH > contentBottom) {
              startPage(suppressChrome = false)
            }
            if (sink != null && currentCanvas != null) {
              val bmp = decodeScaledBitmap(imgFile, maxDim = 1200)
              if (bmp != null) {
                val drawX = margin + (contentW - drawW) / 2f
                val dstRect = RectF(drawX, currentY, drawX + drawW, currentY + drawH)
                currentCanvas?.drawBitmap(bmp, null, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
                bmp.recycle()
              }
              if (captionLayout != null) {
                drawStaticLayoutAt(currentCanvas!!, captionLayout, margin, currentY + drawH + 4f)
              }
            }
            currentY += totalBlockH + 6f
            hasDrawnOnCurrentPage = true
            renderedCount++
          }
        }

        is PdfLayoutElement.StampElement -> {
          ensurePageOpen()
          val paint = buildTextPaint(typefaces, 10f, color = Color.rgb(100, 116, 139))
          val layout = buildStaticLayout(element.label, paint, contentW.toInt(), PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.END)
          if (hasDrawnOnCurrentPage && currentY + layout.height + 6f > contentBottom) {
            startPage(suppressChrome = false)
          }
          currentCanvas?.let { drawStaticLayoutAt(it, layout, margin, currentY) }
          currentY += layout.height + 6f
          hasDrawnOnCurrentPage = true
          renderedCount++
        }
      }
    }

    // Avoid emitting an empty trailing page if an explicit PageBreak was last
    if (!hasDrawnOnCurrentPage && pageCount > 1) {
      currentPageSuppressChrome = true
      sink?.closeQuietly()
      pageCount--
    } else {
      closeCurrentPageIfOpen()
    }

    return PdfRenderSummary(
      pageCount = pageCount.coerceAtLeast(1),
      renderedBlocks = renderedCount,
      chapterStartPages = chapterStartPages,
    )
  }

  private fun currentPageOpenFlag(pageCount: Int, currentCanvas: Canvas?, sink: PdfPageSink?): Boolean =
    if (sink == null) pageCount > 0 else currentCanvas != null

  private fun drawAcademicCover(
    canvas: Canvas?,
    doc: AcademicResearchDocument,
    generatedDate: String,
    pageW: Float,
    pageH: Float,
    margin: Float,
    typefaces: PdfTypefaces,
  ) {
    if (canvas == null) return
    val contentW = (pageW - 2f * margin).toInt().coerceAtLeast(120)
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(67, 56, 202)
      style = Paint.Style.STROKE
      strokeWidth = 2f
    }
    canvas.drawRoundRect(
      RectF(margin, margin, pageW - margin, pageH - margin),
      10f,
      10f,
      borderPaint,
    )

    var y = margin + 48f
    if (doc.universityName.isNotBlank()) {
      val uniLayout = buildStaticLayout(
        doc.universityName,
        buildTextPaint(typefaces, 14f, bold = true, color = Color.rgb(51, 65, 85)),
        contentW - 32,
        PdfTextDirectionHint.AUTO,
        PdfTextAlignmentHint.CENTER,
      )
      drawStaticLayoutAt(canvas, uniLayout, margin + 16f, y)
      y += uniLayout.height + 10f
    }
    if (doc.courseName.isNotBlank()) {
      val courseLayout = buildStaticLayout(
        doc.courseName,
        buildTextPaint(typefaces, 12.5f, color = Color.rgb(79, 70, 229)),
        contentW - 32,
        PdfTextDirectionHint.AUTO,
        PdfTextAlignmentHint.CENTER,
      )
      drawStaticLayoutAt(canvas, courseLayout, margin + 16f, y)
      y += courseLayout.height + 36f
    } else {
      y += 32f
    }

    val titleLayout = buildStaticLayout(
      doc.title,
      buildTextPaint(typefaces, 22f, bold = true, color = Color.rgb(30, 27, 75)),
      contentW - 40,
      PdfTextDirectionHint.AUTO,
      PdfTextAlignmentHint.CENTER,
    )
    drawStaticLayoutAt(canvas, titleLayout, margin + 20f, y)
    y += titleLayout.height + 14f

    if (doc.subtitle.isNotBlank()) {
      val subLayout = buildStaticLayout(
        doc.subtitle,
        buildTextPaint(typefaces, 14f, color = Color.rgb(71, 85, 105)),
        contentW - 48,
        PdfTextDirectionHint.AUTO,
        PdfTextAlignmentHint.CENTER,
      )
      drawStaticLayoutAt(canvas, subLayout, margin + 24f, y)
    }

    val metaLines = buildList {
      if (doc.studentName.isNotBlank()) add("پژوهشگر / دانشجو: ${doc.studentName}")
      if (doc.professorName.isNotBlank()) add("استاد راهنما / درس: ${doc.professorName}")
      if (doc.academicYear.isNotBlank()) add("سال تحصیلی: ${doc.academicYear}")
      add(generatedDate)
    }
    val metaPaint = buildTextPaint(typefaces, 12f, color = Color.rgb(51, 65, 85))
    val metaLayout = buildStaticLayout(
      metaLines.joinToString("\n"),
      metaPaint,
      contentW - 40,
      PdfTextDirectionHint.AUTO,
      PdfTextAlignmentHint.CENTER,
    )
    val metaTop = (pageH - margin - 40f - metaLayout.height).coerceAtLeast(pageH * 0.6f)
    drawStaticLayoutAt(canvas, metaLayout, margin + 20f, metaTop)
  }

  private fun drawHeaderFooter(
    canvas: Canvas,
    pageNumber: Int,
    totalPages: Int,
    pageW: Float,
    pageH: Float,
    margin: Float,
    options: PdfExportOptions,
    typefaces: PdfTypefaces,
    headerTitle: String,
    generatedDate: String,
    isDocRtl: Boolean,
  ) {
    val chromePaint = buildTextPaint(typefaces, 9f, color = Color.rgb(100, 116, 139))
    val linePaint = Paint().apply {
      color = Color.rgb(226, 232, 240)
      strokeWidth = 0.7f
    }
    val contentW = (pageW - 2f * margin).toInt().coerceAtLeast(100)

    if (options.showHeader) {
      val headerText = buildString {
        append(headerTitle.take(64))
        if (options.showGeneratedDate) {
          append("  •  $generatedDate")
        }
      }
      val hl = buildStaticLayout(headerText, chromePaint, contentW, PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.START)
      drawStaticLayoutAt(canvas, hl, margin, margin)
      canvas.drawLine(margin, margin + hl.height + 4f, pageW - margin, margin + hl.height + 4f, linePaint)
    }

    if (options.showFooter || options.showPageNumbers) {
      val footerLineY = pageH - margin - 20f
      canvas.drawLine(margin, footerLineY, pageW - margin, footerLineY, linePaint)
      val footerLabel = buildString {
        if (options.showFooter) {
          append(options.author)
        }
        if (options.showFooter && options.showPageNumbers) {
          append("  •  ")
        }
        if (options.showPageNumbers) {
          val pageLabel = if (isDocRtl) "صفحه $pageNumber از $totalPages" else "Page $pageNumber of $totalPages"
          append(pageLabel)
        }
      }
      val fl = buildStaticLayout(footerLabel, chromePaint, contentW, PdfTextDirectionHint.AUTO, PdfTextAlignmentHint.CENTER)
      drawStaticLayoutAt(canvas, fl, margin, footerLineY + 5f)
    }
  }

  private fun buildPlainTextElements(title: String, body: String): List<PdfLayoutElement> =
    buildList {
      if (title.isNotBlank()) {
        add(PdfLayoutElement.TitleBanner(title = title))
      }
      body.split("\n\n").forEach { para ->
        val trimmed = para.trim()
        if (trimmed.isNotEmpty()) {
          add(
            PdfLayoutElement.TextElement(
              text = trimmed,
              fontSizePt = 12f,
            ),
          )
        }
      }
    }

  private fun buildNotebookElements(doc: NotebookExportDocument): List<PdfLayoutElement> =
    buildList {
      add(
        PdfLayoutElement.TitleBanner(
          title = doc.title,
          metaLines = listOfNotNull(
            doc.courseName.takeIf { it.isNotBlank() },
            doc.semesterName.takeIf { it.isNotBlank() },
          ),
        ),
      )
      doc.pages.forEachIndexed { pageIdx, page ->
        if (pageIdx > 0) {
          add(PdfLayoutElement.SectionDivider("${page.pageNumber}. ${page.title}"))
        } else if (page.title.isNotBlank()) {
          add(PdfLayoutElement.SectionDivider(page.title))
        }
        page.blocks.forEach { block ->
          addBlockElements(block, this)
        }
      }
    }

  private fun buildAcademicElements(
    doc: AcademicResearchDocument,
    generatedDate: String,
    options: PdfExportOptions,
    chapterPages: Map<String, Int> = emptyMap(),
  ): List<PdfLayoutElement> {
    val isRtl = containsRtl(doc.title + doc.abstractText + doc.chapters.joinToString("") { it.title })
    return buildList {
      add(PdfLayoutElement.AcademicCover(doc = doc, generatedDate = generatedDate))
      add(PdfLayoutElement.PageBreak(onlyIfNotAtTop = true))

      if (doc.includeTableOfContents && doc.chapters.isNotEmpty()) {
        val tocEntries = doc.chapters.map { ch ->
          ch.title to (chapterPages[ch.title] ?: 2)
        }
        add(PdfLayoutElement.TocSection(isRtl = isRtl, entries = tocEntries))
        add(PdfLayoutElement.PageBreak(onlyIfNotAtTop = true))
      }

      if (doc.abstractText.isNotBlank()) {
        add(
          PdfLayoutElement.TextElement(
            text = if (isRtl) "چکیده" else "Abstract",
            fontSizePt = options.baseFontSizePt + 3f,
            bold = true,
            colorInt = Color.rgb(30, 27, 75),
            drawUnderlineRule = true,
          ),
        )
        add(
          PdfLayoutElement.TextElement(
            text = doc.abstractText,
            fontSizePt = options.baseFontSizePt,
            spaceAfterPt = 10f,
          ),
        )
      }

      doc.chapters.forEach { chapter ->
        add(PdfLayoutElement.SectionDivider("__CHAPTER__:${chapter.title}"))
        chapter.bodyBlocks.forEach { block ->
          addBlockElements(block, this)
        }
      }

      if (doc.footnotes.isNotEmpty()) {
        add(
          PdfLayoutElement.TextElement(
            text = if (isRtl) "پاورقی‌ها" else "Footnotes",
            fontSizePt = options.baseFontSizePt + 2f,
            bold = true,
            colorInt = Color.rgb(30, 27, 75),
            drawUnderlineRule = true,
            spaceBeforePt = 10f,
          ),
        )
        doc.footnotes.forEachIndexed { i, note ->
          add(
            PdfLayoutElement.TextElement(
              text = "[${i + 1}] $note",
              fontSizePt = (options.baseFontSizePt - 1.5f).coerceAtLeast(9.5f),
              colorInt = Color.rgb(71, 85, 105),
              spaceAfterPt = 4f,
            ),
          )
        }
      }

      if (doc.references.isNotEmpty()) {
        add(
          PdfLayoutElement.TextElement(
            text = if (isRtl) "منابع و مآخذ" else "References",
            fontSizePt = options.baseFontSizePt + 2f,
            bold = true,
            colorInt = Color.rgb(30, 27, 75),
            drawUnderlineRule = true,
            spaceBeforePt = 10f,
          ),
        )
        doc.references.forEachIndexed { i, ref ->
          add(
            PdfLayoutElement.TextElement(
              text = "${i + 1}. $ref",
              fontSizePt = (options.baseFontSizePt - 0.5f).coerceAtLeast(10f),
              spaceAfterPt = 5f,
            ),
          )
        }
      }
    }
  }

  private fun addBlockElements(block: NotebookExportBlock, out: MutableList<PdfLayoutElement>) {
    when (block) {
      is NotebookExportBlock.Heading -> {
        out.add(
          PdfLayoutElement.TextElement(
            text = block.text,
            fontSizePt = if (block.level <= 1) 16f else 13.5f,
            bold = true,
            colorInt = Color.rgb(30, 27, 75),
            direction = block.direction,
            spaceBeforePt = 6f,
            spaceAfterPt = 4f,
          ),
        )
      }
      is NotebookExportBlock.Paragraph -> {
        val prefixed = when {
          block.isBullet -> "• ${block.text}"
          block.indexNumber != null -> "${block.indexNumber}. ${block.text}"
          else -> block.text
        }
        val colorInt = if (block.textColorHex != 0L) {
          block.textColorHex.toInt()
        } else {
          Color.rgb(24, 24, 34)
        }
        out.add(
          PdfLayoutElement.TextElement(
            text = prefixed,
            fontSizePt = block.fontSizePt ?: 12f,
            bold = block.bold,
            italic = block.italic,
            underline = block.underline,
            strikethrough = block.strikethrough,
            colorInt = colorInt,
            direction = block.direction,
            alignment = block.alignment,
            fontStyle = block.fontStyle,
            indentPt = (block.indentLevel * 16f).coerceIn(0f, 48f),
          ),
        )
      }
      is NotebookExportBlock.Table -> {
        out.add(PdfLayoutElement.TableElement(block.rows))
      }
      is NotebookExportBlock.Formula -> {
        if (block.expression.isNotBlank()) {
          out.add(PdfLayoutElement.FormulaElement(block.expression))
        }
      }
      is NotebookExportBlock.Callout -> {
        out.add(PdfLayoutElement.CalloutElement(block.kind, block.text))
      }
      is NotebookExportBlock.ImageRef -> {
        out.add(PdfLayoutElement.ImageElement(block.localPath, block.caption))
      }
      is NotebookExportBlock.DatePageStamp -> {
        out.add(PdfLayoutElement.StampElement(block.label))
      }
    }
  }

  private fun detectDocumentRtl(request: ExportRequest): Boolean {
    val sample = buildString {
      append(request.title)
      append(request.plainTextContent.orEmpty().take(200))
      request.notebookDocument?.pages?.take(2)?.forEach { p ->
        append(p.title)
        p.blocks.take(5).forEach { b ->
          if (b is NotebookExportBlock.Paragraph) append(b.text.take(80))
          if (b is NotebookExportBlock.Heading) append(b.text.take(80))
        }
      }
      request.academicDocument?.let {
        append(it.title)
        append(it.abstractText.take(120))
      }
    }
    return containsRtl(sample)
  }

  private fun containsRtl(text: String): Boolean =
    text.any { ch ->
      ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF'
    }

  private fun buildTextPaint(
    typefaces: PdfTypefaces,
    sizePt: Float,
    bold: Boolean = false,
    italic: Boolean = false,
    underline: Boolean = false,
    strikethrough: Boolean = false,
    color: Int = Color.rgb(24, 24, 34),
    fontStyle: PdfFontStyleHint = PdfFontStyleHint.PERSIAN_SANS,
  ): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
      textSize = sizePt
      this.color = color
      isUnderlineText = underline
      isStrikeThruText = strikethrough
      typeface = when (fontStyle) {
        PdfFontStyleHint.MONOSPACE -> when {
          bold && italic -> Typeface.create(typefaces.monospace, Typeface.BOLD_ITALIC)
          bold -> Typeface.create(typefaces.monospace, Typeface.BOLD)
          italic -> Typeface.create(typefaces.monospace, Typeface.ITALIC)
          else -> typefaces.monospace
        }
        PdfFontStyleHint.LATIN_SANS -> when {
          bold && italic -> Typeface.create(typefaces.latinRegular, Typeface.BOLD_ITALIC)
          bold -> Typeface.create(typefaces.latinRegular, Typeface.BOLD)
          italic -> Typeface.create(typefaces.latinRegular, Typeface.ITALIC)
          else -> typefaces.latinRegular
        }
        PdfFontStyleHint.PERSIAN_SANS -> when {
          bold && italic -> typefaces.boldItalic
          bold -> typefaces.bold
          italic -> typefaces.italic
          else -> typefaces.regular
        }
      }
    }

  private fun buildStaticLayout(
    text: String,
    paint: TextPaint,
    widthPx: Int,
    directionHint: PdfTextDirectionHint,
    alignmentHint: PdfTextAlignmentHint,
  ): StaticLayout {
    val safeWidth = widthPx.coerceAtLeast(32)
    val heuristic: TextDirectionHeuristic = when (directionHint) {
      PdfTextDirectionHint.RTL -> TextDirectionHeuristics.RTL
      PdfTextDirectionHint.LTR -> TextDirectionHeuristics.LTR
      PdfTextDirectionHint.AUTO -> if (containsRtl(text)) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR
    }
    val align = when (alignmentHint) {
      PdfTextAlignmentHint.CENTER -> Layout.Alignment.ALIGN_CENTER
      PdfTextAlignmentHint.END -> Layout.Alignment.ALIGN_OPPOSITE
      PdfTextAlignmentHint.START -> Layout.Alignment.ALIGN_NORMAL
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
      .setAlignment(align)
      .setTextDirection(heuristic)
      .setLineSpacing(2f, 1.18f)
      .setIncludePad(false)
      .build()
  }

  private fun drawStaticLayoutAt(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
    canvas.save()
    canvas.translate(x, y)
    layout.draw(canvas)
    canvas.restore()
  }

  private fun decodeScaledBitmap(file: File, maxDim: Int): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, opts)
    if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
    val largest = maxOf(opts.outWidth, opts.outHeight)
    var sample = 1
    while (largest / (sample * 2) >= maxDim) sample *= 2
    return BitmapFactory.decodeFile(
      file.absolutePath,
      BitmapFactory.Options().apply { inSampleSize = sample },
    )
  }
}

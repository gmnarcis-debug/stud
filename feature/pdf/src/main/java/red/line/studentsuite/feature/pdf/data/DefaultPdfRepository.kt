package red.line.studentsuite.feature.pdf.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import java.io.File
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppError
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.pdf.CorruptedPdfException
import red.line.studentsuite.core.export.pdf.EncryptedPdfException
import red.line.studentsuite.core.export.pdf.PdfBinaryCodec
import red.line.studentsuite.core.export.pdf.PdfCompressionReport
import red.line.studentsuite.core.export.pdf.PdfImagePageInput
import red.line.studentsuite.core.export.pdf.PdfInspectionResult
import red.line.studentsuite.core.export.pdf.PdfPrintHelper
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.core.storage.workspace.WorkspaceFolder
import red.line.studentsuite.feature.pdf.domain.PdfCompressOutcome
import red.line.studentsuite.feature.pdf.domain.PdfCompressionPreset
import red.line.studentsuite.feature.pdf.domain.PdfLibraryItem
import red.line.studentsuite.feature.pdf.domain.PdfRepository
import red.line.studentsuite.feature.pdf.domain.PdfToolkitCapabilities
import red.line.studentsuite.feature.pdf.domain.ScannedPageDraft

class DefaultPdfRepository(
  private val context: Context,
  private val workspaceManager: LocalWorkspaceManager,
  private val exportRegistry: ExportEngineRegistry,
  private val dispatchers: AppDispatchers = AppDispatchers(),
) : PdfRepository {

  private val viewerCache = object : LruCache<String, Bitmap>(3) {}

  override fun getCapabilities(): PdfToolkitCapabilities =
    PdfToolkitCapabilities(
      pdfContractReady = exportRegistry.getEngine(ExportFormat.PDF)?.isImplemented == true,
    )

  override suspend fun listWorkspacePdfs(): List<PdfLibraryItem> =
    withContext(dispatchers.io) {
      val candidates = (workspaceManager.listManagedFiles(WorkspaceFolder.PDFS) +
        workspaceManager.listManagedFiles(WorkspaceFolder.EXPORTS))
        .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
        .distinctBy { it.canonicalPath }
        .sortedByDescending { it.lastModified() }

      candidates.mapNotNull { file ->
        runCatching {
          val info = PdfBinaryCodec.inspectPdf(file)
          PdfLibraryItem(
            name = file.name,
            path = file.absolutePath,
            sizeBytes = file.length(),
            pageCount = info.pageCount,
            modifiedAtMillis = file.lastModified(),
          )
        }.getOrElse {
          PdfLibraryItem(
            name = file.name,
            path = file.absolutePath,
            sizeBytes = file.length(),
            pageCount = 0,
            modifiedAtMillis = file.lastModified(),
          )
        }
      }
    }

  override suspend fun importPdfFromUri(uri: Uri): AppResult<PdfLibraryItem> =
    withContext(dispatchers.io) {
      when (val copied = workspaceManager.copyUriToWorkspace(uri, WorkspaceFolder.PDFS, "document", "pdf")) {
        is AppResult.Error -> copied
        is AppResult.Success -> {
          val file = copied.data.file
          when (val inspected = inspectPdf(file)) {
            is AppResult.Error -> {
              file.delete()
              inspected
            }
            is AppResult.Success -> AppResult.Success(
              PdfLibraryItem(
                name = file.name,
                path = file.absolutePath,
                sizeBytes = file.length(),
                pageCount = inspected.data.pageCount,
                modifiedAtMillis = file.lastModified(),
              ),
            )
            AppResult.Loading -> AppResult.Error(AppError.Unexpected())
          }
        }
        AppResult.Loading -> AppResult.Error(AppError.Unexpected())
      }
    }

  override suspend fun inspectPdf(file: File): AppResult<PdfInspectionResult> =
    withContext(dispatchers.io) {
      runCatching {
        PdfBinaryCodec.inspectPdf(file)
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(mapPdfError(it)) },
      )
    }

  override suspend fun renderViewerPage(
    file: File,
    pageIndex: Int,
    targetWidthPx: Int,
  ): AppResult<Bitmap> =
    withContext(dispatchers.io) {
      val safeWidth = targetWidthPx.coerceIn(360, 2200)
      val cacheKey = "${file.absolutePath}|${file.lastModified()}|$pageIndex|$safeWidth"
      viewerCache.get(cacheKey)?.let { cached ->
        if (!cached.isRecycled) {
          return@withContext AppResult.Success(cached)
        }
      }

      if (!file.exists() || !file.isFile) {
        return@withContext AppResult.Error(
          AppError.Storage(LocalizedText("فایل PDF یافت نشد.", "PDF file not found.")),
        )
      }

      runCatching {
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
          val inspected = PdfBinaryCodec.inspectPdf(file)
          val pageSummary = inspected.pages.getOrElse(pageIndex) {
            throw CorruptedPdfException("Invalid page index: $pageIndex")
          }
          val aspect = (pageSummary.heightPt / pageSummary.widthPt.coerceAtLeast(1f)).coerceIn(0.4f, 2.5f)
          val h = (safeWidth * aspect).toInt().coerceIn(200, 3200)
          Bitmap.createBitmap(safeWidth, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
          }
        } else {
          var pfd: ParcelFileDescriptor? = null
          var renderer: PdfRenderer? = null
          var page: PdfRenderer.Page? = null
          try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            if (pageIndex !in 0 until renderer.pageCount) {
              throw CorruptedPdfException("Page index $pageIndex out of bounds")
            }
            page = renderer.openPage(pageIndex)
            val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
            val bmpW = safeWidth
            val bmpH = (bmpW * aspect).toInt().coerceIn(200, 3400)
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
          } finally {
            runCatching { page?.close() }
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
          }
        }
      }.fold(
        onSuccess = { bmp ->
          viewerCache.put(cacheKey, bmp)
          AppResult.Success(bmp)
        },
        onFailure = { AppResult.Error(mapPdfError(it)) },
      )
    }

  override suspend fun clearViewerCache() {
    viewerCache.evictAll()
  }

  override suspend fun mergePdfs(inputPaths: List<String>, outputName: String): AppResult<PdfLibraryItem> =
    withContext(dispatchers.io) {
      if (inputPaths.size < 2) {
        return@withContext AppResult.Error(
          AppError.Validation(LocalizedText("برای ادغام حداقل ۲ فایل PDF انتخاب کنید.", "Select at least 2 PDF files to merge.")),
        )
      }
      runCatching {
        val inputs = inputPaths.map { File(it) }
        val safeName = ensurePdfExtension(workspaceManager.sanitizeFileName(outputName.ifBlank { "merged" }, "pdf"))
        val dest = workspaceManager.resolveUniqueTargetFile(WorkspaceFolder.PDFS, safeName)
        PdfBinaryCodec.mergePdfs(inputs, dest)
        val info = PdfBinaryCodec.inspectPdf(dest)
        PdfLibraryItem(
          name = dest.name,
          path = dest.absolutePath,
          sizeBytes = dest.length(),
          pageCount = info.pageCount,
          modifiedAtMillis = dest.lastModified(),
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(mapPdfError(it)) },
      )
    }

  override suspend fun splitPdfByRange(
    inputPath: String,
    startPage: Int,
    endPage: Int,
    outputName: String,
  ): AppResult<PdfLibraryItem> =
    withContext(dispatchers.io) {
      if (startPage < 1 || endPage < startPage) {
        return@withContext AppResult.Error(
          AppError.Validation(LocalizedText("بازه صفحات نامعتبر است.", "Invalid page range.")),
        )
      }
      extractPages(
        inputPath = inputPath,
        oneBasedPages = (startPage..endPage).toList(),
        outputName = outputName,
      )
    }

  override suspend fun extractPages(
    inputPath: String,
    oneBasedPages: List<Int>,
    outputName: String,
  ): AppResult<PdfLibraryItem> =
    withContext(dispatchers.io) {
      if (oneBasedPages.isEmpty()) {
        return@withContext AppResult.Error(
          AppError.Validation(LocalizedText("حداقل یک صفحه انتخاب کنید.", "Select at least one page.")),
        )
      }
      runCatching {
        val src = File(inputPath)
        val safeName = ensurePdfExtension(workspaceManager.sanitizeFileName(outputName.ifBlank { "${src.nameWithoutExtension}_extract" }, "pdf"))
        val dest = workspaceManager.resolveUniqueTargetFile(WorkspaceFolder.PDFS, safeName)
        PdfBinaryCodec.transformPages(
          inputFile = src,
          outputFile = dest,
          selectedOneBasedPages = oneBasedPages,
        )
        val info = PdfBinaryCodec.inspectPdf(dest)
        PdfLibraryItem(
          name = dest.name,
          path = dest.absolutePath,
          sizeBytes = dest.length(),
          pageCount = info.pageCount,
          modifiedAtMillis = dest.lastModified(),
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(mapPdfError(it)) },
      )
    }

  override suspend fun deletePages(
    inputPath: String,
    oneBasedPagesToDelete: Set<Int>,
    outputName: String,
  ): AppResult<PdfLibraryItem> =
    withContext(dispatchers.io) {
      runCatching {
        val src = File(inputPath)
        val info = PdfBinaryCodec.inspectPdf(src)
        val remaining = (1..info.pageCount).filter { it !in oneBasedPagesToDelete }
        if (remaining.isEmpty()) {
          throw IllegalArgumentException("Cannot delete all pages of the PDF")
        }
        val safeName = ensurePdfExtension(workspaceManager.sanitizeFileName(outputName.ifBlank { "${src.nameWithoutExtension}_trimmed" }, "pdf"))
        val dest = workspaceManager.resolveUniqueTargetFile(WorkspaceFolder.PDFS, safeName)
        PdfBinaryCodec.transformPages(src, dest, remaining)
        val outInfo = PdfBinaryCodec.inspectPdf(dest)
        PdfLibraryItem(
          name = dest.name,
          path = dest.absolutePath,
          sizeBytes = dest.length(),
          pageCount = outInfo.pageCount,
          modifiedAtMillis = dest.lastModified(),
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(mapPdfError(it)) },
      )
    }

  override suspend fun reorderPages(
    inputPath: String,
    newOrderOneBased: List<Int>,
    outputName: String,
  ): AppResult<PdfLibraryItem> = extractPages(inputPath, newOrderOneBased, outputName)

  override suspend fun rotatePages(
    inputPath: String,
    targetPagesOneBased: Set<Int>,
    deltaDegrees: Int,
    outputName: String,
  ): AppResult<PdfLibraryItem> =
    withContext(dispatchers.io) {
      runCatching {
        val src = File(inputPath)
        val info = PdfBinaryCodec.inspectPdf(src)
        val allPages = (1..info.pageCount).toList()
        val rotMap = allPages.mapIndexedNotNull { idx, oneBased ->
          if (targetPagesOneBased.isEmpty() || oneBased in targetPagesOneBased) {
            idx to deltaDegrees
          } else {
            null
          }
        }.toMap()
        val safeName = ensurePdfExtension(workspaceManager.sanitizeFileName(outputName.ifBlank { "${src.nameWithoutExtension}_rotated" }, "pdf"))
        val dest = workspaceManager.resolveUniqueTargetFile(WorkspaceFolder.PDFS, safeName)
        PdfBinaryCodec.transformPages(
          inputFile = src,
          outputFile = dest,
          selectedOneBasedPages = allPages,
          rotationDeltaByOutputPos = rotMap,
        )
        val outInfo = PdfBinaryCodec.inspectPdf(dest)
        PdfLibraryItem(
          name = dest.name,
          path = dest.absolutePath,
          sizeBytes = dest.length(),
          pageCount = outInfo.pageCount,
          modifiedAtMillis = dest.lastModified(),
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(mapPdfError(it)) },
      )
    }

  override suspend fun imagesToPdf(
    imagePaths: List<String>,
    outputName: String,
    fitToA4: Boolean,
  ): AppResult<PdfLibraryItem> =
    withContext(dispatchers.io) {
      if (imagePaths.isEmpty()) {
        return@withContext AppResult.Error(
          AppError.Validation(LocalizedText("حداقل یک تصویر انتخاب کنید.", "Select at least one image.")),
        )
      }
      runCatching {
        val safeName = ensurePdfExtension(workspaceManager.sanitizeFileName(outputName.ifBlank { "images_pdf" }, "pdf"))
        val dest = workspaceManager.resolveUniqueTargetFile(WorkspaceFolder.PDFS, safeName)
        PdfBinaryCodec.writeImagesToPdf(
          images = imagePaths.map { PdfImagePageInput(file = File(it), fitToA4 = fitToA4) },
          outputFile = dest,
        )
        val info = PdfBinaryCodec.inspectPdf(dest)
        PdfLibraryItem(
          name = dest.name,
          path = dest.absolutePath,
          sizeBytes = dest.length(),
          pageCount = info.pageCount,
          modifiedAtMillis = dest.lastModified(),
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(mapPdfError(it)) },
      )
    }

  override suspend fun compressPdf(
    inputPath: String,
    preset: PdfCompressionPreset,
    rasterFallbackIfMostlyVector: Boolean,
    outputName: String,
  ): AppResult<PdfCompressOutcome> =
    withContext(dispatchers.io) {
      runCatching {
        val src = File(inputPath)
        val safeName = ensurePdfExtension(workspaceManager.sanitizeFileName(outputName.ifBlank { "${src.nameWithoutExtension}_compressed" }, "pdf"))
        val dest = workspaceManager.resolveUniqueTargetFile(WorkspaceFolder.PDFS, safeName)
        val report = PdfBinaryCodec.compressPdf(
          inputFile = src,
          outputFile = dest,
          maxImageDimPx = preset.maxDimPx,
          jpegQuality = preset.jpegQuality,
        )

        var finalReport = report
        var usedRaster = false

        val minMeaningfulSaving = (src.length() * 0.03).toLong()
        if (report.savedBytes < minMeaningfulSaving &&
          rasterFallbackIfMostlyVector &&
          !Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        ) {
          val rasterDest = File(workspaceManager.getTempExportDirectory(), "raster_cmp_${System.nanoTime()}.pdf")
          try {
            val renderedCount = rasterizePdfPages(src, rasterDest, preset)
            if (renderedCount > 0 && rasterDest.length() < dest.length()) {
              rasterDest.copyTo(dest, overwrite = true)
              usedRaster = true
              finalReport = PdfCompressionReport(
                originalBytes = src.length(),
                compressedBytes = dest.length(),
                totalImagesFound = report.totalImagesFound,
                recompressedImages = renderedCount,
              )
            }
          } finally {
            rasterDest.delete()
          }
        }

        val notice = when {
          usedRaster -> LocalizedText(
            fa = "صفحات برداری با کیفیت انتخاب‌شده به تصویر فشرده تبدیل شدند تا کاهش حجم واقعی انجام شود.",
            en = "Vector pages were rasterized at your selected quality to achieve size reduction.",
          )
          finalReport.savedBytes < minMeaningfulSaving && finalReport.totalImagesFound == 0 -> LocalizedText(
            fa = "این فایل عمدتاً متنی/برداری است و تصویر قابل فشرده‌سازی ندارد؛ بدون افت کیفیت برداری تقریباً هم‌حجم باقی ماند.",
            en = "This PDF contains mostly vector text without large raster images, so lossless structure stays near original size.",
          )
          else -> null
        }

        val info = PdfBinaryCodec.inspectPdf(dest)
        PdfCompressOutcome(
          outputItem = PdfLibraryItem(
            name = dest.name,
            path = dest.absolutePath,
            sizeBytes = dest.length(),
            pageCount = info.pageCount,
            modifiedAtMillis = dest.lastModified(),
          ),
          report = finalReport,
          usedRasterFallback = usedRaster,
          technicalNotice = notice,
        )
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(mapPdfError(it)) },
      )
    }

  private fun rasterizePdfPages(src: File, outFile: File, preset: PdfCompressionPreset): Int {
    var pfd: ParcelFileDescriptor? = null
    var renderer: PdfRenderer? = null
    return try {
      pfd = ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY)
      renderer = PdfRenderer(pfd)
      val count = renderer.pageCount
      if (count <= 0) return 0
      val firstPage = renderer.openPage(0)
      val pageW = firstPage.width.toFloat()
      val pageH = firstPage.height.toFloat()
      firstPage.close()

      PdfBinaryCodec.writeBitmapPagesToPdf(
        pageWidthPt = pageW,
        pageHeightPt = pageH,
        pageCount = count,
        renderPage = { idx ->
          val page = renderer.openPage(idx)
          try {
            val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
            val targetW = if (page.width >= page.height) preset.maxDimPx else (preset.maxDimPx / aspect).toInt()
            val targetH = (targetW * aspect).toInt().coerceAtLeast(100)
            val bmp = Bitmap.createBitmap(targetW.coerceAtLeast(100), targetH, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
          } finally {
            page.close()
          }
        },
        outputFile = outFile,
        jpegQuality = preset.jpegQuality,
      )
      count
    } finally {
      runCatching { renderer?.close() }
      runCatching { pfd?.close() }
    }
  }

  override suspend fun importImageUriToScanCache(uri: Uri): AppResult<File> =
    withContext(dispatchers.io) {
      runCatching {
        val scanDir = workspaceManager.getScanTempDirectory()
        val dest = File(scanDir, "scan_src_${System.nanoTime()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { inStream ->
          dest.outputStream().use { out ->
            inStream.copyTo(out, bufferSize = 8192)
            out.flush()
          }
        } ?: throw IllegalStateException("Unable to read selected image")
        dest
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  override suspend fun processScannedPage(draft: ScannedPageDraft): AppResult<String> =
    withContext(dispatchers.io) {
      runCatching {
        val processed = DocumentImageProcessor.processScanDraft(
          draft = draft,
          outputDir = workspaceManager.getScanTempDirectory(),
        )
        processed.absolutePath
      }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(AppError.Storage(cause = it)) },
      )
    }

  override suspend fun compileScansToPdf(
    drafts: List<ScannedPageDraft>,
    outputName: String,
  ): AppResult<PdfLibraryItem> =
    withContext(dispatchers.io) {
      if (drafts.isEmpty()) {
        return@withContext AppResult.Error(
          AppError.Validation(LocalizedText("صفحه‌ای برای ساخت PDF اسکن نشده است.", "No scanned pages to compile.")),
        )
      }
      val paths = drafts.map { draft ->
        if (File(draft.processedImagePath).exists()) draft.processedImagePath else draft.sourceImagePath
      }
      val result = imagesToPdf(
        imagePaths = paths,
        outputName = outputName.ifBlank { "scan_${System.currentTimeMillis() / 1000}" },
        fitToA4 = true,
      )
      workspaceManager.cleanExpiredTempFiles(maxAgeMillis = 24 * 60 * 60 * 1000L)
      result
    }

  override suspend fun exportPdfToSafUri(sourcePath: String, destUri: Uri): AppResult<Long> =
    workspaceManager.copyFileToContentUri(File(sourcePath), destUri)

  override fun createShareIntent(path: String): Intent =
    workspaceManager.createShareFileIntent(File(path), "application/pdf")

  override fun createOpenExternalIntent(path: String): Intent =
    workspaceManager.createOpenFileIntent(File(path), "application/pdf")

  override fun printPdf(context: Context, path: String): Boolean =
    PdfPrintHelper.printPdfFile(context, File(path))

  private fun ensurePdfExtension(name: String): String =
    if (name.endsWith(".pdf", ignoreCase = true)) name else "$name.pdf"

  private fun mapPdfError(t: Throwable): AppError =
    when (t) {
      is EncryptedPdfException, is SecurityException -> AppError.Validation(
        LocalizedText(
          fa = "این فایل PDF رمزگذاری‌شده است و بدون رمزگشایی قابل پردازش نیست.",
          en = "This PDF is password-protected and cannot be opened or modified.",
        ),
      )
      is CorruptedPdfException -> AppError.Validation(
        LocalizedText(
          fa = "فایل PDF معتبر نیست یا ساختار آن آسیب دیده است.",
          en = "The selected PDF file is invalid or corrupted.",
        ),
      )
      is IllegalArgumentException -> AppError.Validation(
        LocalizedText(
          fa = t.localizedMessage ?: "ورودی نامعتبر است.",
          en = t.localizedMessage ?: "Invalid PDF input.",
        ),
      )
      else -> AppError.Export(
        LocalizedText(
          fa = "خطا در پردازش PDF: ${t.localizedMessage ?: "خطای نامشخص"}",
          en = "PDF processing failed: ${t.localizedMessage ?: "Unknown error"}",
        ),
      )
    }
}

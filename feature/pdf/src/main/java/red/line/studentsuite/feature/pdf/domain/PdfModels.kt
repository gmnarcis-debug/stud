package red.line.studentsuite.feature.pdf.domain

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.pdf.PdfCompressionReport
import red.line.studentsuite.core.export.pdf.PdfInspectionResult

enum class PdfSubTool(val label: LocalizedText) {
  VIEWER(LocalizedText("مشاهده‌گر", "Viewer")),
  OPERATIONS(LocalizedText("ابزارهای صفحه", "Page Tools")),
  SCANNER(LocalizedText("اسکنر اسناد", "Doc Scanner")),
}

enum class PdfOperationKind(val label: LocalizedText) {
  MERGE(LocalizedText("ادغام PDF", "Merge PDFs")),
  SPLIT_RANGE(LocalizedText("تقسیم بازه", "Split Range")),
  EXTRACT_PAGES(LocalizedText("استخراج صفحات", "Extract Pages")),
  DELETE_PAGES(LocalizedText("حذف صفحات", "Delete Pages")),
  REORDER_PAGES(LocalizedText("چینش مجدد", "Reorder Pages")),
  ROTATE_PAGES(LocalizedText("چرخش صفحات", "Rotate Pages")),
  IMAGES_TO_PDF(LocalizedText("تصویر به PDF", "Images to PDF")),
  COMPRESS(LocalizedText("کاهش حجم", "Compress PDF")),
}

enum class PdfCompressionPreset(
  val maxDimPx: Int,
  val jpegQuality: Int,
  val label: LocalizedText,
) {
  HIGH_COMPRESSION(1000, 56, LocalizedText("فشرده‌سازی بالا (کمترین حجم)", "High Compression")),
  BALANCED(1400, 74, LocalizedText("متعادل (پیشنهادی)", "Balanced")),
  LIGHT(1800, 86, LocalizedText("کیفیت بالا (فشرده‌سازی ملایم)", "Light Optimization")),
}

enum class ScanFilterMode(val label: LocalizedText) {
  ORIGINAL(LocalizedText("اصلی", "Original")),
  DOCUMENT_ENHANCE(LocalizedText("تقویت سند", "Enhance Doc")),
  GRAYSCALE(LocalizedText("خاکستری", "Grayscale")),
  BLACK_AND_WHITE(LocalizedText("سیاه و سفید خوانا", "Crisp B&W")),
}

data class NormalizedCornerPoint(
  val x: Float,
  val y: Float,
)

data class ScannedPageDraft(
  val id: String,
  val sourceImagePath: String,
  val processedImagePath: String,
  // Order: TopLeft, TopRight, BottomRight, BottomLeft
  val corners: List<NormalizedCornerPoint> = listOf(
    NormalizedCornerPoint(0.06f, 0.06f),
    NormalizedCornerPoint(0.94f, 0.06f),
    NormalizedCornerPoint(0.94f, 0.94f),
    NormalizedCornerPoint(0.06f, 0.94f),
  ),
  val brightnessDelta: Float = 0f,
  val contrastScale: Float = 1f,
  val filterMode: ScanFilterMode = ScanFilterMode.DOCUMENT_ENHANCE,
  val rotationDegrees: Int = 0,
)

data class PdfLibraryItem(
  val name: String,
  val path: String,
  val sizeBytes: Long,
  val pageCount: Int,
  val modifiedAtMillis: Long,
)

data class PdfCompressOutcome(
  val outputItem: PdfLibraryItem,
  val report: PdfCompressionReport,
  val usedRasterFallback: Boolean,
  val technicalNotice: LocalizedText?,
)

data class PdfToolkitCapabilities(
  val items: List<LocalizedText> = listOf(
    LocalizedText("مشاهده و مطالعه روان فایل PDF", "Fast Offline PDF Viewer"),
    LocalizedText("ادغام و تقسیم صفحات", "Merge & Split Pages"),
    LocalizedText("حذف، چرخش، چینش مجدد و استخراج صفحات", "Delete, Rotate, Reorder & Extract Pages"),
    LocalizedText("تبدیل تصویر به PDF و اسکنر CameraX", "Image-to-PDF & CameraX Scanner"),
    LocalizedText("کاهش حجم با کنترل کیفیت تصاویر", "Image-Quality PDF Compression"),
    LocalizedText("اشتراک‌گذاری و چاپ مستقیم", "Direct Share & Print"),
  ),
  val pdfContractReady: Boolean,
)

interface PdfRepository {
  fun getCapabilities(): PdfToolkitCapabilities

  suspend fun listWorkspacePdfs(): List<PdfLibraryItem>

  suspend fun importPdfFromUri(uri: Uri): AppResult<PdfLibraryItem>

  suspend fun inspectPdf(file: File): AppResult<PdfInspectionResult>

  suspend fun renderViewerPage(file: File, pageIndex: Int, targetWidthPx: Int): AppResult<Bitmap>

  suspend fun clearViewerCache()

  suspend fun mergePdfs(inputPaths: List<String>, outputName: String): AppResult<PdfLibraryItem>

  suspend fun splitPdfByRange(inputPath: String, startPage: Int, endPage: Int, outputName: String): AppResult<PdfLibraryItem>

  suspend fun extractPages(inputPath: String, oneBasedPages: List<Int>, outputName: String): AppResult<PdfLibraryItem>

  suspend fun deletePages(inputPath: String, oneBasedPagesToDelete: Set<Int>, outputName: String): AppResult<PdfLibraryItem>

  suspend fun reorderPages(inputPath: String, newOrderOneBased: List<Int>, outputName: String): AppResult<PdfLibraryItem>

  suspend fun rotatePages(
    inputPath: String,
    targetPagesOneBased: Set<Int>,
    deltaDegrees: Int,
    outputName: String,
  ): AppResult<PdfLibraryItem>

  suspend fun imagesToPdf(imagePaths: List<String>, outputName: String, fitToA4: Boolean = true): AppResult<PdfLibraryItem>

  suspend fun compressPdf(
    inputPath: String,
    preset: PdfCompressionPreset,
    rasterFallbackIfMostlyVector: Boolean,
    outputName: String,
  ): AppResult<PdfCompressOutcome>

  suspend fun importImageUriToScanCache(uri: Uri): AppResult<File>

  suspend fun processScannedPage(draft: ScannedPageDraft): AppResult<String>

  suspend fun compileScansToPdf(drafts: List<ScannedPageDraft>, outputName: String): AppResult<PdfLibraryItem>

  suspend fun exportPdfToSafUri(sourcePath: String, destUri: Uri): AppResult<Long>

  fun createShareIntent(path: String): Intent

  fun createOpenExternalIntent(path: String): Intent

  fun printPdf(context: Context, path: String): Boolean
}

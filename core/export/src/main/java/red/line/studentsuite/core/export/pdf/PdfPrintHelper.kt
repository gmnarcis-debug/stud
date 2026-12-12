package red.line.studentsuite.core.export.pdf

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfPrintHelper {
  fun printPdfFile(
    context: Context,
    pdfFile: File,
    jobName: String = pdfFile.nameWithoutExtension,
  ): Boolean {
    if (!pdfFile.exists() || !pdfFile.isFile) return false
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
    val adapter = LocalPdfPrintAdapter(pdfFile)
    printManager.print(jobName.ifBlank { "StudentSuite Document" }, adapter, PrintAttributes.Builder().build())
    return true
  }

  private class LocalPdfPrintAdapter(
    private val file: File,
  ) : PrintDocumentAdapter() {
    override fun onLayout(
      oldAttributes: PrintAttributes?,
      newAttributes: PrintAttributes,
      cancellationSignal: CancellationSignal?,
      callback: LayoutResultCallback,
      extras: Bundle?,
    ) {
      if (cancellationSignal?.isCanceled == true) {
        callback.onLayoutCancelled()
        return
      }
      val pageCount = runCatching { PdfBinaryCodec.inspectPdf(file).pageCount }
        .getOrDefault(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
      val info = PrintDocumentInfo.Builder(file.name)
        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
        .setPageCount(pageCount)
        .build()
      callback.onLayoutFinished(info, newAttributes != oldAttributes)
    }

    override fun onWrite(
      pages: Array<out PageRange>?,
      destination: ParcelFileDescriptor,
      cancellationSignal: CancellationSignal?,
      callback: WriteResultCallback,
    ) {
      if (cancellationSignal?.isCanceled == true) {
        callback.onWriteCancelled()
        return
      }
      runCatching {
        FileInputStream(file).use { input ->
          FileOutputStream(destination.fileDescriptor).use { output ->
            input.copyTo(output, bufferSize = 8192)
            output.flush()
          }
        }
      }.onSuccess {
        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
      }.onFailure { err ->
        callback.onWriteFailed(err.localizedMessage ?: "Print write error")
      }
    }
  }
}

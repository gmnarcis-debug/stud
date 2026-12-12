package red.line.studentsuite.feature.pdf.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import red.line.studentsuite.core.export.pdf.PdfBinaryCodec
import red.line.studentsuite.core.export.pdf.PdfImagePageInput
import red.line.studentsuite.feature.pdf.domain.NormalizedCornerPoint
import red.line.studentsuite.feature.pdf.domain.ScanFilterMode
import red.line.studentsuite.feature.pdf.domain.ScannedPageDraft

object DocumentImageProcessor {

  fun processScanDraft(
    draft: ScannedPageDraft,
    outputDir: File,
    maxOutputDim: Int = 1800,
  ): File {
    val srcFile = File(draft.sourceImagePath)
    require(srcFile.exists() && srcFile.isFile) { "Scan source image missing" }

    val baseBmp = decodeOrientedBitmap(srcFile, maxOutputDim, draft.rotationDegrees)
      ?: throw IllegalStateException("Unable to decode scan image")

    val corners = if (draft.corners.size == 4) {
      draft.corners
    } else {
      listOf(
        NormalizedCornerPoint(0f, 0f),
        NormalizedCornerPoint(1f, 0f),
        NormalizedCornerPoint(1f, 1f),
        NormalizedCornerPoint(0f, 1f),
      )
    }

    val warped = warpPerspective(baseBmp, corners, maxOutputDim)
    if (warped !== baseBmp) baseBmp.recycle()

    val enhanced = applyColorAdjustments(
      src = warped,
      brightnessDelta = draft.brightnessDelta,
      contrastScale = draft.contrastScale,
      mode = draft.filterMode,
    )
    if (enhanced !== warped) warped.recycle()

    outputDir.mkdirs()
    val outFile = File(outputDir, "scan_proc_${draft.id}_${System.nanoTime()}.jpg")
    FileOutputStream(outFile).use { fos ->
      enhanced.compress(Bitmap.CompressFormat.JPEG, 90, fos)
      fos.flush()
    }
    enhanced.recycle()
    return outFile
  }

  fun compileImagesToPdf(imageFiles: List<File>, outputFile: File, fitToA4: Boolean = true) {
    val inputs = imageFiles.map { PdfImagePageInput(file = it, fitToA4 = fitToA4, marginPt = 24f) }
    PdfBinaryCodec.writeImagesToPdf(images = inputs, outputFile = outputFile)
  }

  private fun decodeOrientedBitmap(file: File, maxDim: Int, extraRotation: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val largest = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (largest / (sample * 2) >= maxDim) sample *= 2
    val raw = BitmapFactory.decodeFile(
      file.absolutePath,
      BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null

    val exifOrient = runCatching {
      ExifInterface(file.absolutePath).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL,
      )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val exifDeg = when (exifOrient) {
      ExifInterface.ORIENTATION_ROTATE_90 -> 90f
      ExifInterface.ORIENTATION_ROTATE_180 -> 180f
      ExifInterface.ORIENTATION_ROTATE_270 -> 270f
      else -> 0f
    }
    val totalDeg = ((exifDeg + extraRotation) % 360f + 360f) % 360f
    if (totalDeg == 0f) return raw

    val m = Matrix().apply { postRotate(totalDeg) }
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    if (rotated !== raw) raw.recycle()
    return rotated
  }

  private fun warpPerspective(
    src: Bitmap,
    corners: List<NormalizedCornerPoint>,
    maxOutputDim: Int,
  ): Bitmap {
    val w = src.width.toFloat()
    val h = src.height.toFloat()

    val tlX = corners[0].x.coerceIn(0f, 1f) * w
    val tlY = corners[0].y.coerceIn(0f, 1f) * h
    val trX = corners[1].x.coerceIn(0f, 1f) * w
    val trY = corners[1].y.coerceIn(0f, 1f) * h
    val brX = corners[2].x.coerceIn(0f, 1f) * w
    val brY = corners[2].y.coerceIn(0f, 1f) * h
    val blX = corners[3].x.coerceIn(0f, 1f) * w
    val blY = corners[3].y.coerceIn(0f, 1f) * h

    val topWidth = hypot(trX - tlX, trY - tlY)
    val bottomWidth = hypot(brX - blX, brY - blY)
    val leftHeight = hypot(blX - tlX, blY - tlY)
    val rightHeight = hypot(brX - trX, brY - trY)

    var targetW = ((topWidth + bottomWidth) / 2f).toInt().coerceAtLeast(120)
    var targetH = ((leftHeight + rightHeight) / 2f).toInt().coerceAtLeast(120)

    val largest = maxOf(targetW, targetH)
    if (largest > maxOutputDim) {
      val s = maxOutputDim.toFloat() / largest.toFloat()
      targetW = (targetW * s).toInt().coerceAtLeast(120)
      targetH = (targetH * s).toInt().coerceAtLeast(120)
    }

    val srcPts = floatArrayOf(tlX, tlY, trX, trY, brX, brY, blX, blY)
    val dstPts = floatArrayOf(
      0f,
      0f,
      targetW.toFloat(),
      0f,
      targetW.toFloat(),
      targetH.toFloat(),
      0f,
      targetH.toFloat(),
    )

    val matrix = Matrix()
    val mapped = matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
    val outBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    outBmp.eraseColor(Color.WHITE)
    val canvas = Canvas(outBmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (mapped) {
      canvas.drawBitmap(src, matrix, paint)
    } else {
      canvas.drawBitmap(src, null, android.graphics.RectF(0f, 0f, targetW.toFloat(), targetH.toFloat()), paint)
    }
    return outBmp
  }

  private fun applyColorAdjustments(
    src: Bitmap,
    brightnessDelta: Float,
    contrastScale: Float,
    mode: ScanFilterMode,
  ): Bitmap {
    if (mode == ScanFilterMode.ORIGINAL && brightnessDelta == 0f && contrastScale == 1f) {
      return src
    }

    val effectiveContrast = when (mode) {
      ScanFilterMode.DOCUMENT_ENHANCE -> (contrastScale * 1.32f).coerceIn(0.6f, 2.5f)
      ScanFilterMode.BLACK_AND_WHITE -> (contrastScale * 2.1f).coerceIn(1.2f, 3.2f)
      else -> contrastScale.coerceIn(0.5f, 2.5f)
    }
    val effectiveBrightness = when (mode) {
      ScanFilterMode.DOCUMENT_ENHANCE -> brightnessDelta + 14f
      ScanFilterMode.BLACK_AND_WHITE -> brightnessDelta - 18f
      else -> brightnessDelta
    }

    val colorMatrix = ColorMatrix()
    if (mode == ScanFilterMode.GRAYSCALE || mode == ScanFilterMode.BLACK_AND_WHITE) {
      colorMatrix.setSaturation(0f)
    }

    val translate = (-0.5f * effectiveContrast + 0.5f) * 255f + effectiveBrightness
    val bcMatrix = ColorMatrix(
      floatArrayOf(
        effectiveContrast, 0f, 0f, 0f, translate,
        0f, effectiveContrast, 0f, 0f, translate,
        0f, 0f, effectiveContrast, 0f, translate,
        0f, 0f, 0f, 1f, 0f,
      ),
    )
    colorMatrix.postConcat(bcMatrix)

    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
      colorFilter = ColorMatrixColorFilter(colorMatrix)
    }
    canvas.drawBitmap(src, 0f, 0f, paint)
    return out
  }
}

package red.line.studentsuite.feature.pdf.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.pdf.domain.NormalizedCornerPoint
import red.line.studentsuite.feature.pdf.domain.ScanFilterMode
import red.line.studentsuite.feature.pdf.domain.ScannedPageDraft

@Composable
fun PdfScannerSection(
  uiState: PdfUiState,
  onCapturedImageFile: (File) -> Unit,
  onImportScanImages: (List<android.net.Uri>) -> Unit,
  onSelectDraft: (Int) -> Unit,
  onRemoveDraft: (Int) -> Unit,
  onUpdateCorner: (Int, NormalizedCornerPoint) -> Unit,
  onUpdateBrightnessContrast: (Float, Float) -> Unit,
  onSetFilterMode: (ScanFilterMode) -> Unit,
  onRotate90: () -> Unit,
  onApplyProcessing: () -> Unit,
  onCompileToPdf: (String) -> Unit,
) {
  val context = LocalContext.current
  var isCameraLive by remember { mutableStateOf(false) }
  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
    )
  }
  var permissionDeniedOnce by remember { mutableStateOf(false) }
  var outName by remember { mutableStateOf("scanned_document") }

  val cameraPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasCameraPermission = granted
    if (granted) {
      isCameraLive = true
      permissionDeniedOnce = false
    } else {
      permissionDeniedOnce = true
    }
  }

  val galleryPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
  ) { uris ->
    if (uris.isNotEmpty()) {
      onImportScanImages(uris)
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("pdf_scanner_section")) {
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = localized(LocalizedText("اسکنر آفلاین اسناد (CameraX)", "Offline Document Scanner")),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = localized(
              LocalizedText(
                "عکسبرداری با دوربین یا انتخاب از گالری، برش لبه‌ها، تصحیح پرسپکتیو و تبدیل به PDF",
                "Capture via camera or gallery, adjust 4 corners, enhance contrast & export multi-page PDF",
              ),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = {
            if (hasCameraPermission) {
              isCameraLive = !isCameraLive
            } else {
              cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
          },
          modifier = Modifier.weight(1f).testTag("scanner_camera_button"),
        ) {
          Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            localized(
              if (isCameraLive) LocalizedText("بستن دوربین", "Close Camera")
              else LocalizedText("اسکن با دوربین", "Scan Camera"),
            ),
          )
        }

        OutlinedButton(
          onClick = {
            galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          },
          modifier = Modifier.weight(1f).testTag("scanner_gallery_button"),
        ) {
          Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(localized(LocalizedText("انتخاب از گالری", "Gallery Import")))
        }
      }

      if (permissionDeniedOnce && !hasCameraPermission) {
        Spacer(Modifier.height(8.dp))
        Text(
          text = localized(
            LocalizedText(
              "دسترسی دوربین داده نشد. بدون دوربین هم می‌توانید از دکمه «انتخاب از گالری» تصاویر جزوه را اسکن و تبدیل به PDF کنید.",
              "Camera permission denied. You can still import photos from Gallery to crop, enhance, and build a PDF.",
            ),
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }

    if (isCameraLive && hasCameraPermission) {
      CameraXScanCard(
        onCaptured = { file ->
          onCapturedImageFile(file)
          isCameraLive = false
        },
        onError = { isCameraLive = false },
      )
    }

    if (uiState.scanDrafts.isNotEmpty()) {
      StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = localized(LocalizedText("صفحات اسکن‌شده (${uiState.scanDrafts.size})", "Scanned Pages (${uiState.scanDrafts.size})")),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          uiState.scanDrafts.forEachIndexed { idx, draft ->
            FilterChip(
              selected = idx == uiState.activeScanIndex,
              onClick = { onSelectDraft(idx) },
              label = { Text(localized(LocalizedText("صفحه ${idx + 1}", "Page ${idx + 1}"))) },
              trailingIcon = {
                IconButton(
                  onClick = { onRemoveDraft(idx) },
                  modifier = Modifier.size(18.dp),
                ) {
                  Icon(Icons.Rounded.Delete, contentDescription = "Remove page", modifier = Modifier.size(14.dp))
                }
              },
            )
          }
        }
      }

      uiState.activeScanDraft?.let { activeDraft ->
        ScanEditorCard(
          draft = activeDraft,
          onUpdateCorner = onUpdateCorner,
          onUpdateBrightnessContrast = onUpdateBrightnessContrast,
          onSetFilterMode = onSetFilterMode,
          onRotate90 = onRotate90,
          onApplyProcessing = onApplyProcessing,
        )
      }

      StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
          value = outName,
          onValueChange = { outName = it },
          label = { Text(localized(LocalizedText("نام PDF اسکن‌شده", "Scanned PDF Name"))) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Button(
          onClick = { onCompileToPdf(outName) },
          enabled = !uiState.isBusy,
          modifier = Modifier.fillMaxWidth().testTag("scanner_compile_pdf_button"),
        ) {
          Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            localized(
              LocalizedText(
                "ساخت PDF نهایی (${uiState.scanDrafts.size} صفحه)",
                "Save Final PDF (${uiState.scanDrafts.size} pages)",
              ),
            ),
          )
        }
      }
    }
  }
}

@Composable
private fun CameraXScanCard(
  onCaptured: (File) -> Unit,
  onError: (String) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }

  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(300.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(Color.Black),
    ) {
      AndroidView(
        factory = { ctx ->
          val previewView = PreviewView(ctx)
          val providerFuture = ProcessCameraProvider.getInstance(ctx)
          providerFuture.addListener(
            {
              runCatching {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                  it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                  .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                  .build()
                imageCaptureRef = capture
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                  lifecycleOwner,
                  CameraSelector.DEFAULT_BACK_CAMERA,
                  preview,
                  capture,
                )
              }.onFailure { err ->
                onError(err.localizedMessage ?: "Camera unavailable")
              }
            },
            ContextCompat.getMainExecutor(ctx),
          )
          previewView
        },
        modifier = Modifier.fillMaxSize(),
      )

      Button(
        onClick = {
          val capture = imageCaptureRef ?: return@Button
          val tempDir = File(context.cacheDir, "student_suite_temp/camera_scans").apply { mkdirs() }
          val outFile = File(tempDir, "cam_${System.nanoTime()}.jpg")
          val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
          capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
              override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                onCaptured(outFile)
              }

              override fun onError(exception: ImageCaptureException) {
                onError(exception.localizedMessage ?: "Capture failed")
              }
            },
          )
        },
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(12.dp),
      ) {
        Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(localized(LocalizedText("ثبت عکس سند", "Capture Page")))
      }
    }
  }
}

@Composable
private fun ScanEditorCard(
  draft: ScannedPageDraft,
  onUpdateCorner: (Int, NormalizedCornerPoint) -> Unit,
  onUpdateBrightnessContrast: (Float, Float) -> Unit,
  onSetFilterMode: (ScanFilterMode) -> Unit,
  onRotate90: () -> Unit,
  onApplyProcessing: () -> Unit,
) {
  var showCropHandles by remember { mutableStateOf(false) }
  var draggedCornerIdx by remember { mutableIntStateOf(-1) }

  val displayPath = if (showCropHandles) draft.sourceImagePath else draft.processedImagePath
  val previewBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = displayPath, key2 = draft.rotationDegrees) {
    value = withContext(Dispatchers.IO) {
      runCatching {
        val file = File(displayPath)
        if (!file.exists()) return@runCatching null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= 1000) sample *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
      }.getOrNull()
    }
  }

  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = localized(LocalizedText("برش پرسپکتیو و بهبود تصویر", "Perspective Crop & Enhance")),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
      Row {
        FilterChip(
          selected = showCropHandles,
          onClick = { showCropHandles = !showCropHandles },
          label = { Text(localized(if (showCropHandles) LocalizedText("نمایش نتیجه", "Preview Result") else LocalizedText("برش ۴ گوشه", "4-Corner Crop"))) },
        )
        IconButton(onClick = onRotate90) {
          Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate 90°")
        }
      }
    }

    Spacer(Modifier.height(8.dp))
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(0.75f)
        .clip(RoundedCornerShape(10.dp))
        .background(Color(0xFF0F172A)),
      contentAlignment = Alignment.Center,
    ) {
      val bmp = previewBitmap
      if (bmp != null) {
        Image(
          bitmap = bmp,
          contentDescription = "Scan preview",
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )
      }
      if (showCropHandles) {
        val accent = MaterialTheme.colorScheme.primary
        Canvas(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(draft.id) {
              detectDragGestures(
                onDragStart = { pos ->
                  val w = size.width.toFloat().coerceAtLeast(1f)
                  val h = size.height.toFloat().coerceAtLeast(1f)
                  var bestIdx = -1
                  var bestDist = Float.MAX_VALUE
                  draft.corners.forEachIndexed { idx, pt ->
                    val d = hypot(pos.x - pt.x * w, pos.y - pt.y * h)
                    if (d < bestDist) {
                      bestDist = d
                      bestIdx = idx
                    }
                  }
                  draggedCornerIdx = if (bestDist < 120f) bestIdx else -1
                },
                onDragEnd = { draggedCornerIdx = -1 },
                onDrag = { change, _ ->
                  change.consume()
                  val idx = draggedCornerIdx
                  if (idx in 0..3) {
                    val nx = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0.02f, 0.98f)
                    val ny = (change.position.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0.02f, 0.98f)
                    onUpdateCorner(idx, NormalizedCornerPoint(nx, ny))
                  }
                },
              )
            },
        ) {
          if (draft.corners.size == 4) {
            val pts = draft.corners.map { Offset(it.x * size.width, it.y * size.height) }
            val path = Path().apply {
              moveTo(pts[0].x, pts[0].y)
              lineTo(pts[1].x, pts[1].y)
              lineTo(pts[2].x, pts[2].y)
              lineTo(pts[3].x, pts[3].y)
              close()
            }
            drawPath(path, color = accent, style = Stroke(width = 4f))
            pts.forEach { pt ->
              drawCircle(color = Color.White, radius = 16f, center = pt)
              drawCircle(color = accent, radius = 11f, center = pt)
            }
          }
        }
      }
    }

    Spacer(Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ScanFilterMode.entries.forEach { mode ->
        FilterChip(
          selected = draft.filterMode == mode,
          onClick = { onSetFilterMode(mode) },
          label = { Text(localized(mode.label)) },
        )
      }
    }

    Text(
      text = localized(LocalizedText("روشنایی (${draft.brightnessDelta.toInt()})", "Brightness (${draft.brightnessDelta.toInt()})")),
      style = MaterialTheme.typography.labelSmall,
    )
    Slider(
      value = draft.brightnessDelta,
      onValueChange = { onUpdateBrightnessContrast(it, draft.contrastScale) },
      valueRange = -60f..60f,
    )

    Text(
      text = localized(LocalizedText("کنتراست (${String.format(java.util.Locale.US, "%.2fx", draft.contrastScale)})", "Contrast (${String.format(java.util.Locale.US, "%.2fx", draft.contrastScale)})")),
      style = MaterialTheme.typography.labelSmall,
    )
    Slider(
      value = draft.contrastScale,
      onValueChange = { onUpdateBrightnessContrast(draft.brightnessDelta, it) },
      valueRange = 0.6f..2.0f,
    )

    Button(
      onClick = {
        showCropHandles = false
        onApplyProcessing()
      },
      modifier = Modifier.fillMaxWidth(),
    ) {
      Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text(localized(LocalizedText("اعمال برش و بهبود تصویر", "Apply Crop & Enhancement")))
    }
  }
}

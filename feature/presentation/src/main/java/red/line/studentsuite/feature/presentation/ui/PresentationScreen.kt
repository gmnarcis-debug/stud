package red.line.studentsuite.feature.presentation.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.PresentationAspectRatio
import red.line.studentsuite.core.export.domain.PresentationTemplateStyle
import red.line.studentsuite.core.export.domain.SlideLayoutKind
import red.line.studentsuite.feature.presentation.domain.PresentationDeck
import red.line.studentsuite.feature.presentation.domain.PresentationElementKind

private val SlideAccentPalette = listOf(0xFF4338CAL, 0xFF0284C7L, 0xFF10B981L, 0xFFB45309L, 0xFFBE123CL, 0xFF334155L)
private val SlideBgPalette = listOf(0xFFFFFFFFL, 0xFFF8FAFC, 0xFFF0F9FF, 0xFFECFDF5, 0xFF0F172AL)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresentationScreen(
  uiState: PresentationUiState,
  viewModel: PresentationViewModel? = null,
  modifier: Modifier = Modifier,
) {
  val deck = uiState.activeDeck
  if (deck == null || viewModel == null) {
    PresentationLibraryView(uiState = uiState, viewModel = viewModel, modifier = modifier)
    return
  }

  if (uiState.isFullscreenMode) {
    FullscreenSlidePlayer(
      deck = deck,
      activeIndex = uiState.activeSlideIndex,
      onPrev = { viewModel.selectSlide(uiState.activeSlideIndex - 1) },
      onNext = { viewModel.selectSlide(uiState.activeSlideIndex + 1) },
      onExit = { viewModel.setFullscreenMode(false) },
    )
    return
  }

  val context = LocalContext.current
  var showAddSlideLayoutDialog by remember { mutableStateOf(false) }

  BackHandler { viewModel.closeEditor() }

  var showImageSourceDialog by remember { mutableStateOf(false) }
  var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

  // System file picker (does not depend on Google's photo picker / internet access)
  val imagePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri: Uri? ->
    if (uri != null) viewModel.importImageElementFromUri(uri)
  }

  val cameraLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.TakePicture(),
  ) { saved: Boolean ->
    val uri = pendingCameraUri
    pendingCameraUri = null
    if (saved && uri != null) viewModel.importImageElementFromUri(uri)
  }

  fun launchCamera() {
    val dir = File(context.cacheDir, "student_suite_temp/camera_images").apply { mkdirs() }
    val photoFile = File(dir, "cam_${System.currentTimeMillis()}.jpg")
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
    pendingCameraUri = uri
    try {
      cameraLauncher.launch(uri)
    } catch (_: ActivityNotFoundException) {
      pendingCameraUri = null
    }
  }

  val cameraPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted: Boolean ->
    if (granted) launchCamera()
  }

  val savePptxLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(ExportFormat.PPTX.mimeType),
  ) { uri: Uri? ->
    if (uri != null) viewModel.copyExportedToUri(uri)
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("presentation_editor_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (uiState.isExporting) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 900.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = viewModel::closeEditor, modifier = Modifier.testTag("pres_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = localized(LocalizedText("بازگشت", "Back")))
              }
              OutlinedTextField(
                value = deck.title,
                onValueChange = viewModel::setDeckTitle,
                label = { Text(localized(LocalizedText("عنوان ارائه", "Presentation Title"))) },
                singleLine = true,
                modifier = Modifier
                  .weight(1f)
                  .testTag("pres_deck_title_input"),
              )
              IconButton(
                onClick = { viewModel.setFullscreenMode(true) },
                modifier = Modifier.testTag("pres_fullscreen_button"),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = localized(LocalizedText("پخش تمام‌صفحه", "Present")))
              }
            }
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              PresentationAspectRatio.entries.forEach { ratio ->
                FilterChip(
                  selected = deck.aspectRatio == ratio,
                  onClick = { viewModel.setAspectRatio(ratio) },
                  label = { Text(localized(LocalizedText(ratio.labelFa, ratio.labelEn))) },
                )
              }
              Button(
                onClick = viewModel::exportPptx,
                enabled = !uiState.isExporting,
                modifier = Modifier.testTag("pres_export_pptx_button"),
              ) {
                Icon(Icons.Rounded.Slideshow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(localized(LocalizedText("خروجی PPTX", "Export PPTX")))
              }
            }
          }
        }
      }

      uiState.errorMessage?.let { err ->
        item {
          StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(localized(err), color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
              TextButton(onClick = viewModel::clearMessages) { Text(localized(LocalizedText("بستن", "Dismiss"))) }
            }
          }
        }
      }

      uiState.statusMessage?.let { msg ->
        item {
          StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(localized(msg), color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::clearMessages) { Text(localized(LocalizedText("بستن", "Dismiss"))) }
              }
              if (uiState.exportedPptxPath != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(onClick = { savePptxLauncher.launch("${deck.title.ifBlank { "presentation" }}.pptx") }) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(localized(LocalizedText("ذخیره با SAF", "Save Copy")))
                  }
                  OutlinedButton(
                    onClick = { viewModel.buildShareIntent()?.let { runCatching { context.startActivity(it) } } },
                  ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(localized(LocalizedText("اشتراک", "Share")))
                  }
                }
              }
            }
          }
        }
      }

      // Slide Strip + Controls
      item {
        StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              deck.slides.forEachIndexed { idx, s ->
                FilterChip(
                  selected = idx == uiState.activeSlideIndex,
                  onClick = { viewModel.selectSlide(idx) },
                  label = { Text("${idx + 1}. ${s.title}") },
                  modifier = Modifier.testTag("pres_slide_chip_$idx"),
                )
              }
              FilterChip(
                selected = false,
                onClick = { showAddSlideLayoutDialog = true },
                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(localized(LocalizedText("اسلاید جدید", "New Slide"))) },
                modifier = Modifier.testTag("pres_add_slide_button"),
              )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              OutlinedButton(onClick = viewModel::duplicateActiveSlide) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(localized(LocalizedText("کپی اسلاید", "Duplicate")))
              }
              OutlinedButton(onClick = { viewModel.moveActiveSlide(-1) }, enabled = uiState.activeSlideIndex > 0) {
                Text(localized(LocalizedText("جلوتر", "Move Back")))
              }
              OutlinedButton(onClick = { viewModel.moveActiveSlide(1) }, enabled = uiState.activeSlideIndex < deck.slides.lastIndex) {
                Text(localized(LocalizedText("عقب‌تر", "Move Forward")))
              }
              if (deck.slides.size > 1) {
                OutlinedButton(onClick = viewModel::deleteActiveSlide) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(localized(LocalizedText("حذف", "Delete")), color = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }
      }

      // Live Canvas Preview
      uiState.activeSlide?.let { slide ->
        item {
          PresentationSlideCanvas(
            slide = slide,
            slideNumber = uiState.activeSlideIndex + 1,
            aspectRatio = deck.aspectRatio,
            selectedElementId = uiState.selectedElementId,
            onSelectElement = viewModel::selectElement,
          )
        }

        // Add Elements & Slide Styling
        item {
          StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = localized(LocalizedText("افزودن المان و رنگ‌بندی اسلاید", "Add Elements & Slide Colors")),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                  selected = false,
                  onClick = { viewModel.addElement(PresentationElementKind.TEXT) },
                  leadingIcon = { Icon(Icons.Rounded.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text(localized(LocalizedText("+ متن", "+ Text"))) },
                  modifier = Modifier.testTag("pres_add_text_button"),
                )
                FilterChip(
                  selected = false,
                  onClick = { showImageSourceDialog = true },
                  leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text(localized(LocalizedText("+ تصویر", "+ Image"))) },
                )
                FilterChip(
                  selected = false,
                  onClick = { viewModel.addElement(PresentationElementKind.TABLE) },
                  leadingIcon = { Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text(localized(LocalizedText("+ جدول", "+ Table"))) },
                )
                FilterChip(
                  selected = false,
                  onClick = { viewModel.addElement(PresentationElementKind.CHART) },
                  leadingIcon = { Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text(localized(LocalizedText("+ نمودار", "+ Chart"))) },
                )
                FilterChip(
                  selected = false,
                  onClick = { viewModel.addElement(PresentationElementKind.SHAPE) },
                  leadingIcon = { Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text(localized(LocalizedText("+ شکل/خط", "+ Shape"))) },
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(localized(LocalizedText("پس‌زمینه:", "BG:")), style = MaterialTheme.typography.labelMedium)
                SlideBgPalette.forEach { hex ->
                  Box(
                    modifier = Modifier
                      .size(22.dp)
                      .clip(CircleShape)
                      .background(Color(hex))
                      .border(
                        width = if (slide.backgroundColorHex == hex) 2.5.dp else 1.dp,
                        color = if (slide.backgroundColorHex == hex) MaterialTheme.colorScheme.primary else Color.Gray,
                        shape = CircleShape,
                      )
                      .clickable { viewModel.updateActiveSlide { it.copy(backgroundColorHex = hex) } },
                  )
                }
                Spacer(Modifier.width(8.dp))
                Text(localized(LocalizedText("شماره اسلاید", "Slide #")), style = MaterialTheme.typography.labelMedium)
                Switch(
                  checked = slide.showSlideNumber,
                  onCheckedChange = { show -> viewModel.updateActiveSlide { it.copy(showSlideNumber = show) } },
                )
              }
            }
          }
        }
      }

      uiState.selectedElement?.let { el ->
        item {
          PresentationElementInspector(
            element = el,
            onUpdate = viewModel::updateSelectedElement,
            onMoveLayer = viewModel::changeSelectedElementLayer,
            onDelete = viewModel::deleteSelectedElement,
            onPickImage = { showImageSourceDialog = true },
          )
        }
      }
    }
  }

  if (showImageSourceDialog) {
    AlertDialog(
      onDismissRequest = { showImageSourceDialog = false },
      title = { Text(localized(LocalizedText("افزودن تصویر", "Add Image"))) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              showImageSourceDialog = false
              imagePicker.launch(arrayOf("image/*"))
            },
            modifier = Modifier.fillMaxWidth().testTag("pres_image_gallery_button"),
          ) {
            Text(localized(LocalizedText("انتخاب از گالری / فایل‌ها", "Choose from gallery / files")))
          }
          OutlinedButton(
            onClick = {
              showImageSourceDialog = false
              val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
              if (granted) launchCamera() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            modifier = Modifier.fillMaxWidth().testTag("pres_image_camera_button"),
          ) {
            Text(localized(LocalizedText("گرفتن عکس با دوربین", "Take a photo")))
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showImageSourceDialog = false }) {
          Text(localized(LocalizedText("انصراف", "Cancel")))
        }
      },
    )
  }

  if (showAddSlideLayoutDialog) {
    AlertDialog(
      onDismissRequest = { showAddSlideLayoutDialog = false },
      title = { Text(localized(LocalizedText("انتخاب چیدمان اسلاید", "Choose Slide Layout"))) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          SlideLayoutKind.entries.forEach { layout ->
            OutlinedButton(
              onClick = {
                showAddSlideLayoutDialog = false
                viewModel.addSlide(layout)
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(localized(LocalizedText(layout.labelFa, layout.labelEn)))
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showAddSlideLayoutDialog = false }) {
          Text(localized(LocalizedText("بستن", "Close")))
        }
      },
    )
  }
}

@Composable
private fun PresentationLibraryView(
  uiState: PresentationUiState,
  viewModel: PresentationViewModel?,
  modifier: Modifier = Modifier,
) {
  var showTemplateDialog by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("presentation_screen"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 840.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        SectionHeader(
          title = LocalizedText("پاورپوینت‌ساز آفلاین", "Presentation Builder"),
          subtitle = LocalizedText("ساخت ارائه با قالب‌های آماده، نمودار، جدول و خروجی واقعی PPTX", "Create slide decks with templates, charts & real PPTX export"),
        )
      }
      if (viewModel != null) {
        item {
          Button(
            onClick = { showTemplateDialog = true },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("pres_new_deck_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(localized(LocalizedText("ارائه جدید از قالب", "New Deck from Template")))
          }
        }
      }
      if (uiState.decks.isEmpty()) {
        item {
          EmptyStatePanel(
            icon = Icons.Rounded.Slideshow,
            title = LocalizedText("هنوز ارائه‌ای ساخته نشده است", "No Presentations Yet"),
            description = LocalizedText(
              "از ۶ قالب دانشگاهی، دفاع، کلاسی، مینیمال، تصویری و رسمی استفاده کنید و فایل PPTX واقعی بگیرید.",
              "Start from 6 academic templates and export editable PowerPoint (.pptx) decks.",
            ),
          )
        }
      } else {
        items(uiState.decks, key = { it.id }) { deck: PresentationDeck ->
          StudentSuiteCard(
            modifier = Modifier
              .fillMaxWidth()
              .clickable(enabled = viewModel != null) { viewModel?.openDeck(deck) }
              .testTag("pres_deck_card_${deck.id}"),
          ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(deck.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                  text = "${deck.slides.size} ${localized(LocalizedText("اسلاید", "slides"))} • ${localized(LocalizedText(deck.templateStyle.labelFa, deck.templateStyle.labelEn))} • ${localized(LocalizedText(deck.aspectRatio.labelFa, deck.aspectRatio.labelEn))}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (viewModel != null) {
                IconButton(onClick = { viewModel.duplicateDeck(deck.id) }) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = localized(LocalizedText("کپی", "Duplicate")))
                }
                IconButton(onClick = { viewModel.deleteDeck(deck.id) }) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = localized(LocalizedText("حذف", "Delete")), tint = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showTemplateDialog && viewModel != null) {
    AlertDialog(
      onDismissRequest = { showTemplateDialog = false },
      title = { Text(localized(LocalizedText("انتخاب قالب ارائه", "Choose Deck Template"))) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          PresentationTemplateStyle.entries.forEach { style ->
            OutlinedButton(
              onClick = {
                showTemplateDialog = false
                viewModel.createDeckFromTemplate(style)
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("pres_template_${style.name.lowercase()}"),
            ) {
              Text(localized(LocalizedText(style.labelFa, style.labelEn)))
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showTemplateDialog = false }) {
          Text(localized(LocalizedText("انصراف", "Cancel")))
        }
      },
    )
  }
}

@Composable
private fun FullscreenSlidePlayer(
  deck: PresentationDeck,
  activeIndex: Int,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onExit: () -> Unit,
) {
  BackHandler { onExit() }
  val slide = deck.slides.getOrNull(activeIndex) ?: return

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF0F172A))
      .padding(16.dp)
      .testTag("pres_fullscreen_player"),
    verticalArrangement = Arrangement.SpaceBetween,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${deck.title} (${activeIndex + 1}/${deck.slides.size})",
        color = Color.White,
        style = MaterialTheme.typography.titleSmall,
      )
      IconButton(onClick = onExit) {
        Icon(Icons.Rounded.Close, contentDescription = localized(LocalizedText("خروج", "Exit")), tint = Color.White)
      }
    }

    PresentationSlideCanvas(
      slide = slide,
      slideNumber = activeIndex + 1,
      aspectRatio = deck.aspectRatio,
      interactive = false,
      modifier = Modifier.widthIn(max = 920.dp),
    )

    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      OutlinedButton(onClick = onPrev, enabled = activeIndex > 0) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(4.dp))
        Text(localized(LocalizedText("قبلی", "Previous")), color = Color.White)
      }
      Button(onClick = onNext, enabled = activeIndex < deck.slides.lastIndex) {
        Text(localized(LocalizedText("بعدی", "Next")))
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
      }
    }
  }
}

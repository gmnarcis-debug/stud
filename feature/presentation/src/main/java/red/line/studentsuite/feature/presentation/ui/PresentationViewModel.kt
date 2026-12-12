package red.line.studentsuite.feature.presentation.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.PresentationAspectRatio
import red.line.studentsuite.core.export.domain.PresentationTemplateStyle
import red.line.studentsuite.core.export.domain.SlideLayoutKind
import red.line.studentsuite.feature.presentation.domain.PresentationCapabilities
import red.line.studentsuite.feature.presentation.domain.PresentationDeck
import red.line.studentsuite.feature.presentation.domain.PresentationElement
import red.line.studentsuite.feature.presentation.domain.PresentationElementKind
import red.line.studentsuite.feature.presentation.domain.PresentationRepository
import red.line.studentsuite.feature.presentation.domain.PresentationSlide
import red.line.studentsuite.feature.presentation.domain.PresentationTemplates

data class PresentationUiState(
  val capabilities: PresentationCapabilities,
  val decks: List<PresentationDeck> = emptyList(),
  val activeDeck: PresentationDeck? = null,
  val activeSlideIndex: Int = 0,
  val selectedElementId: String? = null,
  val isFullscreenMode: Boolean = false,
  val isExporting: Boolean = false,
  val exportedPptxPath: String? = null,
  val statusMessage: LocalizedText? = null,
  val errorMessage: LocalizedText? = null,
) {
  val activeSlide: PresentationSlide?
    get() = activeDeck?.slides?.getOrNull(activeSlideIndex)

  val selectedElement: PresentationElement?
    get() = activeSlide?.elements?.firstOrNull { it.id == selectedElementId }
}

class PresentationViewModel(
  private val repository: PresentationRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    PresentationUiState(capabilities = repository.getCapabilities()),
  )
  val uiState: StateFlow<PresentationUiState> = _uiState.asStateFlow()

  private var autoSaveJob: Job? = null

  init {
    refreshDecks()
  }

  fun refreshDecks() {
    viewModelScope.launch {
      val list = repository.loadDecks()
      _uiState.update { it.copy(decks = list) }
    }
  }

  fun createDeckFromTemplate(
    style: PresentationTemplateStyle,
    ratio: PresentationAspectRatio = PresentationAspectRatio.WIDESCREEN_16_9,
  ) {
    val created = PresentationTemplates.createDeckFromTemplate(style, ratio)
    viewModelScope.launch {
      val saved = repository.saveDeck(created)
      _uiState.update {
        it.copy(
          activeDeck = saved,
          activeSlideIndex = 0,
          selectedElementId = saved.slides.firstOrNull()?.elements?.firstOrNull()?.id,
          isFullscreenMode = false,
          exportedPptxPath = null,
          statusMessage = null,
          errorMessage = null,
        )
      }
      refreshDecks()
    }
  }

  fun openDeck(deck: PresentationDeck) {
    _uiState.update {
      it.copy(
        activeDeck = deck,
        activeSlideIndex = 0,
        selectedElementId = deck.slides.firstOrNull()?.elements?.firstOrNull()?.id,
        isFullscreenMode = false,
        exportedPptxPath = null,
        statusMessage = null,
        errorMessage = null,
      )
    }
  }

  fun closeEditor() {
    flushAutoSaveNow()
    _uiState.update {
      it.copy(activeDeck = null, selectedElementId = null, isFullscreenMode = false, exportedPptxPath = null)
    }
    refreshDecks()
  }

  fun duplicateDeck(deckId: String) {
    viewModelScope.launch {
      repository.duplicateDeck(deckId)
      refreshDecks()
    }
  }

  fun deleteDeck(deckId: String) {
    viewModelScope.launch {
      repository.deleteDeck(deckId)
      if (_uiState.value.activeDeck?.id == deckId) {
        _uiState.update { it.copy(activeDeck = null, isFullscreenMode = false) }
      }
      refreshDecks()
    }
  }

  fun setDeckTitle(title: String) = updateActiveDeck { it.copy(title = title) }
  fun setDeckAuthor(author: String) = updateActiveDeck { it.copy(author = author) }
  fun setAspectRatio(ratio: PresentationAspectRatio) = updateActiveDeck { it.copy(aspectRatio = ratio) }

  fun selectSlide(index: Int) {
    val deck = _uiState.value.activeDeck ?: return
    val clamped = index.coerceIn(0, (deck.slides.size - 1).coerceAtLeast(0))
    _uiState.update {
      it.copy(
        activeSlideIndex = clamped,
        selectedElementId = deck.slides.getOrNull(clamped)?.elements?.firstOrNull()?.id,
      )
    }
  }

  fun addSlide(layout: SlideLayoutKind) {
    val deck = _uiState.value.activeDeck ?: return
    val newSlide = PresentationTemplates.createSlideFromLayout(layout, deck.templateStyle)
    val nextSlides = deck.slides + newSlide
    updateActiveDeck(
      transform = { it.copy(slides = nextSlides) },
      nextSlideIndex = nextSlides.lastIndex,
      nextSelectedId = newSlide.elements.firstOrNull()?.id,
    )
  }

  fun duplicateActiveSlide() {
    val state = _uiState.value
    val deck = state.activeDeck ?: return
    val slide = state.activeSlide ?: return
    val copied = slide.copy(
      id = UUID.randomUUID().toString(),
      title = "${slide.title} (کپی)",
      elements = slide.elements.map { it.copy(id = UUID.randomUUID().toString()) },
    )
    val list = deck.slides.toMutableList()
    val insertPos = (state.activeSlideIndex + 1).coerceIn(0, list.size)
    list.add(insertPos, copied)
    updateActiveDeck(
      transform = { it.copy(slides = list) },
      nextSlideIndex = insertPos,
      nextSelectedId = copied.elements.firstOrNull()?.id,
    )
  }

  fun moveActiveSlide(delta: Int) {
    val state = _uiState.value
    val deck = state.activeDeck ?: return
    val cur = state.activeSlideIndex
    val target = cur + delta
    if (cur !in deck.slides.indices || target !in deck.slides.indices) return
    val list = deck.slides.toMutableList()
    val slide = list.removeAt(cur)
    list.add(target, slide)
    updateActiveDeck(
      transform = { it.copy(slides = list) },
      nextSlideIndex = target,
      nextSelectedId = state.selectedElementId,
    )
  }

  fun deleteActiveSlide() {
    val state = _uiState.value
    val deck = state.activeDeck ?: return
    if (deck.slides.size <= 1) return
    val list = deck.slides.toMutableList()
    list.removeAt(state.activeSlideIndex)
    val nextIdx = state.activeSlideIndex.coerceIn(0, list.lastIndex)
    updateActiveDeck(
      transform = { it.copy(slides = list) },
      nextSlideIndex = nextIdx,
      nextSelectedId = list[nextIdx].elements.firstOrNull()?.id,
    )
  }

  fun updateActiveSlide(transform: (PresentationSlide) -> PresentationSlide) {
    val state = _uiState.value
    val deck = state.activeDeck ?: return
    val idx = state.activeSlideIndex
    if (idx !in deck.slides.indices) return
    val updatedSlides = deck.slides.mapIndexed { i, slide ->
      if (i == idx) transform(slide) else slide
    }
    updateActiveDeck { it.copy(slides = updatedSlides) }
  }

  fun selectElement(elementId: String?) {
    _uiState.update { it.copy(selectedElementId = elementId) }
  }

  fun addElement(kind: PresentationElementKind) {
    val slide = _uiState.value.activeSlide ?: return
    val nextZ = (slide.elements.maxOfOrNull { it.zOrder } ?: 0) + 1
    val created = when (kind) {
      PresentationElementKind.TEXT -> PresentationElement(
        kind = PresentationElementKind.TEXT,
        xFraction = 0.10f,
        yFraction = 0.30f,
        widthFraction = 0.80f,
        heightFraction = 0.22f,
        zOrder = nextZ,
        text = "متن جدید اسلاید",
        fontSizePt = 18f,
      )
      PresentationElementKind.IMAGE -> PresentationElement(
        kind = PresentationElementKind.IMAGE,
        xFraction = 0.16f,
        yFraction = 0.25f,
        widthFraction = 0.68f,
        heightFraction = 0.55f,
        zOrder = nextZ,
        caption = "تصویر جدید",
      )
      PresentationElementKind.TABLE -> PresentationElement(
        kind = PresentationElementKind.TABLE,
        xFraction = 0.08f,
        yFraction = 0.26f,
        widthFraction = 0.84f,
        heightFraction = 0.50f,
        zOrder = nextZ,
      )
      PresentationElementKind.CHART -> PresentationElement(
        kind = PresentationElementKind.CHART,
        xFraction = 0.10f,
        yFraction = 0.24f,
        widthFraction = 0.80f,
        heightFraction = 0.60f,
        zOrder = nextZ,
      )
      PresentationElementKind.SHAPE -> PresentationElement(
        kind = PresentationElementKind.SHAPE,
        xFraction = 0.18f,
        yFraction = 0.34f,
        widthFraction = 0.64f,
        heightFraction = 0.24f,
        zOrder = nextZ,
        text = "باکس نکته",
      )
    }
    updateActiveSlide { it.copy(elements = it.elements + created) }
    _uiState.update { it.copy(selectedElementId = created.id) }
  }

  fun importImageElementFromUri(uri: Uri) {
    viewModelScope.launch {
      when (val res = repository.importSlideImage(uri)) {
        is AppResult.Success -> {
          val selected = _uiState.value.selectedElement
          if (selected != null && selected.kind == PresentationElementKind.IMAGE) {
            updateSelectedElement { it.copy(imagePath = res.data) }
          } else {
            val slide = _uiState.value.activeSlide ?: return@launch
            val nextZ = (slide.elements.maxOfOrNull { it.zOrder } ?: 0) + 1
            val imgEl = PresentationElement(
              kind = PresentationElementKind.IMAGE,
              xFraction = 0.14f,
              yFraction = 0.22f,
              widthFraction = 0.72f,
              heightFraction = 0.58f,
              zOrder = nextZ,
              imagePath = res.data,
              caption = "تصویر اسلاید",
            )
            updateActiveSlide { it.copy(elements = it.elements + imgEl) }
            _uiState.update { it.copy(selectedElementId = imgEl.id) }
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun updateSelectedElement(transform: (PresentationElement) -> PresentationElement) {
    val targetId = _uiState.value.selectedElementId ?: return
    updateActiveSlide { slide ->
      slide.copy(
        elements = slide.elements.map { el -> if (el.id == targetId) transform(el) else el },
      )
    }
  }

  fun changeSelectedElementLayer(delta: Int) {
    val slide = _uiState.value.activeSlide ?: return
    val targetId = _uiState.value.selectedElementId ?: return
    val ordered = slide.elements.sortedBy { it.zOrder }.toMutableList()
    val idx = ordered.indexOfFirst { it.id == targetId }
    val targetIdx = idx + delta
    if (idx < 0 || targetIdx !in ordered.indices) return
    val moved = ordered.removeAt(idx)
    ordered.add(targetIdx, moved)
    val reindexed = ordered.mapIndexed { z, el -> el.copy(zOrder = z) }
    updateActiveSlide { it.copy(elements = reindexed) }
  }

  fun deleteSelectedElement() {
    val targetId = _uiState.value.selectedElementId ?: return
    updateActiveSlide { slide ->
      slide.copy(elements = slide.elements.filterNot { it.id == targetId })
    }
    val nextFirst = _uiState.value.activeSlide?.elements?.firstOrNull()?.id
    _uiState.update { it.copy(selectedElementId = nextFirst) }
  }

  fun setFullscreenMode(enabled: Boolean) {
    _uiState.update { it.copy(isFullscreenMode = enabled) }
  }

  fun exportPptx() {
    if (_uiState.value.isExporting) return
    val deck = _uiState.value.activeDeck ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true, errorMessage = null, statusMessage = null) }
      val savedDeck = repository.saveDeck(deck)
      when (val res = repository.exportDeckPptx(savedDeck)) {
        is ExportStatus.Completed -> _uiState.update {
          it.copy(
            activeDeck = savedDeck,
            isExporting = false,
            exportedPptxPath = res.outputPath,
            statusMessage = LocalizedText(
              "فایل PowerPoint (PPTX) با موفقیت تولید شد.",
              "PowerPoint (PPTX) exported successfully.",
            ),
          )
        }
        is ExportStatus.EngineScheduled -> _uiState.update {
          it.copy(isExporting = false, statusMessage = res.notice)
        }
        is ExportStatus.Failed -> _uiState.update {
          it.copy(isExporting = false, errorMessage = res.error.message)
        }
        else -> _uiState.update { it.copy(isExporting = false) }
      }
    }
  }

  fun copyExportedToUri(destinationUri: Uri) {
    val path = _uiState.value.exportedPptxPath ?: return
    viewModelScope.launch {
      when (val res = repository.copyExportedToUri(path, destinationUri)) {
        is AppResult.Success -> _uiState.update {
          it.copy(statusMessage = LocalizedText("کپی PPTX در مسیر انتخابی ذخیره شد.", "Saved PPTX copy."))
        }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun buildShareIntent(): Intent? {
    val path = _uiState.value.exportedPptxPath ?: return null
    return when (val res = repository.createShareIntent(path)) {
      is AppResult.Success -> res.data
      is AppResult.Error -> {
        _uiState.update { it.copy(errorMessage = res.error.message) }
        null
      }
      AppResult.Loading -> null
    }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  fun flushAutoSaveNow() {
    autoSaveJob?.cancel()
    val deck = _uiState.value.activeDeck ?: return
    viewModelScope.launch {
      repository.saveDeck(deck)
    }
  }

  private fun updateActiveDeck(
    nextSlideIndex: Int? = null,
    nextSelectedId: String? = _uiState.value.selectedElementId,
    transform: (PresentationDeck) -> PresentationDeck,
  ) {
    val current = _uiState.value.activeDeck ?: return
    val updated = transform(current)
    _uiState.update {
      it.copy(
        activeDeck = updated,
        activeSlideIndex = nextSlideIndex ?: it.activeSlideIndex,
        selectedElementId = nextSelectedId,
      )
    }
    autoSaveJob?.cancel()
    autoSaveJob = viewModelScope.launch {
      delay(450L)
      val saved = repository.saveDeck(updated)
      _uiState.update { s ->
        val nextDecks = listOf(saved) + s.decks.filterNot { it.id == saved.id }
        s.copy(decks = nextDecks)
      }
    }
  }

  class Factory(
    private val repository: PresentationRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      PresentationViewModel(repository) as T
  }
}

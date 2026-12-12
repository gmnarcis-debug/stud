package red.line.studentsuite.feature.documents.ui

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
import red.line.studentsuite.core.export.domain.AcademicDocumentType
import red.line.studentsuite.core.export.domain.ExportFormat
import red.line.studentsuite.core.export.domain.ExportStatus
import red.line.studentsuite.core.export.domain.PdfExportOptions
import red.line.studentsuite.core.export.domain.PdfOrientation
import red.line.studentsuite.core.export.domain.PdfPageSize
import red.line.studentsuite.feature.documents.domain.AcademicChapterDraft
import red.line.studentsuite.feature.documents.domain.AcademicDocumentTemplates
import red.line.studentsuite.feature.documents.domain.DocumentProject
import red.line.studentsuite.feature.documents.domain.DocumentSortOption
import red.line.studentsuite.feature.documents.domain.DocumentsCapabilities
import red.line.studentsuite.feature.documents.domain.DocumentsRepository

data class DocumentsUiState(
  val capabilities: DocumentsCapabilities,
  val projects: List<DocumentProject> = emptyList(),
  val searchQuery: String = "",
  val sortOption: DocumentSortOption = DocumentSortOption.RECENT,
  val isEditorOpen: Boolean = false,
  val activeProjectId: String = UUID.randomUUID().toString(),
  val documentType: AcademicDocumentType = AcademicDocumentType.RESEARCH,
  val title: String = "",
  val subtitle: String = "",
  val recipientLine: String = "",
  val studentName: String = "",
  val professorName: String = "",
  val courseName: String = "",
  val universityName: String = "",
  val academicYear: String = "",
  val abstractText: String = "",
  val includeTableOfContents: Boolean = true,
  val chapters: List<AcademicChapterDraft> = listOf(
    AcademicChapterDraft(title = "فصل اول: مقدمه و بیان مسأله", bodyText = ""),
  ),
  val referencesText: String = "",
  val footnotesText: String = "",
  val pageSize: PdfPageSize = PdfPageSize.A4,
  val orientation: PdfOrientation = PdfOrientation.PORTRAIT,
  val isSaving: Boolean = false,
  val isExporting: Boolean = false,
  val exportedFilePath: String? = null,
  val exportedFormat: ExportFormat? = null,
  val statusMessage: LocalizedText? = null,
  val errorMessage: LocalizedText? = null,
) {
  val filteredProjects: List<DocumentProject>
    get() {
      val q = searchQuery.trim()
      val filtered = if (q.isEmpty()) projects else {
        projects.filter {
          it.title.contains(q, ignoreCase = true) ||
            it.courseName.contains(q, ignoreCase = true) ||
            it.studentName.contains(q, ignoreCase = true)
        }
      }
      return when (sortOption) {
        DocumentSortOption.RECENT -> filtered.sortedByDescending { it.updatedAtMillis }
        DocumentSortOption.TITLE -> filtered.sortedBy { it.title }
        DocumentSortOption.TYPE -> filtered.sortedBy { it.documentType.ordinal }
      }
    }
}

class DocumentsViewModel(
  private val repository: DocumentsRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    DocumentsUiState(capabilities = repository.getCapabilities()),
  )
  val uiState: StateFlow<DocumentsUiState> = _uiState.asStateFlow()

  private var autoSaveJob: Job? = null

  init {
    refreshProjects()
  }

  fun refreshProjects() {
    viewModelScope.launch {
      val loaded = repository.loadProjects()
      _uiState.update { it.copy(projects = loaded) }
    }
  }

  fun onSearchQueryChanged(query: String) = _uiState.update { it.copy(searchQuery = query) }
  fun onSortOptionChanged(sort: DocumentSortOption) = _uiState.update { it.copy(sortOption = sort) }

  fun createNewFromTemplate(type: AcademicDocumentType) {
    val template = AcademicDocumentTemplates.createFromType(type)
    viewModelScope.launch {
      val saved = repository.saveProject(template)
      openProjectInEditor(saved)
      refreshProjects()
    }
  }

  fun openProject(project: DocumentProject) {
    openProjectInEditor(project)
  }

  private fun openProjectInEditor(project: DocumentProject) {
    _uiState.update {
      it.copy(
        isEditorOpen = true,
        activeProjectId = project.id,
        documentType = project.documentType,
        title = project.title,
        subtitle = project.subtitle,
        recipientLine = project.recipientLine,
        studentName = project.studentName,
        professorName = project.professorName,
        courseName = project.courseName,
        universityName = project.universityName,
        academicYear = project.academicYear,
        abstractText = project.abstractText,
        includeTableOfContents = project.includeTableOfContents,
        chapters = project.chapters.ifEmpty { listOf(AcademicChapterDraft(title = "فصل اول", bodyText = "")) },
        referencesText = project.referencesText,
        footnotesText = project.footnotesText,
        pageSize = project.pageSize,
        orientation = project.orientation,
        exportedFilePath = null,
        exportedFormat = null,
        errorMessage = null,
        statusMessage = null,
      )
    }
  }

  fun closeEditor() {
    flushAutoSaveNow()
    _uiState.update { it.copy(isEditorOpen = false, exportedFilePath = null, exportedFormat = null) }
    refreshProjects()
  }

  fun duplicateProject(projectId: String) {
    viewModelScope.launch {
      repository.duplicateProject(projectId)
      refreshProjects()
    }
  }

  fun deleteProject(projectId: String) {
    viewModelScope.launch {
      repository.deleteProject(projectId)
      if (_uiState.value.activeProjectId == projectId) {
        _uiState.update { it.copy(isEditorOpen = false) }
      }
      refreshProjects()
    }
  }

  fun importDocxUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true, errorMessage = null, statusMessage = null) }
      when (val res = repository.importDocxFromUri(uri)) {
        is AppResult.Success -> {
          refreshProjects()
          openProjectInEditor(res.data.project)
          _uiState.update {
            it.copy(isExporting = false, statusMessage = res.data.limitationNotice)
          }
        }
        is AppResult.Error -> _uiState.update {
          it.copy(isExporting = false, errorMessage = res.error.message)
        }
        AppResult.Loading -> Unit
      }
    }
  }

  fun setDocumentType(type: AcademicDocumentType) = editAndAutoSave { it.copy(documentType = type) }
  fun updateTitle(value: String) = editAndAutoSave { it.copy(title = value) }
  fun updateSubtitle(value: String) = editAndAutoSave { it.copy(subtitle = value) }
  fun updateRecipientLine(value: String) = editAndAutoSave { it.copy(recipientLine = value) }
  fun updateStudentName(value: String) = editAndAutoSave { it.copy(studentName = value) }
  fun updateProfessorName(value: String) = editAndAutoSave { it.copy(professorName = value) }
  fun updateCourseName(value: String) = editAndAutoSave { it.copy(courseName = value) }
  fun updateUniversityName(value: String) = editAndAutoSave { it.copy(universityName = value) }
  fun updateAcademicYear(value: String) = editAndAutoSave { it.copy(academicYear = value) }
  fun updateAbstractText(value: String) = editAndAutoSave { it.copy(abstractText = value) }
  fun setIncludeToc(include: Boolean) = editAndAutoSave { it.copy(includeTableOfContents = include) }
  fun updateReferencesText(value: String) = editAndAutoSave { it.copy(referencesText = value) }
  fun updateFootnotesText(value: String) = editAndAutoSave { it.copy(footnotesText = value) }
  fun setPageSize(size: PdfPageSize) = editAndAutoSave { it.copy(pageSize = size) }
  fun setOrientation(orientation: PdfOrientation) = editAndAutoSave { it.copy(orientation = orientation) }

  fun addChapter() = editAndAutoSave { state ->
    val nextIdx = state.chapters.size + 1
    state.copy(
      chapters = state.chapters + AcademicChapterDraft(title = "فصل $nextIdx", bodyText = ""),
    )
  }

  fun updateChapter(id: String, title: String, bodyText: String) = editAndAutoSave { state ->
    state.copy(
      chapters = state.chapters.map { ch ->
        if (ch.id == id) ch.copy(title = title, bodyText = bodyText) else ch
      },
    )
  }

  fun moveChapter(id: String, delta: Int) = editAndAutoSave { state ->
    val list = state.chapters.toMutableList()
    val idx = list.indexOfFirst { it.id == id }
    val target = idx + delta
    if (idx < 0 || target !in list.indices) return@editAndAutoSave state
    val item = list.removeAt(idx)
    list.add(target, item)
    state.copy(chapters = list)
  }

  fun removeChapter(id: String) = editAndAutoSave { state ->
    if (state.chapters.size <= 1) state
    else state.copy(chapters = state.chapters.filterNot { it.id == id })
  }

  private fun editAndAutoSave(transform: (DocumentsUiState) -> DocumentsUiState) {
    _uiState.update(transform)
    scheduleAutoSave()
  }

  private fun scheduleAutoSave() {
    autoSaveJob?.cancel()
    autoSaveJob = viewModelScope.launch {
      delay(450L)
      persistCurrentProject()
    }
  }

  fun flushAutoSaveNow() {
    autoSaveJob?.cancel()
    viewModelScope.launch {
      persistCurrentProject()
    }
  }

  private suspend fun persistCurrentProject(): DocumentProject {
    val state = _uiState.value
    val existingCreated = state.projects.firstOrNull { it.id == state.activeProjectId }?.createdAtMillis
      ?: System.currentTimeMillis()
    val project = DocumentProject(
      id = state.activeProjectId,
      documentType = state.documentType,
      title = state.title,
      subtitle = state.subtitle,
      recipientLine = state.recipientLine,
      studentName = state.studentName,
      professorName = state.professorName,
      courseName = state.courseName,
      universityName = state.universityName,
      academicYear = state.academicYear,
      abstractText = state.abstractText,
      includeTableOfContents = state.includeTableOfContents,
      chapters = state.chapters,
      referencesText = state.referencesText,
      footnotesText = state.footnotesText,
      pageSize = state.pageSize,
      orientation = state.orientation,
      createdAtMillis = existingCreated,
    )
    return repository.saveProject(project).also { saved ->
      _uiState.update { s ->
        val updatedList = (listOf(saved) + s.projects.filterNot { it.id == saved.id })
        s.copy(projects = updatedList)
      }
    }
  }

  fun exportDocument(format: ExportFormat) {
    if (_uiState.value.isExporting) return
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true, errorMessage = null, statusMessage = null) }
      val savedProject = persistCurrentProject()
      val domainDoc = savedProject.toAcademicResearchDocument()
      val options = PdfExportOptions(pageSize = savedProject.pageSize, orientation = savedProject.orientation)
      when (val res = repository.exportAcademicDocument(domainDoc, format, options)) {
        is ExportStatus.Completed -> _uiState.update {
          it.copy(
            isExporting = false,
            exportedFilePath = res.outputPath,
            exportedFormat = format,
            statusMessage = if (format == ExportFormat.DOCX) {
              LocalizedText("سند Word (DOCX) با موفقیت تولید شد.", "Word DOCX generated successfully.")
            } else {
              LocalizedText("سند PDF با موفقیت تولید شد.", "Academic PDF generated successfully.")
            },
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
    val path = _uiState.value.exportedFilePath ?: return
    viewModelScope.launch {
      when (val res = repository.copyExportedToUri(path, destinationUri)) {
        is AppResult.Success -> _uiState.update {
          it.copy(statusMessage = LocalizedText("کپی فایل در مسیر انتخابی ذخیره شد.", "Saved copy to chosen folder."))
        }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.error.message) }
        AppResult.Loading -> Unit
      }
    }
  }

  fun buildShareIntent(): Intent? {
    val path = _uiState.value.exportedFilePath ?: return null
    val mime = _uiState.value.exportedFormat?.mimeType ?: "application/pdf"
    return when (val res = repository.createShareIntent(path, mime)) {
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

  class Factory(
    private val repository: DocumentsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      DocumentsViewModel(repository) as T
  }
}

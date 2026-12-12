package red.line.studentsuite.feature.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.feature.settings.domain.SettingsRepository
import red.line.studentsuite.feature.settings.domain.SettingsSnapshot

data class SettingsUiState(
  val snapshot: SettingsSnapshot = SettingsSnapshot(),
)

class SettingsViewModel(
  private val repository: SettingsRepository,
) : ViewModel() {

  val uiState: StateFlow<SettingsUiState> =
    repository.observeSettings()
      .map { SettingsUiState(it) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
      )

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { repository.updateLanguage(language) }
  }

  fun setThemeMode(themeMode: ThemeMode) {
    viewModelScope.launch { repository.updateThemeMode(themeMode) }
  }

  fun setFontScale(fontScale: FontScaleOption) {
    viewModelScope.launch { repository.updateFontScale(fontScale) }
  }

  fun setFontFamily(fontFamily: FontFamilyOption) {
    viewModelScope.launch { repository.updateFontFamily(fontFamily) }
  }

  fun setNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.updateNotificationsEnabled(enabled) }
  }

  class Factory(
    private val repository: SettingsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      SettingsViewModel(repository) as T
  }
}

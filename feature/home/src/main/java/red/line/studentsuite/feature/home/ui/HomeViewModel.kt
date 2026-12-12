package red.line.studentsuite.feature.home.ui

import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.StudentTool
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.feature.home.domain.HomeDashboardSnapshot
import red.line.studentsuite.feature.home.domain.HomeRepository

data class HomeUiState(
  val isLoading: Boolean = false,
  val greeting: LocalizedText = LocalizedText("خوش آمدید", "Welcome"),
  val snapshot: HomeDashboardSnapshot = HomeDashboardSnapshot(),
  val errorMessage: LocalizedText? = null,
)

class HomeViewModel(
  private val repository: HomeRepository,
) : ViewModel() {

  private val errorState = MutableStateFlow<LocalizedText?>(null)

  val uiState: StateFlow<HomeUiState> =
    combine(
      repository.observeDashboard(),
      errorState,
    ) { snapshot, error ->
      val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
      HomeUiState(
        isLoading = false,
        greeting = repository.greetingForHour(currentHour),
        snapshot = snapshot,
        errorMessage = error,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = HomeUiState(
        isLoading = true,
        greeting = repository.greetingForHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)),
      ),
    )

  fun onToolSelected(
    tool: StudentTool,
    onNavigate: (StudentTool) -> Unit,
  ) {
    viewModelScope.launch {
      when (val result = repository.recordToolLaunch(tool)) {
        is AppResult.Error -> errorState.value = result.error.message
        else -> errorState.value = null
      }
    }
    onNavigate(tool)
  }

  fun clearRecentActivities() {
    viewModelScope.launch {
      when (val result = repository.clearRecentActivities()) {
        is AppResult.Error -> errorState.value = result.error.message
        else -> errorState.value = null
      }
    }
  }

  class Factory(
    private val repository: HomeRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      HomeViewModel(repository) as T
  }
}

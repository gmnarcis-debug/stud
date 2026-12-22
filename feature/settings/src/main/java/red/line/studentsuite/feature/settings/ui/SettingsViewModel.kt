package red.line.studentsuite.feature.settings.ui

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontFamilyOption
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.ThemeMode
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.security.domain.SubscriptionTier
import red.line.studentsuite.feature.settings.domain.SettingsRepository
import red.line.studentsuite.feature.settings.domain.SettingsSnapshot

data class SettingsUiState(
  val snapshot: SettingsSnapshot = SettingsSnapshot(),
  val isPurchaseBusy: Boolean = false,
  val purchaseMessage: LocalizedText? = null,
)

private data class PurchaseUiState(
  val busy: Boolean = false,
  val message: LocalizedText? = null,
)

class SettingsViewModel(
  private val repository: SettingsRepository,
) : ViewModel() {

  private val purchaseUi = MutableStateFlow(PurchaseUiState())

  val uiState: StateFlow<SettingsUiState> =
    combine(repository.observeSettings(), purchaseUi) { snapshot, purchase ->
      SettingsUiState(
        snapshot = snapshot,
        isPurchaseBusy = purchase.busy,
        purchaseMessage = purchase.message,
      )
    }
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

  /** Opens the Myket purchase screen for the Pro product. */
  fun buyPro(activity: Activity) {
    if (purchaseUi.value.busy) return
    purchaseUi.value = PurchaseUiState(busy = true)
    viewModelScope.launch {
      purchaseUi.value = when (val result = repository.purchasePro(activity)) {
        is AppResult.Success -> PurchaseUiState(message = PRO_ACTIVE_MESSAGE)
        is AppResult.Error -> PurchaseUiState(message = result.error.message)
        AppResult.Loading -> PurchaseUiState()
      }
    }
  }

  fun restorePurchases() {
    if (purchaseUi.value.busy) return
    purchaseUi.value = PurchaseUiState(busy = true)
    viewModelScope.launch {
      purchaseUi.value = when (val result = repository.restorePurchases()) {
        is AppResult.Success ->
          if (result.data.tier == SubscriptionTier.VIP) {
            PurchaseUiState(message = PRO_ACTIVE_MESSAGE)
          } else {
            PurchaseUiState(
              message = LocalizedText(
                fa = "خرید قبلی برای این حساب مایکت پیدا نشد",
                en = "No previous purchase was found for this Myket account",
              ),
            )
          }
        is AppResult.Error -> PurchaseUiState(message = result.error.message)
        AppResult.Loading -> PurchaseUiState()
      }
    }
  }

  fun dismissPurchaseMessage() {
    purchaseUi.update { it.copy(message = null) }
  }

  private companion object {
    val PRO_ACTIVE_MESSAGE = LocalizedText(
      fa = "نسخه Pro فعال شد. ممنون از حمایت شما!",
      en = "Pro is now active. Thank you for your support!",
    )
  }

  class Factory(
    private val repository: SettingsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      SettingsViewModel(repository) as T
  }
}

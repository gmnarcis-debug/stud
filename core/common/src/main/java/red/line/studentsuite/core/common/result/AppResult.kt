package red.line.studentsuite.core.common.result

import red.line.studentsuite.core.common.model.LocalizedText

sealed interface AppError {
  val message: LocalizedText

  data class Database(
    override val message: LocalizedText = LocalizedText(
      fa = "خطا در دسترسی به پایگاه‌داده محلی",
      en = "Local database access error",
    ),
    val cause: Throwable? = null,
  ) : AppError

  data class Storage(
    override val message: LocalizedText = LocalizedText(
      fa = "خطا در دسترسی به حافظه دستگاه",
      en = "Device storage access error",
    ),
    val cause: Throwable? = null,
  ) : AppError

  data class Validation(
    override val message: LocalizedText,
  ) : AppError

  data class Export(
    override val message: LocalizedText,
  ) : AppError

  data class Unexpected(
    override val message: LocalizedText = LocalizedText(
      fa = "خطای غیرمنتظره‌ای رخ داد",
      en = "An unexpected error occurred",
    ),
    val cause: Throwable? = null,
  ) : AppError
}

sealed interface AppResult<out T> {
  data object Loading : AppResult<Nothing>
  data class Success<T>(val data: T) : AppResult<T>
  data class Error(val error: AppError) : AppResult<Nothing>
}

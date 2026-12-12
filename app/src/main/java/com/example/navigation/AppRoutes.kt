package com.example.navigation

import kotlinx.serialization.Serializable
import red.line.studentsuite.core.common.model.StudentTool

@Serializable
sealed interface AppRoute {
  @Serializable
  data object Splash : AppRoute

  @Serializable
  data object Home : AppRoute

  @Serializable
  data object Notes : AppRoute

  @Serializable
  data object Presentation : AppRoute

  @Serializable
  data object Documents : AppRoute

  @Serializable
  data object Spreadsheet : AppRoute

  @Serializable
  data class Pdf(val initialPdfPath: String? = null) : AppRoute

  @Serializable
  data object Planner : AppRoute

  @Serializable
  data object Calculator : AppRoute

  @Serializable
  data object Study : AppRoute

  @Serializable
  data object Files : AppRoute

  @Serializable
  data object Settings : AppRoute
}

fun StudentTool.toAppRoute(): AppRoute =
  when (this) {
    StudentTool.NOTES -> AppRoute.Notes
    StudentTool.PRESENTATION -> AppRoute.Presentation
    StudentTool.DOCUMENTS -> AppRoute.Documents
    StudentTool.SPREADSHEET -> AppRoute.Spreadsheet
    StudentTool.PDF -> AppRoute.Pdf()
    StudentTool.PLANNER -> AppRoute.Planner
    StudentTool.CALCULATOR -> AppRoute.Calculator
    StudentTool.STUDY -> AppRoute.Study
    StudentTool.FILES -> AppRoute.Files
    StudentTool.SETTINGS -> AppRoute.Settings
  }

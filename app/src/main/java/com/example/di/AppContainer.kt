package com.example.di

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import red.line.studentsuite.core.common.dispatchers.AppDispatchers
import red.line.studentsuite.core.database.StudentSuiteDatabase
import red.line.studentsuite.core.database.repository.LocalActivityRepository
import red.line.studentsuite.core.database.repository.RoomLocalActivityRepository
import red.line.studentsuite.core.designsystem.R as DesignSystemR
import red.line.studentsuite.core.export.data.ExportEngineRegistry
import red.line.studentsuite.core.export.pdf.PdfFontProvider
import red.line.studentsuite.core.export.pdf.PdfTypefaces
import red.line.studentsuite.core.security.data.BazaarBillingGateway
import red.line.studentsuite.core.security.domain.BillingGateway
import red.line.studentsuite.core.storage.preferences.DataStoreUserPreferencesRepository
import red.line.studentsuite.core.storage.preferences.UserPreferencesRepository
import red.line.studentsuite.core.storage.workspace.LocalWorkspaceManager
import red.line.studentsuite.feature.calculator.data.RoomCalculatorRepository
import red.line.studentsuite.feature.calculator.domain.CalculatorRepository
import red.line.studentsuite.feature.documents.data.DefaultDocumentsRepository
import red.line.studentsuite.feature.documents.domain.DocumentsRepository
import red.line.studentsuite.feature.files.data.LocalFilesRepository
import red.line.studentsuite.feature.files.domain.FilesRepository
import red.line.studentsuite.feature.home.data.DefaultHomeRepository
import red.line.studentsuite.feature.home.domain.HomeRepository
import red.line.studentsuite.feature.notes.data.RoomNotesRepository
import red.line.studentsuite.feature.notes.domain.NotesRepository
import red.line.studentsuite.feature.pdf.data.DefaultPdfRepository
import red.line.studentsuite.feature.pdf.domain.PdfRepository
import red.line.studentsuite.feature.planner.data.RoomPlannerRepository
import red.line.studentsuite.feature.planner.domain.PlannerRepository
import red.line.studentsuite.feature.planner.domain.ReminderCategory
import red.line.studentsuite.feature.planner.domain.ReminderItem
import red.line.studentsuite.feature.planner.reminder.ReminderScheduler
import red.line.studentsuite.feature.presentation.data.DefaultPresentationRepository
import red.line.studentsuite.feature.presentation.domain.PresentationRepository
import red.line.studentsuite.feature.settings.data.DefaultSettingsRepository
import red.line.studentsuite.feature.settings.domain.SettingsRepository
import red.line.studentsuite.feature.spreadsheet.data.DefaultSpreadsheetRepository
import red.line.studentsuite.feature.spreadsheet.domain.SpreadsheetRepository
import red.line.studentsuite.feature.study.data.RoomStudyRepository
import red.line.studentsuite.feature.study.domain.StudyReminderScheduler
import red.line.studentsuite.feature.study.domain.StudyRepository

class AndroidAppPdfFontProvider : PdfFontProvider {
  override fun loadTypefaces(context: Context): PdfTypefaces {
    val vazir = runCatching {
      ResourcesCompat.getFont(context, DesignSystemR.font.vazirmatn)
    }.getOrNull() ?: Typeface.SANS_SERIF
    val jakarta = runCatching {
      ResourcesCompat.getFont(context, DesignSystemR.font.plus_jakarta_sans)
    }.getOrNull() ?: Typeface.SANS_SERIF
    val mono = runCatching {
      ResourcesCompat.getFont(context, DesignSystemR.font.jetbrains_mono)
    }.getOrNull() ?: Typeface.MONOSPACE

    return PdfTypefaces(
      regular = vazir,
      bold = Typeface.create(vazir, Typeface.BOLD),
      italic = Typeface.create(vazir, Typeface.ITALIC),
      boldItalic = Typeface.create(vazir, Typeface.BOLD_ITALIC),
      latinRegular = jakarta,
      monospace = mono,
    )
  }
}

class AppContainer(context: Context) {
  val dispatchers: AppDispatchers = AppDispatchers()
  val database: StudentSuiteDatabase = StudentSuiteDatabase.create(context)
  val preferencesRepository: UserPreferencesRepository =
    DataStoreUserPreferencesRepository(context = context, dispatchers = dispatchers)
  val workspaceManager: LocalWorkspaceManager =
    LocalWorkspaceManager(context = context, dispatchers = dispatchers)
  val billingGateway: BillingGateway = BazaarBillingGateway(context = context)
  val pdfFontProvider: PdfFontProvider = AndroidAppPdfFontProvider()
  val exportEngineRegistry: ExportEngineRegistry = ExportEngineRegistry.createProductionRegistry(
    context = context,
    workspaceManager = workspaceManager,
    fontProvider = pdfFontProvider,
    dispatchers = dispatchers,
  )
  val reminderScheduler: ReminderScheduler = ReminderScheduler(context = context)

  val activityRepository: LocalActivityRepository = RoomLocalActivityRepository(
    recentActivityDao = database.recentActivityDao(),
    workspaceContentDao = database.workspaceContentDao(),
    dispatchers = dispatchers,
  )

  val homeRepository: HomeRepository = DefaultHomeRepository(
    activityRepository = activityRepository,
    billingGateway = billingGateway,
  )
  val notesRepository: NotesRepository = RoomNotesRepository(
    notesDao = database.notesDao(),
    plannerDao = database.plannerDao(),
    workspaceManager = workspaceManager,
    exportEngineRegistry = exportEngineRegistry,
    dispatchers = dispatchers,
  )
  val presentationRepository: PresentationRepository = DefaultPresentationRepository(
    exportRegistry = exportEngineRegistry,
    workspaceManager = workspaceManager,
    dispatchers = dispatchers,
  )
  val documentsRepository: DocumentsRepository = DefaultDocumentsRepository(
    exportRegistry = exportEngineRegistry,
    workspaceManager = workspaceManager,
    context = context,
    dispatchers = dispatchers,
  )
  val spreadsheetRepository: SpreadsheetRepository = DefaultSpreadsheetRepository(
    exportRegistry = exportEngineRegistry,
    workspaceManager = workspaceManager,
    dispatchers = dispatchers,
  )
  val pdfRepository: PdfRepository = DefaultPdfRepository(
    context = context,
    workspaceManager = workspaceManager,
    exportRegistry = exportEngineRegistry,
    dispatchers = dispatchers,
  )
  val plannerRepository: PlannerRepository = RoomPlannerRepository(
    plannerDao = database.plannerDao(),
    reminderScheduler = reminderScheduler,
    dispatchers = dispatchers,
  )
  val studyReminderScheduler: StudyReminderScheduler = object : StudyReminderScheduler {
    override suspend fun scheduleStudySessionReminder(
      title: String,
      notes: String,
      triggerAtMillis: Long,
      sessionId: Long?,
    ): Long = plannerRepository.saveReminder(
      ReminderItem(
        title = title,
        notes = notes,
        category = ReminderCategory.PERSONAL,
        triggerAtMillis = triggerAtMillis,
        referenceId = sessionId,
      ),
    )
  }
  val calculatorRepository: CalculatorRepository = RoomCalculatorRepository(
    historyDao = database.calculatorHistoryDao(),
    dispatchers = dispatchers,
  )
  val studyRepository: StudyRepository = RoomStudyRepository(
    studyDao = database.studyDao(),
    plannerDao = database.plannerDao(),
    workspaceManager = workspaceManager,
    dispatchers = dispatchers,
  )
  val filesRepository: FilesRepository = LocalFilesRepository(
    context = context,
    workspaceContentDao = database.workspaceContentDao(),
    backupDao = database.backupDao(),
    preferencesRepository = preferencesRepository,
    workspaceManager = workspaceManager,
    dispatchers = dispatchers,
  )
  val settingsRepository: SettingsRepository = DefaultSettingsRepository(
    preferencesRepository = preferencesRepository,
    billingGateway = billingGateway,
  )
}

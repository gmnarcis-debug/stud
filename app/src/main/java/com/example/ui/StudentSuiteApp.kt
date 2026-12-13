package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.di.AppContainer
import com.example.navigation.AppRoute
import com.example.navigation.toAppRoute
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.StudentTool
import red.line.studentsuite.core.common.model.UserPreferences
import red.line.studentsuite.core.designsystem.theme.StudentSuiteTheme
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.calculator.ui.CalculatorScreen
import red.line.studentsuite.feature.calculator.ui.CalculatorViewModel
import red.line.studentsuite.feature.documents.ui.DocumentsScreen
import red.line.studentsuite.feature.documents.ui.DocumentsViewModel
import red.line.studentsuite.feature.files.ui.FilesScreen
import red.line.studentsuite.feature.files.ui.FilesViewModel
import red.line.studentsuite.feature.home.ui.HomeScreen
import red.line.studentsuite.feature.home.ui.HomeViewModel
import red.line.studentsuite.feature.notes.ui.NotesScreen
import red.line.studentsuite.feature.notes.ui.NotesViewModel
import red.line.studentsuite.feature.pdf.ui.PdfScreen
import red.line.studentsuite.feature.pdf.ui.PdfViewModel
import red.line.studentsuite.feature.planner.ui.PlannerScreen
import red.line.studentsuite.feature.planner.ui.PlannerViewModel
import red.line.studentsuite.feature.presentation.ui.PresentationScreen
import red.line.studentsuite.feature.presentation.ui.PresentationViewModel
import red.line.studentsuite.feature.settings.ui.SettingsScreen
import red.line.studentsuite.feature.settings.ui.SettingsViewModel
import red.line.studentsuite.feature.spreadsheet.ui.SpreadsheetScreen
import red.line.studentsuite.feature.spreadsheet.ui.SpreadsheetViewModel
import red.line.studentsuite.feature.study.ui.StudyScreen
import red.line.studentsuite.feature.study.ui.StudyViewModel

private data class TopNavItem(
  val route: AppRoute,
  val label: LocalizedText,
  val icon: ImageVector,
  val testTag: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentSuiteApp(
  appContainer: AppContainer,
  onExitApp: () -> Unit,
  splashDurationMillis: Long = 3_000L,
  currentTimeProvider: () -> Long = { System.currentTimeMillis() },
) {
  val userPreferences by appContainer.preferencesRepository.preferencesFlow
    .collectAsStateWithLifecycle(initialValue = UserPreferences())

  StudentSuiteTheme(userPreferences = userPreferences) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    val topLevelItems = remember {
      listOf(
        TopNavItem(
          route = AppRoute.Home,
          label = LocalizedText("خانه", "Home"),
          icon = Icons.Rounded.Home,
          testTag = "nav_home",
        ),
        TopNavItem(
          route = AppRoute.Notes,
          label = LocalizedText("جزوه", "Notes"),
          icon = Icons.Rounded.AutoStories,
          testTag = "nav_notes",
        ),
        TopNavItem(
          route = AppRoute.Planner,
          label = LocalizedText("برنامه", "Planner"),
          icon = Icons.Rounded.CalendarMonth,
          testTag = "nav_planner",
        ),
        TopNavItem(
          route = AppRoute.Files,
          label = LocalizedText("فایل‌ها", "Files"),
          icon = Icons.Rounded.FolderCopy,
          testTag = "nav_files",
        ),
        TopNavItem(
          route = AppRoute.Settings,
          label = LocalizedText("تنظیمات", "Settings"),
          icon = Icons.Rounded.Settings,
          testTag = "nav_settings",
        ),
      )
    }

    val isSplash = currentDestination?.hasRoute<AppRoute.Splash>() == true
    val isTopLevel = topLevelItems.any { item ->
      currentDestination?.hasRoute(item.route::class) == true
    }
    val isHome = currentDestination?.hasRoute<AppRoute.Home>() == true

    val exitPromptText = localized(
      LocalizedText(
        fa = "برای خروج دوباره دکمه بازگشت را بزنید",
        en = "Press back again to exit",
      ),
    )

    if (isHome) {
      BackHandler {
        val now = currentTimeProvider()
        if (now - lastBackPressTime <= 2_000L) {
          onExitApp()
        } else {
          lastBackPressTime = now
          coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
              message = exitPromptText,
              duration = SnackbarDuration.Short,
            )
          }
        }
      }
    } else if (isTopLevel) {
      BackHandler {
        navController.navigate(AppRoute.Home) {
          popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
          }
          launchSingleTop = true
          restoreState = true
        }
      }
    }

    val currentTitle = when {
      currentDestination?.hasRoute<AppRoute.Notes>() == true -> LocalizedText("دفترچه و جزوه‌نویسی", "Notes")
      currentDestination?.hasRoute<AppRoute.Presentation>() == true -> LocalizedText("پاورپوینت‌ساز", "Presentations")
      currentDestination?.hasRoute<AppRoute.Documents>() == true -> LocalizedText("تحقیق و مقاله", "Research & Papers")
      currentDestination?.hasRoute<AppRoute.Spreadsheet>() == true -> LocalizedText("اکسل و کاربرگ", "Spreadsheets")
      currentDestination?.hasRoute<AppRoute.Pdf>() == true -> LocalizedText("ابزارهای PDF", "PDF Toolkit")
      currentDestination?.hasRoute<AppRoute.Planner>() == true -> LocalizedText("مدیریت دانشگاه", "Planner")
      currentDestination?.hasRoute<AppRoute.Calculator>() == true -> LocalizedText("ماشین‌حساب علمی", "Scientific Calc")
      currentDestination?.hasRoute<AppRoute.Study>() == true -> LocalizedText("ابزارهای آموزشی", "Study Tools")
      currentDestination?.hasRoute<AppRoute.Files>() == true -> LocalizedText("مدیریت فایل", "Files")
      currentDestination?.hasRoute<AppRoute.Settings>() == true -> LocalizedText("تنظیمات", "Settings")
      else -> LocalizedText("دستیار جامع دانشجو", "Student Suite")
    }

    if (isSplash) {
      SplashScreen(
        splashDurationMillis = splashDurationMillis,
        onSplashFinished = {
          navController.navigate(AppRoute.Home) {
            popUpTo(AppRoute.Splash) { inclusive = true }
            launchSingleTop = true
          }
        },
      )
    } else {
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
          modifier = Modifier.fillMaxSize(),
          contentWindowInsets = WindowInsets.safeDrawing,
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          topBar = {
            CenterAlignedTopAppBar(
              title = {
                Text(
                  text = localized(currentTitle),
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                )
              },
              navigationIcon = {
                if (!isTopLevel) {
                  IconButton(
                    onClick = { navController.popBackStack() },
                    modifier = Modifier.testTag("top_bar_back_button"),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                      contentDescription = localized(LocalizedText("بازگشت", "Back")),
                    )
                  }
                }
              },
            )
          },
          bottomBar = {
            if (!useNavigationRail && isTopLevel) {
              NavigationBar(modifier = Modifier.testTag("bottom_navigation_bar")) {
                topLevelItems.forEach { item ->
                  val selected = currentDestination?.hasRoute(item.route::class) == true
                  NavigationBarItem(
                    selected = selected,
                    onClick = {
                      navController.navigate(item.route) {
                        popUpTo(AppRoute.Home) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                      }
                    },
                    icon = {
                      Icon(
                        imageVector = item.icon,
                        contentDescription = localized(item.label),
                      )
                    },
                    label = { Text(localized(item.label)) },
                    modifier = Modifier.testTag(item.testTag),
                  )
                }
              }
            }
          },
        ) { innerPadding ->
          Row(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding),
          ) {
            if (useNavigationRail && isTopLevel) {
              NavigationRail(modifier = Modifier.testTag("side_navigation_rail")) {
                topLevelItems.forEach { item ->
                  val selected = currentDestination?.hasRoute(item.route::class) == true
                  NavigationRailItem(
                    selected = selected,
                    onClick = {
                      navController.navigate(item.route) {
                        popUpTo(AppRoute.Home) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                      }
                    },
                    icon = {
                      Icon(
                        imageVector = item.icon,
                        contentDescription = localized(item.label),
                      )
                    },
                    label = { Text(localized(item.label)) },
                    modifier = Modifier.testTag(item.testTag),
                  )
                }
              }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
              NavHost(
                navController = navController,
                startDestination = AppRoute.Splash,
                modifier = Modifier.fillMaxSize(),
              ) {
                composable<AppRoute.Splash> {
                  SplashScreen(
                    splashDurationMillis = splashDurationMillis,
                    onSplashFinished = {
                      navController.navigate(AppRoute.Home) {
                        popUpTo(AppRoute.Splash) { inclusive = true }
                        launchSingleTop = true
                      }
                    },
                  )
                }

                composable<AppRoute.Home> {
                  val vm: HomeViewModel = viewModel(
                    factory = HomeViewModel.Factory(appContainer.homeRepository),
                  )
                  val uiState by vm.uiState.collectAsStateWithLifecycle()
                  HomeScreen(
                    uiState = uiState,
                    heroBannerPainter = painterResource(id = R.drawable.img_dashboard_banner_1796905435043),
                    onToolClick = { tool ->
                      vm.onToolSelected(tool) { targetTool ->
                        val targetRoute = targetTool.toAppRoute()
                        navController.navigate(targetRoute) {
                          launchSingleTop = true
                        }
                      }
                    },
                    onClearActivities = vm::clearRecentActivities,
                  )
                }

                composable<AppRoute.Notes> {
                  val vm: NotesViewModel = viewModel(
                    factory = NotesViewModel.Factory(appContainer.notesRepository),
                  )
                  val uiState by vm.uiState.collectAsStateWithLifecycle()
                  NotesScreen(
                    uiState = uiState,
                    onSetFolderFilter = vm::setFolderFilter,
                    onSetSortOption = vm::setSortOption,
                    onSetCourseFilter = vm::setCourseFilter,
                    onSearchQueryChanged = vm::onSearchQueryChanged,
                    onOpenNotebook = vm::openNotebook,
                    onCloseEditor = vm::closeNotebookEditor,
                    onFlushAutoSave = vm::flushAutoSaveNow,
                    onSaveNotebook = vm::saveNotebook,
                    onSetArchived = vm::setNotebookArchived,
                    onSoftDelete = vm::softDeleteNotebook,
                    onRestore = vm::restoreNotebook,
                    onPermanentDelete = vm::permanentlyDeleteNotebook,
                    onMoveNotebook = vm::moveNotebook,
                    onImportCoverUri = vm::importCoverImageFromUri,
                    onSelectPage = vm::selectPage,
                    onCreatePage = vm::createPage,
                    onRenamePage = vm::renamePage,
                    onDeletePage = vm::deletePage,
                    onMovePage = vm::movePage,
                    onSelectBlock = vm::selectBlock,
                    onUpdateBlocks = vm::updateBlocks,
                    onUpdateSelectedTextBlock = vm::updateSelectedTextBlock,
                    onAppendText = vm::appendTextBlock,
                    onAppendTable = vm::appendTableBlock,
                    onAppendFormula = vm::appendFormulaBlock,
                    onAppendCallout = vm::appendCalloutBlock,
                    onAppendDatePageStamp = vm::appendDatePageStamp,
                    onInsertImageUri = vm::insertImageFromUri,
                    onMoveBlock = vm::moveBlock,
                    onDeleteBlock = vm::deleteBlock,
                    onEditorSearchChanged = vm::onEditorSearchChanged,
                    onPrepareSharePlainText = vm::preparePlainTextShare,
                    onConsumePendingShare = vm::consumePendingShare,
                    onRequestExport = vm::requestExport,
                    onCopyExportToUri = vm::copyExportedPdfToUri,
                    onBuildExportShareIntent = vm::buildExportShareIntent,
                    onOpenPdfInViewer = { pdfPath ->
                      navController.navigate(AppRoute.Pdf(initialPdfPath = pdfPath)) {
                        launchSingleTop = true
                      }
                    },
                    onDismissExportNotice = vm::dismissExportNotice,
                  )
                }

                composable<AppRoute.Presentation> {
                  ProGate(
                    billingGateway = appContainer.billingGateway,
                    toolTitle = StudentTool.PRESENTATION.title,
                  ) {
                    val vm: PresentationViewModel = viewModel(
                      factory = PresentationViewModel.Factory(appContainer.presentationRepository),
                    )
                    val uiState by vm.uiState.collectAsStateWithLifecycle()
                    PresentationScreen(uiState = uiState, viewModel = vm)
                  }
                }

                composable<AppRoute.Documents> {
                  ProGate(
                    billingGateway = appContainer.billingGateway,
                    toolTitle = StudentTool.DOCUMENTS.title,
                  ) {
                    val vm: DocumentsViewModel = viewModel(
                      factory = DocumentsViewModel.Factory(appContainer.documentsRepository),
                    )
                    val uiState by vm.uiState.collectAsStateWithLifecycle()
                    DocumentsScreen(
                      uiState = uiState,
                      viewModel = vm,
                      onOpenPdfInViewer = { pdfPath ->
                        navController.navigate(AppRoute.Pdf(initialPdfPath = pdfPath)) {
                          launchSingleTop = true
                        }
                      },
                    )
                  }
                }

                composable<AppRoute.Spreadsheet> {
                  val vm: SpreadsheetViewModel = viewModel(
                    factory = SpreadsheetViewModel.Factory(appContainer.spreadsheetRepository),
                  )
                  val uiState by vm.uiState.collectAsStateWithLifecycle()
                  SpreadsheetScreen(uiState = uiState, viewModel = vm)
                }

                composable<AppRoute.Pdf> { backStackEntry ->
                  ProGate(
                    billingGateway = appContainer.billingGateway,
                    toolTitle = StudentTool.PDF.title,
                  ) {
                    val args = backStackEntry.toRoute<AppRoute.Pdf>()
                    val vm: PdfViewModel = viewModel(
                      factory = PdfViewModel.Factory(appContainer.pdfRepository),
                    )
                    LaunchedEffect(args.initialPdfPath) {
                      val path = args.initialPdfPath
                      if (!path.isNullOrBlank()) {
                        vm.openPdfFilePath(path)
                      }
                    }
                    val context = LocalContext.current
                    val uiState by vm.uiState.collectAsStateWithLifecycle()
                    PdfScreen(
                      uiState = uiState,
                      onSelectTab = vm::selectTab,
                      onImportPdfUri = vm::importPdfFromUri,
                      onOpenPdfInViewer = vm::openPdfInViewer,
                      onGoToViewerPage = vm::goToViewerPage,
                      onViewerZoom = vm::changeViewerZoom,
                      onViewerRotate = vm::rotateViewerClockwise,
                      onToggleFullscreen = vm::setFullscreen,
                      onSelectOperation = vm::selectOperation,
                      onSelectTargetPdfForOps = vm::selectTargetPdfForOps,
                      onAddToMergeQueue = vm::addToMergeQueue,
                      onMoveMergeItem = vm::moveInMergeQueue,
                      onRemoveMergeItem = vm::removeFromMergeQueue,
                      onExecuteMerge = vm::executeMerge,
                      onExecuteSplitRange = vm::executeSplitRange,
                      onExecuteExtractPages = vm::executeExtractPages,
                      onExecuteDeletePages = vm::executeDeletePages,
                      onExecuteReorderPages = vm::executeReorderPages,
                      onExecuteRotatePages = vm::executeRotatePages,
                      onImportImagesForPdf = vm::importImagesForPdf,
                      onClearSelectedImagesForPdf = vm::clearSelectedImagesForPdf,
                      onExecuteImagesToPdf = vm::executeImagesToPdf,
                      onSetCompressionPreset = vm::setCompressionPreset,
                      onSetCompressRasterFallback = vm::setCompressRasterFallback,
                      onExecuteCompress = vm::executeCompress,
                      onCapturedScanFile = vm::addScannedImageFile,
                      onImportScanImages = vm::importScanImagesFromUris,
                      onSelectScanDraft = vm::selectScanDraft,
                      onRemoveScanDraft = vm::removeScanDraft,
                      onUpdateScanCorner = vm::updateActiveScanCorner,
                      onUpdateScanBrightnessContrast = { b, c ->
                        vm.updateActiveScanDraft { it.copy(brightnessDelta = b, contrastScale = c) }
                      },
                      onSetScanFilterMode = vm::setScanFilterMode,
                      onRotateActiveScan90 = vm::rotateActiveScan90,
                      onReprocessActiveScan = vm::reprocessActiveScan,
                      onCompileScansToPdf = vm::compileScansToPdf,
                      onSaveOutputToSaf = vm::exportPdfToSafUri,
                      onCreateShareIntent = vm::createShareIntent,
                      onCreateOpenExternalIntent = vm::createOpenExternalIntent,
                      onPrintPdf = { path -> vm.printPdf(context, path) },
                      onDismissNotice = vm::dismissNotice,
                    )
                  }
                }

                composable<AppRoute.Planner> {
                  val vm: PlannerViewModel = viewModel(
                    factory = PlannerViewModel.Factory(
                      repository = appContainer.plannerRepository,
                      platformStatusProvider = appContainer.reminderScheduler::getPlatformStatus,
                    ),
                  )
                  val uiState by vm.uiState.collectAsStateWithLifecycle()
                  PlannerScreen(
                    uiState = uiState,
                    onSelectTab = vm::selectTab,
                    onSelectSemester = vm::selectSemester,
                    onSaveSemester = vm::saveSemester,
                    onSetActiveSemester = vm::setActiveSemester,
                    onDeleteSemester = vm::deleteSemester,
                    onSaveCourse = vm::saveCourse,
                    onDeleteCourse = vm::deleteCourse,
                    onSetGradeScale = vm::setGradeScale,
                    onSetFailedPolicy = vm::setFailedPolicy,
                    onSetPrecision = vm::setDecimalPrecision,
                    onAddHypothetical = vm::addHypotheticalCourse,
                    onRemoveHypothetical = vm::removeHypotheticalCourse,
                    onTargetGpaChanged = vm::onTargetGpaInputChanged,
                    onRemainingCreditsChanged = vm::onRemainingCreditsInputChanged,
                    onSelectScheduleDay = vm::selectScheduleDay,
                    onToggleFullWeekSchedule = vm::setShowFullWeekSchedule,
                    onPreviewScheduleConflicts = { candidate ->
                      vm.previewScheduleConflicts(candidate, uiState.snapshot.schedules)
                    },
                    onSaveSchedule = vm::saveSchedule,
                    onDeleteSchedule = vm::deleteSchedule,
                    onSetTaskFilter = vm::setTaskFilter,
                    onSetTaskSortOrder = vm::setTaskSortOrder,
                    onSaveTask = vm::saveTask,
                    onToggleTaskCompleted = vm::toggleTaskCompleted,
                    onDeleteTask = vm::deleteTask,
                    onSetCalendarMode = vm::setCalendarMode,
                    onNavigateCalendarMonth = vm::navigateCalendarMonth,
                    onSelectCalendarDate = vm::selectCalendarDate,
                    onSaveExam = vm::saveExam,
                    onDeleteExam = vm::deleteExam,
                    onSaveReminder = vm::saveReminder,
                    onToggleReminderEnabled = vm::toggleReminderEnabled,
                    onDeleteReminder = vm::deleteReminder,
                    onRefreshReminderPlatformStatus = vm::refreshPlatformStatus,
                  )
                }

                composable<AppRoute.Calculator> {
                  val vm: CalculatorViewModel = viewModel(
                    factory = CalculatorViewModel.Factory(appContainer.calculatorRepository),
                  )
                  val uiState by vm.uiState.collectAsStateWithLifecycle()
                  CalculatorScreen(
                    uiState = uiState,
                    onSelectTab = vm::selectTab,
                    onAppend = vm::appendToken,
                    onExpressionChanged = vm::onExpressionChanged,
                    onToggleSign = vm::toggleSign,
                    onBackspace = vm::backspace,
                    onClearAll = vm::clearAll,
                    onEvaluate = vm::evaluate,
                    onToggleScientific = vm::toggleScientificMode,
                    onToggleAngleUnit = vm::toggleAngleUnit,
                    onToggleInverseTrig = vm::toggleInverseTrig,
                    onShowHistory = vm::setHistoryVisible,
                    onReuseHistory = vm::reuseHistoryEntry,
                    onDeleteHistoryItem = vm::deleteHistoryEntry,
                    onClearHistory = vm::clearHistory,
                    onStatsInputChanged = vm::onStatsInputChanged,
                    onAnalyzeStats = vm::analyzeStatistics,
                    onLoadSampleStats = vm::loadSampleStatistics,
                    onSelectUnitCategory = vm::selectUnitCategory,
                    onSelectDataBase = vm::selectDataBase,
                    onSelectFromUnit = vm::selectFromUnit,
                    onSelectToUnit = vm::selectToUnit,
                    onSwapUnits = vm::swapUnits,
                    onUnitInputChanged = vm::onUnitInputChanged,
                  )
                }

                composable<AppRoute.Study> {
                  val vm: StudyViewModel = viewModel(
                    factory = StudyViewModel.Factory(
                      repository = appContainer.studyRepository,
                      preferencesRepository = appContainer.preferencesRepository,
                      reminderScheduler = appContainer.studyReminderScheduler,
                    ),
                  )
                  val uiState by vm.uiState.collectAsStateWithLifecycle()
                  StudyScreen(
                    uiState = uiState,
                    onSelectTab = vm::selectTab,
                    onSelectDeck = vm::selectDeck,
                    onSaveDeck = vm::saveDeck,
                    onSetDeckSchedulerEnabled = vm::setDeckSchedulerEnabled,
                    onDeleteDeck = vm::deleteDeck,
                    onSetCardFilter = vm::setCardFilter,
                    onSaveCard = vm::saveFlashcard,
                    onToggleCardFlags = vm::toggleCardFlags,
                    onDeleteCard = vm::deleteFlashcard,
                    onImportCardImageUri = vm::importCardImageFromUri,
                    onStartReview = vm::startDeckReview,
                    onStopReview = vm::stopDeckReview,
                    onFlipCard = vm::flipCard,
                    onNavigateReview = vm::navigateReviewCard,
                    onRateCard = vm::rateCurrentCard,
                    onUpdateSpacedConfig = vm::updateSpacedRepetitionConfig,
                    onSaveQuestion = vm::saveQuestion,
                    onDeleteQuestion = vm::deleteQuestion,
                    onStartQuiz = vm::startQuiz,
                    onSelectQuizAnswer = vm::selectQuizAnswer,
                    onNavigateQuizQuestion = vm::navigateQuizQuestion,
                    onSubmitQuiz = vm::submitActiveQuiz,
                    onViewAttempt = vm::viewQuizAttempt,
                    onSelfGradeEssay = vm::selfGradeEssayQuestion,
                    onDeleteAttempt = vm::deleteQuizAttempt,
                    onCloseQuizOrResult = vm::closeQuizResultOrRunner,
                    onUpdateTimerConfig = vm::updateTimerConfig,
                    onSwitchTimerPhase = vm::switchTimerPhase,
                    onToggleTimer = vm::toggleStudyTimer,
                    onResetTimer = vm::resetStudyTimer,
                    onCompleteAndLogTimer = vm::completeAndLogCurrentTimerSession,
                    onSaveSession = vm::saveStudySession,
                    onDeleteSession = vm::deleteStudySession,
                    onUpdateDailyGoal = vm::updateDailyStudyGoal,
                    onScheduleSessionReminder = vm::scheduleSessionReminder,
                    onDismissNotice = vm::dismissNotice,
                  )
                }

                composable<AppRoute.Files> {
                  val vm: FilesViewModel = viewModel(
                    factory = FilesViewModel.Factory(appContainer.filesRepository),
                  )
                  val uiState by vm.uiState.collectAsStateWithLifecycle()
                  FilesScreen(
                    uiState = uiState,
                    viewModel = vm,
                    onOpenPdfInViewer = { pdfPath ->
                      navController.navigate(AppRoute.Pdf(initialPdfPath = pdfPath)) {
                        launchSingleTop = true
                      }
                    },
                  )
                }

                composable<AppRoute.Settings> {
                  val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(appContainer.settingsRepository),
                  )
                  val uiState by vm.uiState.collectAsStateWithLifecycle()
                  SettingsScreen(
                    uiState = uiState,
                    onLanguageSelected = vm::setLanguage,
                    onThemeSelected = vm::setThemeMode,
                    onFontScaleSelected = vm::setFontScale,
                    onFontFamilySelected = vm::setFontFamily,
                    onNotificationsToggled = vm::setNotificationsEnabled,
                    onBuyProClicked = vm::buyPro,
                    onPurchaseResult = vm::onPurchaseResult,
                    onRestoreClicked = vm::restorePurchases,
                    onDismissPurchaseMessage = vm::dismissPurchaseMessage,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

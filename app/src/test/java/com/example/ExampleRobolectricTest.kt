package com.example

import android.content.Context
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.di.AppContainer
import com.example.ui.StudentSuiteApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `app metadata and name match Student Suite`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("red.line.studentsuite", context.packageName)
    assertEquals("Student Suite", context.getString(R.string.app_name))
  }

  @Test
  fun `splash transitions to home tool navigation and language switch work`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = AppContainer(context)
    var exited = false

    composeTestRule.setContent {
      StudentSuiteApp(
        appContainer = container,
        onExitApp = { exited = true },
        splashDurationMillis = 50L,
      )
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runCatching {
        composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()
        true
      }.getOrDefault(false)
    }

    composeTestRule.onNodeWithTag("home_lazy_column")
      .performScrollToNode(hasTestTag("tool_tile_presentation"))
    composeTestRule.onNodeWithTag("tool_tile_presentation")
      .assertIsDisplayed()
      .performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("presentation_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_notes").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notes_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_settings").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lang_english_chip").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runCatching {
        composeTestRule.onNodeWithText("App Settings").assertIsDisplayed()
        true
      }.getOrDefault(false)
    }
    assertFalse(exited)
  }

  @Test
  fun `two step back press on home requires second press to exit`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = AppContainer(context)
    var exited = false
    var currentTime = 10_000L
    lateinit var backDispatcher: androidx.activity.OnBackPressedDispatcher

    composeTestRule.setContent {
      backDispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
      StudentSuiteApp(
        appContainer = container,
        onExitApp = { exited = true },
        splashDurationMillis = 50L,
        currentTimeProvider = { currentTime },
      )
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runCatching {
        composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()
        true
      }.getOrDefault(false)
    }

    composeTestRule.runOnUiThread {
      backDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
    assertFalse(exited)

    currentTime += 1_000L
    composeTestRule.runOnUiThread {
      backDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
    assertTrue(exited)
  }

  @Test
  fun `calculator and planner screens work end to end from home navigation`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = AppContainer(context)

    composeTestRule.setContent {
      StudentSuiteApp(
        appContainer = container,
        onExitApp = {},
        splashDurationMillis = 50L,
      )
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runCatching {
        composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()
        true
      }.getOrDefault(false)
    }

    // Open Calculator from Home quick tile
    composeTestRule.onNodeWithTag("home_lazy_column")
      .performScrollToNode(hasTestTag("tool_tile_calculator"))
    composeTestRule.onNodeWithTag("tool_tile_calculator").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("calculator_screen").assertIsDisplayed()

    // Evaluate 2 + 3 * 4 = 14 via keypad
    composeTestRule.onNodeWithTag("calc_btn_2").performClick()
    composeTestRule.onNodeWithTag("calc_btn_+").performClick()
    composeTestRule.onNodeWithTag("calc_btn_3").performClick()
    composeTestRule.onNodeWithTag("calc_btn_×").performClick()
    composeTestRule.onNodeWithTag("calc_btn_4").performClick()
    composeTestRule.onNodeWithTag("calc_btn_equals").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("calc_result_text").assertIsDisplayed()
    composeTestRule.onNodeWithText("14").assertIsDisplayed()

    // Switch to Statistics & Converter tabs
    composeTestRule.onNodeWithTag("calc_tab_STATISTICS").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("stats_input_field").assertIsDisplayed()

    composeTestRule.onNodeWithTag("calc_tab_CONVERTER").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("unit_input_field").assertIsDisplayed()

    // Navigate to Planner via bottom navigation
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_planner").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("planner_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("gpa_summary_card").assertIsDisplayed()

    // Verify Exam Calendar tab
    composeTestRule.onNodeWithTag("planner_tab_EXAMS").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("exam_calendar_card").assertIsDisplayed()

    // Navigate to Notes via bottom bar and verify notebook creation UI
    composeTestRule.onNodeWithTag("nav_notes").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notes_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("create_notebook_button").assertIsDisplayed()

    // Navigate back Home and open Study tool -> switch across all 3 tabs
    composeTestRule.onNodeWithTag("nav_home").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_lazy_column")
      .performScrollToNode(hasTestTag("tool_tile_study"))
    composeTestRule.onNodeWithTag("tool_tile_study").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("study_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("add_deck_button").assertIsDisplayed()

    composeTestRule.onNodeWithTag("study_tab_QUIZZES").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("add_question_button").assertIsDisplayed()

    composeTestRule.onNodeWithTag("study_tab_PLANNER_STATS").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("study_timer_display").assertIsDisplayed()

    // Phase 4: Navigate to PDF Toolkit & Scanner -> switch tabs
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_lazy_column")
      .performScrollToNode(hasTestTag("tool_tile_pdf"))
    composeTestRule.onNodeWithTag("tool_tile_pdf").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pdf_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pdf_tab_OPERATIONS").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pdf_tab_SCANNER").performClick()
    composeTestRule.waitForIdle()

    // Phase 4: Navigate to Files & Backup Manager
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_files").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("files_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("files_tab_backup").performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `phase 5 office modules open templates and enter editors cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = AppContainer(context)

    composeTestRule.setContent {
      StudentSuiteApp(
        appContainer = container,
        onExitApp = {},
        splashDurationMillis = 50L,
      )
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runCatching {
        composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()
        true
      }.getOrDefault(false)
    }

    // 1. Documents -> New Document -> Research template -> Editor
    composeTestRule.onNodeWithTag("home_lazy_column")
      .performScrollToNode(hasTestTag("tool_tile_documents"))
    composeTestRule.onNodeWithTag("tool_tile_documents").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("documents_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("docs_new_document_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("docs_template_research").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runCatching {
        composeTestRule.onNodeWithTag("documents_editor_screen").assertIsDisplayed()
        true
      }.getOrDefault(false)
    }

    // 2. Back Home -> Presentation -> New Deck -> Academic template -> Editor
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_lazy_column")
      .performScrollToNode(hasTestTag("tool_tile_presentation"))
    composeTestRule.onNodeWithTag("tool_tile_presentation").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("presentation_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pres_new_deck_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pres_template_academic").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runCatching {
        composeTestRule.onNodeWithTag("presentation_editor_screen").assertIsDisplayed()
        true
      }.getOrDefault(false)
    }

    // 3. Back Home -> Spreadsheet -> New Workbook -> Gradebook -> Editor
    composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_lazy_column")
      .performScrollToNode(hasTestTag("tool_tile_spreadsheet"))
    composeTestRule.onNodeWithTag("tool_tile_spreadsheet").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("spreadsheet_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sheet_new_workbook_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("sheet_template_gradebook").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runCatching {
        composeTestRule.onNodeWithTag("spreadsheet_editor_screen").assertIsDisplayed()
        true
      }.getOrDefault(false)
    }
    composeTestRule.onNodeWithTag("sheet_formula_input").assertIsDisplayed()
  }
}

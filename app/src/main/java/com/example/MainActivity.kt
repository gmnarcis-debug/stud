package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.StudentSuiteApp

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val appContainer = (application as StudentSuiteApplication).appContainer
    setContent {
      StudentSuiteApp(
        appContainer = appContainer,
        onExitApp = { finish() },
      )
    }
  }
}

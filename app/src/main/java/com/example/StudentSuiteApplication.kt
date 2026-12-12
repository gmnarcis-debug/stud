package com.example

import android.app.Application
import com.example.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StudentSuiteApplication : Application() {
  lateinit var appContainer: AppContainer
    private set

  private val applicationScope = CoroutineScope(SupervisorJob())

  override fun onCreate() {
    super.onCreate()
    appContainer = AppContainer(this)
    applicationScope.launch(appContainer.dispatchers.io) {
      appContainer.workspaceManager.initializeWorkspace()
    }
    // Re-check the Pro purchase with Cafe Bazaar (keeps the cached state if Bazaar is unavailable)
    applicationScope.launch(appContainer.dispatchers.io) {
      runCatching { appContainer.billingGateway.refreshEntitlements() }
    }
  }
}

package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.result.AppResult
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.core.security.domain.BillingGateway
import red.line.studentsuite.core.security.domain.SubscriptionTier

/**
 * Shows [content] only for users who bought the one-time Pro version.
 * Everyone else sees the purchase screen. Used for: Presentations, Research & Papers, PDF Toolkit.
 */
@Composable
fun ProGate(
  billingGateway: BillingGateway,
  toolTitle: LocalizedText,
  content: @Composable () -> Unit,
) {
  val entitlement by billingGateway.entitlementState.collectAsStateWithLifecycle()
  if (entitlement.tier == SubscriptionTier.VIP) {
    content()
  } else {
    ProPaywall(billingGateway = billingGateway, toolTitle = toolTitle)
  }
}

@Composable
private fun ProPaywall(
  billingGateway: BillingGateway,
  toolTitle: LocalizedText,
) {
  val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf(false) }
  var message by remember { mutableStateOf<LocalizedText?>(null) }

  val purchaseLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    scope.launch {
      busy = true
      val outcome = billingGateway.completePurchase(result.resultCode, result.data)
      busy = false
      message = (outcome as? AppResult.Error)?.error?.message
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(24.dp)
      .testTag("pro_paywall"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Rounded.Lock,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(56.dp),
    )
    Spacer(Modifier.height(16.dp))
    Text(
      text = localized(toolTitle),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(8.dp))
    Text(
      text = localized(
        LocalizedText(
          "این بخش مخصوص نسخه Pro است. با یک‌بار پرداخت (بدون اشتراک ماهانه) پاورپوینت‌ساز، تحقیق و مقاله و ابزارهای PDF برای همیشه فعال می‌شوند. سایر بخش‌های برنامه رایگان هستند.",
          "This section is part of Pro. One payment (no subscription) unlocks Presentations, Research & Papers and the PDF Toolkit for good. All other tools stay free.",
        ),
      ),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(24.dp))
    Button(
      onClick = {
        scope.launch {
          busy = true
          message = null
          when (val request = billingGateway.createPurchaseRequest()) {
            is AppResult.Success -> {
              val sender = request.data
              busy = false
              // null = already owned and restored: the gate opens by itself
              if (sender != null) {
                purchaseLauncher.launch(IntentSenderRequest.Builder(sender).build())
              }
            }
            is AppResult.Error -> {
              busy = false
              message = request.error.message
            }
            AppResult.Loading -> busy = false
          }
        }
      },
      enabled = !busy,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("paywall_buy_button"),
    ) {
      if (busy) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
      }
      Text(localized(LocalizedText("خرید نسخه Pro", "Buy Pro")))
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
      onClick = {
        scope.launch {
          busy = true
          message = null
          val outcome = billingGateway.refreshEntitlements()
          busy = false
          val owned = (outcome as? AppResult.Success)?.data?.tier == SubscriptionTier.VIP
          message = when {
            owned -> null
            outcome is AppResult.Error -> outcome.error.message
            else -> LocalizedText(
              "خرید قبلی برای این حساب کافه‌بازار پیدا نشد",
              "No previous purchase was found for this Cafe Bazaar account",
            )
          }
        }
      },
      enabled = !busy,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("paywall_restore_button"),
    ) {
      Text(localized(LocalizedText("بازیابی خرید قبلی", "Restore previous purchase")))
    }
    message?.let {
      Spacer(Modifier.height(12.dp))
      Text(
        text = localized(it),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
      )
    }
  }
}

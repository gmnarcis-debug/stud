package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.delay
import red.line.studentsuite.core.common.model.AppMetadata
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.theme.localized

@Composable
fun SplashScreen(
  onSplashFinished: () -> Unit,
  splashDurationMillis: Long = 3_000L,
) {
  val scale = remember { Animatable(0.84f) }
  val alpha = remember { Animatable(0f) }

  LaunchedEffect(splashDurationMillis) {
    scale.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
    )
    alpha.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 550),
    )
    delay(splashDurationMillis)
    onSplashFinished()
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(
            Color(0xFF1E1B4B),
            Color(0xFF262A74),
            Color(0xFF4C1D95),
          ),
        ),
      )
      .systemBarsPadding()
      .padding(24.dp)
      .testTag("splash_screen"),
  ) {
    Column(
      modifier = Modifier
        .align(Alignment.Center)
        .scale(scale.value)
        .alpha(alpha.value.coerceAtLeast(0.95f)),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Surface(
        shape = RoundedCornerShape(28.dp),
        shadowElevation = 12.dp,
        color = Color(0xFF262A74),
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_launcher_art_1796905437225),
          contentDescription = localized(LocalizedText("نشان دستیار جامع دانشجو", "Student Suite emblem")),
          modifier = Modifier
            .size(116.dp)
            .clip(RoundedCornerShape(28.dp)),
        )
      }
      Spacer(modifier = Modifier.height(24.dp))
      Text(
        text = localized(LocalizedText("دستیار جامع دانشجو", "Student Suite")),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = localized(
          LocalizedText(
            "مجموعه ابزار کامل و کاملاً آفلاین دانشجویان",
            "Complete Offline Student Productivity Suite",
          ),
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.85f),
      )
      Spacer(modifier = Modifier.height(28.dp))
      LinearProgressIndicator(
        modifier = Modifier
          .size(width = 160.dp, height = 4.dp)
          .clip(RoundedCornerShape(999.dp)),
        color = Color(0xFFA5B4FC),
        trackColor = Color.White.copy(alpha = 0.2f),
      )
    }

    Column(
      modifier = Modifier.align(Alignment.BottomCenter),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = localized(AppMetadata.DEVELOPER_NAME),
        style = MaterialTheme.typography.labelLarge,
        color = Color.White.copy(alpha = 0.9f),
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = "v${AppMetadata.VERSION_NAME}",
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.65f),
      )
    }
  }
}

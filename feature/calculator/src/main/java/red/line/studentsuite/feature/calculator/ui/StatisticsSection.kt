package red.line.studentsuite.feature.calculator.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.theme.localized
import red.line.studentsuite.feature.calculator.domain.HistogramBin
import red.line.studentsuite.feature.calculator.domain.StatisticsSummary

@Composable
fun StatisticsSection(
  uiState: CalculatorUiState,
  onInputChanged: (String) -> Unit,
  onAnalyze: () -> Unit,
  onLoadSample: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = localized(LocalizedText("ورود داده‌های آماری", "Statistical Dataset Input")),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = localized(
          LocalizedText(
            "اعداد فارسی یا انگلیسی را با فاصله، ویرگول یا خط جدید وارد یا جای‌گذاری کنید.",
            "Enter or paste numbers separated by spaces, commas, or new lines.",
          ),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = uiState.statsInput,
        onValueChange = onInputChanged,
        label = { Text(localized(LocalizedText("فهرست اعداد", "Numbers list"))) },
        minLines = 3,
        maxLines = 5,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("stats_input_field"),
      )
      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onLoadSample,
          modifier = Modifier.weight(1f),
        ) {
          Text(localized(LocalizedText("نمونه داده", "Sample")))
        }
        Button(
          onClick = onAnalyze,
          modifier = Modifier
            .weight(1.4f)
            .testTag("stats_analyze_button"),
        ) {
          Text(localized(LocalizedText("تحلیل آماری", "Analyze")))
        }
      }

      if (uiState.statsError != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = localized(uiState.statsError),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag("stats_error_text"),
        )
      }
    }

    val summary = uiState.statsSummary
    if (summary != null) {
      StatisticsResultsCard(summary = summary)
      if (summary.histogramBins.isNotEmpty()) {
        StatisticsChartCard(bins = summary.histogramBins)
      }
      StatisticsFrequencyCard(summary = summary)
    }
  }
}

@Composable
private fun StatisticsResultsCard(summary: StatisticsSummary) {
  StudentSuiteCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("stats_results_card"),
  ) {
    Text(
      text = localized(LocalizedText("نتایج محاسبات آماری", "Statistical Summary")),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    Spacer(modifier = Modifier.height(10.dp))
    val modeLabel = if (summary.modes.isEmpty()) {
      localized(LocalizedText("ندارد", "None"))
    } else {
      summary.modes.joinToString(", ") { formatStat(it) }
    }

    val rows = listOf(
      LocalizedText("تعداد داده‌ها", "Count") to summary.count.toString(),
      LocalizedText("مجموع", "Sum") to formatStat(summary.sum),
      LocalizedText("میانگین حسابی", "Mean") to formatStat(summary.mean),
      LocalizedText("میانه", "Median") to formatStat(summary.median),
      LocalizedText("نما (مد)", "Mode") to modeLabel,
      LocalizedText("کمینه", "Min") to formatStat(summary.min),
      LocalizedText("بیشینه", "Max") to formatStat(summary.max),
      LocalizedText("دامنه تغییرات", "Range") to formatStat(summary.range),
      LocalizedText("واریانس جامعه", "Pop. Variance") to formatStat(summary.populationVariance),
      LocalizedText("انحراف معیار جامعه", "Pop. Std Dev") to formatStat(summary.populationStdDev),
      LocalizedText("انحراف معیار نمونه", "Sample Std Dev") to (summary.sampleStdDev?.let { formatStat(it) } ?: "—"),
      LocalizedText("درصد تغییر (اول تا آخر)", "Percent Change") to (
        summary.percentChangeFirstToLast?.let { "${formatStat(it)}%" } ?: "—"
        ),
    )

    rows.forEachIndexed { idx, (label, value) ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = localized(label),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = value,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Bold,
        )
      }
      if (idx < rows.lastIndex) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
      }
    }
  }
}

@Composable
private fun StatisticsChartCard(bins: List<HistogramBin>) {
  val barColor = MaterialTheme.colorScheme.primary
  val trackColor = MaterialTheme.colorScheme.surfaceVariant
  val maxCount = (bins.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)

  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = localized(LocalizedText("نمودار توزیع داده‌ها", "Data Distribution Chart")),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(130.dp),
    ) {
      val count = bins.size.coerceAtLeast(1)
      val slotWidth = size.width / count
      val barWidth = (slotWidth * 0.56f).coerceAtLeast(12f)
      bins.forEachIndexed { index, bin ->
        val x = index * slotWidth + (slotWidth - barWidth) / 2f
        val barHeight = (bin.count.toFloat() / maxCount.toFloat()) * (size.height - 16f)
        drawRoundRect(
          color = trackColor,
          topLeft = Offset(x, 8f),
          size = Size(barWidth, size.height - 16f),
          cornerRadius = CornerRadius(12f, 12f),
        )
        drawRoundRect(
          color = barColor,
          topLeft = Offset(x, size.height - 8f - barHeight),
          size = Size(barWidth, barHeight),
          cornerRadius = CornerRadius(12f, 12f),
        )
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceAround,
    ) {
      bins.forEach { bin ->
        Text(
          text = "${bin.label} (${bin.count})",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun StatisticsFrequencyCard(summary: StatisticsSummary) {
  StudentSuiteCard(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = localized(LocalizedText("فراوانی داده‌ها", "Data Frequencies")),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
    )
    Spacer(modifier = Modifier.height(8.dp))
    summary.frequencies.forEach { item ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = formatStat(item.value),
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = localized(
            LocalizedText(
              "${item.count} بار (${formatStat(item.percentage)}٪)",
              "${item.count}x (${formatStat(item.percentage)}%)",
            ),
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

private fun formatStat(value: Double): String {
  if (value % 1.0 == 0.0) return value.toLong().toString()
  return String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
}

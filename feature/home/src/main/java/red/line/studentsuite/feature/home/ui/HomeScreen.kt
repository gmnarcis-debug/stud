package red.line.studentsuite.feature.home.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.StudentTool
import red.line.studentsuite.core.database.entity.RecentActivityEntity
import red.line.studentsuite.core.database.repository.WorkspaceStats
import red.line.studentsuite.core.designsystem.components.EmptyStatePanel
import red.line.studentsuite.core.designsystem.components.QuickAccessTile
import red.line.studentsuite.core.designsystem.components.SectionHeader
import red.line.studentsuite.core.designsystem.components.StudentSuiteCard
import red.line.studentsuite.core.designsystem.components.VipTagChip
import red.line.studentsuite.core.designsystem.theme.LocalAppLanguage
import red.line.studentsuite.core.designsystem.theme.localized

@Composable
fun HomeScreen(
  uiState: HomeUiState,
  onToolClick: (StudentTool) -> Unit,
  onClearActivities: () -> Unit,
  modifier: Modifier = Modifier,
  heroBannerPainter: Painter? = null,
) {
  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .testTag("home_screen"),
  ) {
    val columns = when {
      maxWidth >= 840.dp -> 4
      maxWidth >= 600.dp -> 3
      else -> 2
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 960.dp)
        .align(Alignment.TopCenter)
        .testTag("home_lazy_column"),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      item {
        HeroGreetingBanner(
          greeting = uiState.greeting,
          stats = uiState.snapshot.stats,
          bannerPainter = heroBannerPainter,
        )
      }

      item {
        SectionHeader(
          title = LocalizedText("دسترسی سریع", "Quick Access"),
          subtitle = LocalizedText("شروع مستقیم جزوه، ارائه، تحقیق و کاربرگ", "Jump into notes, slides, papers & sheets"),
        )
      }

      item {
        ToolGridSection(
          tools = uiState.snapshot.quickAccessTools,
          columns = columns,
          onToolClick = onToolClick,
        )
      }

      item {
        SectionHeader(
          title = LocalizedText("ابزارهای پرکاربرد دانشجویی", "Essential Student Tools"),
          subtitle = LocalizedText("کاملاً آفلاین و ذخیره‌سازی امن روی دستگاه", "100% offline with local on-device storage"),
        )
      }

      item {
        ToolGridSection(
          tools = uiState.snapshot.popularTools,
          columns = columns,
          onToolClick = onToolClick,
        )
      }

      item {
        VipRoadmapSummaryCard(
          onOpenSettings = { onToolClick(StudentTool.SETTINGS) },
        )
      }

      item {
        SectionHeader(
          title = LocalizedText("آخرین فعالیت‌ها", "Recent Activity"),
          subtitle = LocalizedText("ابزارهایی که اخیراً باز کرده‌اید", "Recently opened tools in your workspace"),
          trailing = if (uiState.snapshot.recentActivities.isNotEmpty()) {
            {
              IconButton(
                onClick = onClearActivities,
                modifier = Modifier.testTag("clear_recent_activities_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteSweep,
                  contentDescription = localized(LocalizedText("پاک‌کردن تاریخچه", "Clear history")),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          } else {
            null
          },
        )
      }

      if (uiState.snapshot.recentActivities.isEmpty()) {
        item {
          EmptyStatePanel(
            icon = Icons.Rounded.History,
            title = LocalizedText("هنوز فعالیتی ثبت نشده است", "No recent activity yet"),
            description = LocalizedText(
              "هر ابزاری را از بالا باز کنید تا در این بخش نمایش داده شود.",
              "Open any tool above to track your local workspace history.",
            ),
            modifier = Modifier.testTag("empty_recent_activity_card"),
          )
        }
      } else {
        item {
          RecentActivitiesCard(
            activities = uiState.snapshot.recentActivities,
            onActivityToolClick = { toolId ->
              StudentTool.entries.firstOrNull { it.id == toolId }?.let(onToolClick)
            },
          )
        }
      }
    }
  }
}

@Composable
private fun HeroGreetingBanner(
  greeting: LocalizedText,
  stats: WorkspaceStats,
  bannerPainter: Painter?,
) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.large)
      .background(
        Brush.linearGradient(
          colors = listOf(
            Color(0xFF262A74),
            Color(0xFF4F46E5),
            Color(0xFF7C3AED),
          ),
        ),
      ),
  ) {
    if (bannerPainter != null) {
      Image(
        painter = bannerPainter,
        contentDescription = localized(LocalizedText("بنر فضای کار دانشجویی", "Student workspace banner")),
        contentScale = ContentScale.Crop,
        alpha = 0.24f,
        modifier = Modifier.matchParentSize(),
      )
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = Color.White.copy(alpha = 0.16f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.OfflineBolt,
              contentDescription = null,
              tint = Color(0xFFA5F3FC),
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = localized(LocalizedText("کاملاً آفلاین • بدون نیاز به اینترنت", "100% Offline • Local Workspace")),
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
            )
          }
        }
      }

      Text(
        text = localized(greeting),
        style = MaterialTheme.typography.headlineSmall,
        color = Color.White,
        fontWeight = FontWeight.Bold,
      )

      Text(
        text = localized(
          LocalizedText(
            "دستیار جامع دانشجو آماده مدیریت جزوه‌ها، اسناد و برنامه‌ریزی تحصیلی شماست.",
            "Student Suite is ready for your offline notes, papers, slides, and academic planning.",
          ),
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.88f),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        DashboardStatPill(
          label = LocalizedText("جزوه", "Notes"),
          value = stats.noteCount.toString(),
          modifier = Modifier.weight(1f),
        )
        DashboardStatPill(
          label = LocalizedText("درس", "Courses"),
          value = stats.courseCount.toString(),
          modifier = Modifier.weight(1f),
        )
        DashboardStatPill(
          label = LocalizedText("تکلیف", "Tasks"),
          value = stats.pendingTaskCount.toString(),
          modifier = Modifier.weight(1f),
        )
        DashboardStatPill(
          label = LocalizedText("فایل", "Files"),
          value = stats.fileCount.toString(),
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun DashboardStatPill(
  label: LocalizedText,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = Color.White.copy(alpha = 0.14f),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White,
      )
      Text(
        text = localized(label),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.85f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun ToolGridSection(
  tools: List<StudentTool>,
  columns: Int,
  onToolClick: (StudentTool) -> Unit,
) {
  val rows = tools.chunked(columns)
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    rows.forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        rowItems.forEach { tool ->
          QuickAccessTile(
            title = tool.title,
            subtitle = tool.subtitle,
            icon = iconForTool(tool),
            accentBrush = brushForTool(tool),
            onClick = { onToolClick(tool) },
            testTag = "tool_tile_${tool.id}",
            showVipBadge = tool.hasVipRoadmapFeatures,
            modifier = Modifier.weight(1f),
          )
        }
        repeat(columns - rowItems.size) {
          Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun VipRoadmapSummaryCard(
  onOpenSettings: () -> Unit,
) {
  StudentSuiteCard(
    onClick = onOpenSettings,
    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
    borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("vip_roadmap_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.secondary),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.WorkspacePremium,
          contentDescription = null,
          tint = Color.White,
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = localized(LocalizedText("نسخه رایگان + ساختار VIP کافه‌بازار", "Free Plan • Cafe Bazaar VIP Ready")),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          VipTagChip()
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = localized(
            LocalizedText(
              "تمامی امکانات پایه رایگان هستند. قالب‌های حرفه‌ای و ابزارهای پیشرفته با پرداخت رسمی کافه‌بازار در فازهای بعد فعال می‌شوند.",
              "Core tools are free. Pro templates and advanced PDF tools are structured for official Cafe Bazaar billing in upcoming phases.",
            ),
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun RecentActivitiesCard(
  activities: List<RecentActivityEntity>,
  onActivityToolClick: (String) -> Unit,
) {
  val language = LocalAppLanguage.current
  val formatter = DateFormat.getTimeInstance(DateFormat.SHORT)
  StudentSuiteCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("recent_activities_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      activities.forEach { item ->
        val title = LocalizedText(item.titleFa, item.titleEn)
        val subtitle = LocalizedText(item.subtitleFa, item.subtitleEn)
        Surface(
          onClick = { onActivityToolClick(item.toolId) },
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = title.resolve(language),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = subtitle.resolve(language),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = formatter.format(Date(item.createdAtMillis)),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}

private fun iconForTool(tool: StudentTool): ImageVector =
  when (tool) {
    StudentTool.NOTES -> Icons.Rounded.AutoStories
    StudentTool.PRESENTATION -> Icons.Rounded.Slideshow
    StudentTool.DOCUMENTS -> Icons.Rounded.Description
    StudentTool.SPREADSHEET -> Icons.Rounded.TableChart
    StudentTool.PDF -> Icons.Rounded.PictureAsPdf
    StudentTool.PLANNER -> Icons.Rounded.CalendarMonth
    StudentTool.STUDY -> Icons.Rounded.School
    StudentTool.CALCULATOR -> Icons.Rounded.Calculate
    StudentTool.FILES -> Icons.Rounded.FolderCopy
    StudentTool.SETTINGS -> Icons.Rounded.Settings
  }

private fun brushForTool(tool: StudentTool): Brush =
  when (tool) {
    StudentTool.NOTES -> Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF6366F1)))
    StudentTool.PRESENTATION -> Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFFA855F7)))
    StudentTool.DOCUMENTS -> Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF3B82F6)))
    StudentTool.SPREADSHEET -> Brush.linearGradient(listOf(Color(0xFF059669), Color(0xFF10B981)))
    StudentTool.PDF -> Brush.linearGradient(listOf(Color(0xFFDC2626), Color(0xFFF43F5E)))
    StudentTool.PLANNER -> Brush.linearGradient(listOf(Color(0xFF0284C7), Color(0xFF38BDF8)))
    StudentTool.STUDY -> Brush.linearGradient(listOf(Color(0xFF9333EA), Color(0xFFC084FC)))
    StudentTool.CALCULATOR -> Brush.linearGradient(listOf(Color(0xFFD97706), Color(0xFFF59E0B)))
    StudentTool.FILES -> Brush.linearGradient(listOf(Color(0xFF4338CA), Color(0xFF818CF8)))
    StudentTool.SETTINGS -> Brush.linearGradient(listOf(Color(0xFF475569), Color(0xFF64748B)))
  }

package red.line.studentsuite.feature.presentation.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import java.io.File
import red.line.studentsuite.core.export.domain.ExportChartKind
import red.line.studentsuite.core.export.domain.PdfTextAlignmentHint
import red.line.studentsuite.core.export.domain.PresentationAspectRatio
import red.line.studentsuite.core.export.domain.SlideLayoutKind
import red.line.studentsuite.core.export.domain.SlideShapeKind
import red.line.studentsuite.feature.presentation.domain.PresentationElement
import red.line.studentsuite.feature.presentation.domain.PresentationElementKind
import red.line.studentsuite.feature.presentation.domain.PresentationSlide

@Composable
internal fun PresentationSlideCanvas(
  slide: PresentationSlide,
  slideNumber: Int,
  aspectRatio: PresentationAspectRatio,
  selectedElementId: String? = null,
  interactive: Boolean = true,
  onSelectElement: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val ratioFloat = if (aspectRatio == PresentationAspectRatio.WIDESCREEN_16_9) 16f / 9f else 4f / 3f
  val bgColor = Color(slide.backgroundColorHex)
  val accentColor = Color(slide.accentColorHex)

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .aspectRatio(ratioFloat)
      .clip(RoundedCornerShape(10.dp))
      .background(bgColor)
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
  ) {
    val canvasW = maxWidth
    val canvasH = maxHeight

    if (slide.layoutKind != SlideLayoutKind.BLANK) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(5.dp)
          .background(accentColor)
          .align(Alignment.TopCenter),
      )
    }

    slide.elements.sortedBy { it.zOrder }.forEach { el ->
      val isSelected = interactive && el.id == selectedElementId
      val elW = (canvasW * el.widthFraction.coerceIn(0.06f, 1f))
      val elH = (canvasH * el.heightFraction.coerceIn(0.06f, 1f))
      val elX = (canvasW * el.xFraction.coerceIn(0f, 0.94f))
      val elY = (canvasH * el.yFraction.coerceIn(0f, 0.94f))

      Box(
        modifier = Modifier
          .offset(x = elX, y = elY)
          .width(elW)
          .height(elH)
          .then(
            if (isSelected) {
              Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
            } else {
              Modifier
            },
          )
          .clickable(enabled = interactive) { onSelectElement(el.id) },
      ) {
        SlideElementPreview(el = el, accentColor = accentColor)
      }
    }

    if (slide.showSlideNumber) {
      Text(
        text = slideNumber.toString(),
        fontSize = 11.sp,
        color = Color(0xFF64748B),
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(horizontal = 10.dp, vertical = 6.dp),
      )
    }
  }
}

@Composable
private fun SlideElementPreview(
  el: PresentationElement,
  accentColor: Color,
) {
  when (el.kind) {
    PresentationElementKind.TEXT -> {
      val bg = if (el.backgroundColorHex == 0L) Color.Transparent else Color(el.backgroundColorHex)
      val align = when (el.alignment) {
        PdfTextAlignmentHint.CENTER -> TextAlign.Center
        PdfTextAlignmentHint.END -> TextAlign.End
        PdfTextAlignmentHint.START -> TextAlign.Start
      }
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(bg, RoundedCornerShape(4.dp))
          .padding(6.dp),
      ) {
        Text(
          text = el.text,
          color = Color(el.textColorHex),
          fontSize = (el.fontSizePt * 0.56f).coerceIn(9f, 22f).sp,
          fontWeight = if (el.bold) FontWeight.Bold else FontWeight.Normal,
          fontStyle = if (el.italic) FontStyle.Italic else FontStyle.Normal,
          textAlign = align,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    PresentationElementKind.IMAGE -> {
      val file = el.imagePath.takeIf { it.isNotBlank() }?.let(::File)
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xFFF1F5F9), RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
      ) {
        if (file != null && file.exists()) {
          Image(
            painter = rememberAsyncImagePainter(model = file),
            contentDescription = el.caption.ifBlank { "Slide image" },
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Rounded.Image, contentDescription = null, tint = Color(0xFF94A3B8))
            if (el.caption.isNotBlank()) {
              Text(el.caption, fontSize = 9.sp, color = Color(0xFF64748B), maxLines = 1)
            }
          }
        }
      }
    }

    PresentationElementKind.TABLE -> {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .border(1.dp, Color(0xFFCBD5E1))
          .background(Color.White),
      ) {
        el.tableRows.take(5).forEachIndexed { rIdx, row ->
          Row(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .background(
                when {
                  rIdx == 0 -> accentColor
                  rIdx % 2 == 1 -> Color(0xFFF8FAFC)
                  else -> Color.White
                },
              ),
          ) {
            row.take(5).forEach { cell ->
              Box(
                modifier = Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .border(0.5.dp, Color(0xFFCBD5E1))
                  .padding(2.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = cell,
                  fontSize = 8.sp,
                  fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                  color = if (rIdx == 0) Color.White else Color(0xFF1E293B),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }

    PresentationElementKind.CHART -> {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.White, RoundedCornerShape(6.dp))
          .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(6.dp))
          .padding(6.dp),
      ) {
        Text(
          text = el.chartTitle,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          color = Color(0xFF0F172A),
          maxLines = 1,
        )
        MiniChartCanvas(
          kind = el.chartKind,
          values = el.chartValues,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(top = 4.dp),
        )
      }
    }

    PresentationElementKind.SHAPE -> {
      val fill = Color(el.fillColorHex)
      val border = Color(el.borderColorHex)
      when (el.shapeKind) {
        SlideShapeKind.LINE,
        SlideShapeKind.ARROW,
        -> Canvas(modifier = Modifier.fillMaxSize()) {
          val cy = size.height / 2f
          drawLine(
            color = border,
            start = Offset(4f, cy),
            end = Offset(size.width - 4f, cy),
            strokeWidth = 5f,
          )
          if (el.shapeKind == SlideShapeKind.ARROW) {
            val head = Path().apply {
              moveTo(size.width - 4f, cy)
              lineTo(size.width - 18f, cy - 10f)
              lineTo(size.width - 18f, cy + 10f)
              close()
            }
            drawPath(head, color = border)
          }
        }
        SlideShapeKind.ELLIPSE -> Box(
          modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(fill)
            .border(1.5.dp, border, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Text(el.text, fontSize = 10.sp, color = Color(el.textColorHex), textAlign = TextAlign.Center)
        }
        SlideShapeKind.TRIANGLE -> Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val tri = Path().apply {
              moveTo(size.width / 2f, 4f)
              lineTo(size.width - 4f, size.height - 4f)
              lineTo(4f, size.height - 4f)
              close()
            }
            drawPath(tri, color = fill)
            drawPath(tri, color = border, style = Stroke(width = 3f))
          }
          if (el.text.isNotBlank()) {
            Text(el.text, fontSize = 10.sp, color = Color(el.textColorHex), textAlign = TextAlign.Center)
          }
        }
        SlideShapeKind.RECTANGLE,
        SlideShapeKind.ROUNDED_RECTANGLE,
        SlideShapeKind.CALLOUT,
        -> {
          val shape = if (el.shapeKind == SlideShapeKind.RECTANGLE) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp)
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(fill, shape)
              .border(1.5.dp, border, shape)
              .padding(6.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(el.text, fontSize = 11.sp, color = Color(el.textColorHex), textAlign = TextAlign.Center)
          }
        }
      }
    }
  }
}

@Composable
internal fun MiniChartCanvas(
  kind: ExportChartKind,
  values: List<Double>,
  modifier: Modifier = Modifier,
) {
  val palette = listOf(Color(0xFF4F46E5), Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFEC4899))
  val safeVals = if (values.isEmpty()) listOf(10.0, 20.0, 15.0) else values.map { it.coerceAtLeast(0.0) }
  Canvas(modifier = modifier) {
    when (kind) {
      ExportChartKind.BAR -> {
        val maxV = (safeVals.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
        val slotW = size.width / safeVals.size.coerceAtLeast(1)
        val barW = slotW * 0.56f
        safeVals.forEachIndexed { idx, v ->
          val barH = ((v / maxV).toFloat()) * (size.height * 0.88f)
          val x = idx * slotW + (slotW - barW) / 2f
          val y = size.height - barH
          drawRect(color = palette[idx % palette.size], topLeft = Offset(x, y), size = Size(barW, barH))
        }
      }
      ExportChartKind.LINE -> {
        val maxV = (safeVals.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
        val path = Path()
        safeVals.forEachIndexed { idx, v ->
          val x = if (safeVals.size == 1) size.width / 2f else idx * (size.width / (safeVals.size - 1))
          val y = size.height - ((v / maxV).toFloat() * size.height * 0.85f) - size.height * 0.05f
          if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
          drawCircle(color = palette[0], radius = 5f, center = Offset(x, y))
        }
        drawPath(path, color = palette[0], style = Stroke(width = 3.5f))
      }
      ExportChartKind.PIE -> {
        val sum = safeVals.sum().takeIf { it > 0.0 } ?: 1.0
        val side = minOf(size.width, size.height) * 0.85f
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f
        var startAngle = -90f
        safeVals.forEachIndexed { idx, v ->
          val sweep = ((v / sum) * 360.0).toFloat()
          drawArc(
            color = palette[idx % palette.size],
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = Offset(left, top),
            size = Size(side, side),
          )
          startAngle += sweep
        }
      }
    }
  }
}

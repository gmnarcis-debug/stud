package red.line.studentsuite.feature.notes.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LocalWorkspaceImage(
  path: String?,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
) {
  val bitmapState = produceState<ImageBitmap?>(initialValue = null, key1 = path) {
    value = if (path.isNullOrBlank()) {
      null
    } else {
      withContext(Dispatchers.IO) {
        runCatching {
          val file = File(path)
          if (!file.exists()) return@runCatching null
          val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          BitmapFactory.decodeFile(file.absolutePath, opts)
          val maxDim = maxOf(opts.outWidth, opts.outHeight)
          var sample = 1
          while (maxDim / sample > 1280) {
            sample *= 2
          }
          val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
          BitmapFactory.decodeFile(file.absolutePath, decodeOpts)?.asImageBitmap()
        }.getOrNull()
      }
    }
  }

  val img = bitmapState.value
  if (img != null) {
    Image(
      bitmap = img,
      contentDescription = contentDescription,
      contentScale = contentScale,
      modifier = modifier,
    )
  } else {
    Box(
      modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.BrokenImage,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

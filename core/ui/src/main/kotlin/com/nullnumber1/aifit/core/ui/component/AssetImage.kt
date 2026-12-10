package com.nullnumber1.aifit.core.ui.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Technique image bundled in the APK (F12): decoded off the main thread, no network. Until a bitmap
 * is available — and when the asset cannot be read — the same large shape keeps its tonal fill.
 */
@Composable
fun AssetImage(path: String, contentDescription: String?, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val bitmap by
    produceState<ImageBitmap?>(initialValue = null, path) {
      value = withContext(Dispatchers.IO) { loadAssetBitmap(context, path)?.asImageBitmap() }
    }
  val decoded = bitmap
  val shape = MaterialTheme.shapes.large
  val imageModifier = modifier.clip(shape)
  if (decoded == null) {
    Box(imageModifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, shape))
  } else {
    Image(
      painter = BitmapPainter(decoded),
      contentDescription = contentDescription,
      contentScale = ContentScale.Crop,
      modifier = imageModifier,
    )
  }
}

/** Missing or unreadable assets are an empty state, never a crash. */
@VisibleForTesting
internal fun loadAssetBitmap(context: Context, path: String): Bitmap? =
  try {
    context.assets.open(path).use { stream -> BitmapFactory.decodeStream(stream) }
  } catch (_: IOException) {
    null
  }

@Preview(name = "Asset image, missing path")
@Composable
private fun AssetImagePlaceholderPreview() {
  AppTheme {
    AssetImage(
      path = "missing.png",
      contentDescription = null,
      modifier = Modifier.fillMaxWidth().height(AppTheme.sizes.emptyStateIcon * 2),
    )
  }
}

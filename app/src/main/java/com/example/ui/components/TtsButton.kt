package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.TtsUiState
import com.example.data.TaskCategory
import com.example.ui.theme.SuccessGreenContainerLight
import com.example.ui.theme.SuccessGreenLight
import com.example.ui.theme.UrgentRedContainerLight
import com.example.ui.theme.UrgentRedLight

fun copyToClipboard(context: Context, label: String, text: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
fun TtsSpeakButton(
  ttsKey: String,
  ttsState: TtsUiState,
  onToggleSpeak: () -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  val isLoading = ttsState is TtsUiState.Loading && ttsState.key == ttsKey
  val isPlaying = ttsState is TtsUiState.Playing && ttsState.key == ttsKey

  FilledTonalButton(
    onClick = onToggleSpeak,
    modifier = modifier.heightIn(min = 48.dp).testTag("tts_button_$ttsKey"),
    shape = RoundedCornerShape(14.dp),
    contentPadding =
      if (compact) PaddingValues(horizontal = 12.dp, vertical = 6.dp)
      else PaddingValues(horizontal = 16.dp, vertical = 10.dp),
  ) {
    if (isLoading) {
      CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
      Spacer(modifier = Modifier.width(6.dp))
      Text(text = "تحضير الصوت...", style = MaterialTheme.typography.labelMedium)
    } else if (isPlaying) {
      Icon(
        imageVector = Icons.Rounded.Stop,
        contentDescription = "إيقاف القراءة الصوتية",
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(text = "إيقاف", style = MaterialTheme.typography.labelMedium)
    } else {
      Icon(
        imageVector = Icons.Rounded.VolumeUp,
        contentDescription = "استماع عبر الذكاء الاصطناعي",
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(text = "استماع", style = MaterialTheme.typography.labelMedium)
    }
  }
}

@Composable
fun CategoryBadge(category: TaskCategory, modifier: Modifier = Modifier) {
  val (bgColor, fgColor) =
    when (category) {
      TaskCategory.URGENT -> UrgentRedContainerLight to UrgentRedLight
      TaskCategory.DELEGATABLE ->
        MaterialTheme.colorScheme.secondaryContainer to
          MaterialTheme.colorScheme.onSecondaryContainer
      TaskCategory.DEFERRED ->
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
      TaskCategory.NORMAL ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
  BadgePill(text = category.labelAr, containerColor = bgColor, contentColor = fgColor, modifier)
}

@Composable
fun CompletedBadge(modifier: Modifier = Modifier) {
  BadgePill(
    text = "منجزة",
    containerColor = SuccessGreenContainerLight,
    contentColor = SuccessGreenLight,
    modifier = modifier,
  )
}

@Composable
fun BadgePill(
  text: String,
  containerColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(50),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Text(text = text, style = MaterialTheme.typography.labelSmall, color = contentColor)
    }
  }
}
